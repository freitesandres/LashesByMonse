package com.freites.lashesbymonse.ai

import android.util.Log
import com.freites.lashesbymonse.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

/**
 * Resultado del análisis de ojo con recomendaciones de pestañas.
 */
@Serializable
data class EyeAnalysisResult(
    val eyeShape: String,
    val recommendedStyle: String,
    val mapping: String // JSON string del mapping
)

/**
 * Opción de mapping de pestañas con imagen.
 */
@Serializable
data class EyeImageOption(
    val styleName: String,
    val description: String,
    val mappingOverlay: Map<String, String>,
    val imageUrl: String? = null
)

/**
 * Resultado con múltiples opciones de mapping de pestañas.
 */
@Serializable
data class EyeImageOptionsResult(
    val options: List<EyeImageOption>
)

/**
 * Estructura JSON que esperamos recibir de OpenAI.
 */
@Serializable
private data class EyeAnalysisJson(
    val eyeShape: String,
    val recommendedStyle: String,
    val mapping: MappingJson
)

/**
 * Mapping de pestañas en formato JSON.
 */
@Serializable
private data class MappingJson(
    val inner: String,
    val mid: String,
    val outer: String,
    val curl: String,
    val thickness: String
)

/**
 * Estructura de la respuesta de OpenAI Responses API.
 * output -> content[] -> text
 */
@Serializable
private data class OpenAIResponse(
    val output: List<OutputItem>
)

@Serializable
private data class OutputItem(
    val type: String,
    val content: List<ContentItem>? = null
)

@Serializable
private data class ContentItem(
    val type: String,
    val text: String
)

/**
 * Errores específicos de la API de OpenAI.
 */
sealed class OpenAIError(message: String) : Exception(message) {
    /**
     * Error cuando la cuenta no tiene crédito suficiente (429 insufficient_quota).
     */
    class InsufficientQuota : OpenAIError("La cuenta de OpenAI no tiene crédito suficiente")
    
    /**
     * Error genérico de la API de OpenAI (4xx/5xx).
     */
    class ApiError(val statusCode: Int, val errorBody: String) : 
        OpenAIError("Error en API de OpenAI: $statusCode")
    
    /**
     * Error de red o conexión.
     */
    class NetworkError : OpenAIError {
        constructor(cause: Throwable) : super("Error de red: ${cause.message}")
        constructor(message: String, cause: Throwable) : super("$message: ${cause.message}")
    }
    
    /**
     * Error al parsear la respuesta.
     */
    class ParseError(message: String) : OpenAIError("Error al parsear respuesta: $message")
}

/**
 * Cliente para interactuar con la API de OpenAI.
 * Realiza peticiones HTTP para analizar ojos y obtener recomendaciones de pestañas.
 */
object OpenAiClient {
    
    private const val TAG = "OpenAiClient"
    
    // Cliente HTTP reutilizable con timeouts aumentados para generación de imágenes
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .callTimeout(120, TimeUnit.SECONDS)
        .build()
    
    // Serializador JSON con configuración permisiva para manejar respuestas variadas
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }
    
    /**
     * Analiza un ojo usando la API de OpenAI y devuelve recomendaciones.
     * 
     * @return EyeAnalysisResult con forma de ojo, estilo recomendado y mapping JSON
     * @throws OpenAIError si hay error en la petición o parsing
     */
    suspend fun analyzeEyeWithOpenAi(): EyeAnalysisResult = withContext(Dispatchers.IO) {
        // Verificar que la API key esté configurada
        val apiKey = BuildConfig.OPENAI_API_KEY
        if (apiKey.isBlank()) {
            throw IllegalStateException("OPENAI_API_KEY no está configurada en BuildConfig")
        }
        
        // Construir el prompt para OpenAI
        val prompt = """
            Eres una experta en extensiones de pestañas.
            
            Analiza el ojo de la clienta (no tienes la foto real, solo describe un estilo general que favorezca un ojo estándar).
            
            Devuélveme SOLO un JSON válido con la siguiente estructura exacta:
            
            {
              "eyeShape": "Almond",
              "recommendedStyle": "Doll Eye",
              "mapping": {
                "inner": "8mm",
                "mid": "10mm",
                "outer": "12mm",
                "curl": "C",
                "thickness": "0.15"
              }
            }
            
            IMPORTANTE:
            - No escribas nada fuera del JSON.
            - No agregues explicaciones ni texto adicional.
        """.trimIndent()
        
        // Construir el body de la petición
        val requestBody = OpenAiRequest(
            model = "gpt-5-nano",
            input = prompt
        )
        
        // Serializar el body a JSON
        val jsonBody = json.encodeToString(OpenAiRequest.serializer(), requestBody)
        val requestBodyMedia = jsonBody.toRequestBody("application/json".toMediaType())
        
        // Construir la petición HTTP
        val request = Request.Builder()
            .url("https://api.openai.com/v1/responses")
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(requestBodyMedia)
            .build()
        
        // Ejecutar la petición
        val response = try {
            httpClient.newCall(request).execute()
        } catch (e: IOException) {
            Log.e(TAG, "Error de red al llamar a OpenAI", e)
            throw OpenAIError.NetworkError(e)
        }
        
        val bodyString = response.body?.string() ?: throw IllegalStateException("Respuesta vacía de OpenAI")
        
        Log.d(TAG, "Raw OpenAI response: $bodyString")
        
        if (!response.isSuccessful) {
            val statusCode = response.code
            
            // Log detallado para debugging
            Log.e(TAG, "Error HTTP de OpenAI: $statusCode - $bodyString")
            
            // Detectar error 429 con insufficient_quota
            if (statusCode == 429) {
                val errorBodyLower = bodyString.lowercase()
                if (errorBodyLower.contains("insufficient_quota") || 
                    errorBodyLower.contains("\"code\":\"insufficient_quota\"")) {
                    throw OpenAIError.InsufficientQuota()
                }
            }
            
            // Lanzar error genérico de API
            throw OpenAIError.ApiError(statusCode, bodyString)
        }
        
        // 1) Parsear la estructura de respuesta de OpenAI
        val openAiResponse = try {
            json.decodeFromString<OpenAIResponse>(bodyString)
        } catch (e: Exception) {
            Log.e(TAG, "Error al parsear respuesta JSON de OpenAI: $bodyString", e)
            throw OpenAIError.ParseError("Formato de respuesta inválido: ${e.message}")
        }
        
        // 2) Filtrar output para quedarse solo con items de tipo "message" que tengan content no nulo ni vacío
        val messageItem = openAiResponse.output
            .firstOrNull { item -> 
                item.type == "message" && 
                item.content != null && 
                item.content.isNotEmpty()
            } ?: throw OpenAIError.ParseError("No se encontró un mensaje válido en la respuesta de OpenAI")
        
        // 3) Extraer el texto desde el primer ContentItem con type == "output_text"
        val textContent = messageItem.content!!
            .firstOrNull { it.type == "output_text" }
            ?.text
            ?: throw OpenAIError.ParseError("No se encontró output_text en el mensaje")
        
        Log.d(TAG, "Extracted text from output: $textContent")
        
        // 4) Extraer el primer bloque JSON { ... }
        val jsonBlock = extractFirstJsonBlock(textContent)
        Log.d(TAG, "Extracted JSON block: $jsonBlock")
        
        // 5) Parsear el JSON a EyeAnalysisJson
        val analysisJson = try {
            json.decodeFromString<EyeAnalysisJson>(jsonBlock)
        } catch (e: Exception) {
            Log.e(TAG, "Error al parsear JSON de análisis: $jsonBlock", e)
            throw OpenAIError.ParseError("Formato de JSON de análisis inválido: ${e.message}")
        }
        
        // 6) Convertir el mapping a JSON string
        val mappingJsonString = json.encodeToString(MappingJson.serializer(), analysisJson.mapping)
        
        // 7) Devolver EyeAnalysisResult con mapping como String
        return@withContext EyeAnalysisResult(
            eyeShape = analysisJson.eyeShape,
            recommendedStyle = analysisJson.recommendedStyle,
            mapping = mappingJsonString
        )
    }
    
    /**
     * Genera opciones de mapping de pestañas usando la API de OpenAI.
     * 
     * @param basePhotoDescription Descripción de la foto base
     * @param analysis Resultado del análisis del ojo
     * @return EyeImageOptionsResult con 3 opciones de mapping
     * @throws OpenAIError si hay error en la petición o parsing
     */
    suspend fun generateLashMappingImages(
        basePhotoDescription: String,
        analysis: EyeAnalysisResult
    ): EyeImageOptionsResult = withContext(Dispatchers.IO) {
        // Verificar que la API key esté configurada
        val apiKey = BuildConfig.OPENAI_API_KEY
        if (apiKey.isBlank()) {
            throw IllegalStateException("OPENAI_API_KEY no está configurada en BuildConfig")
        }
        
        // Construir el prompt para OpenAI
        val prompt = """
            Eres una experta en extensiones de pestañas.
            
            Basándote en la siguiente información del análisis del ojo:
            - Forma de ojo: ${analysis.eyeShape}
            - Estilo recomendado: ${analysis.recommendedStyle}
            - Mapping actual: ${analysis.mapping}
            
            Y la descripción de la foto: $basePhotoDescription
            
            Genera 3 OPCIONES diferentes de mapping de pestañas, cada una con un estilo único y variaciones en las medidas.
            
            Devuélveme SOLO un JSON válido con la siguiente estructura exacta:
            
            {
              "options": [
                {
                  "styleName": "Nombre del estilo (ej: Cat Eye Clásico)",
                  "description": "Descripción breve del estilo y por qué funciona para este ojo",
                  "mappingOverlay": {
                    "inner": "8mm",
                    "mid": "10mm",
                    "outer": "12mm",
                    "curl": "C",
                    "thickness": "0.15"
                  }
                },
                {
                  "styleName": "Segundo estilo",
                  "description": "Descripción del segundo estilo",
                  "mappingOverlay": {
                    "inner": "9mm",
                    "mid": "11mm",
                    "outer": "13mm",
                    "curl": "D",
                    "thickness": "0.20"
                  }
                },
                {
                  "styleName": "Tercer estilo",
                  "description": "Descripción del tercer estilo",
                  "mappingOverlay": {
                    "inner": "7mm",
                    "mid": "9mm",
                    "outer": "11mm",
                    "curl": "C",
                    "thickness": "0.12"
                  }
                }
              ]
            }
            
            IMPORTANTE:
            - No escribas nada fuera del JSON.
            - No agregues explicaciones ni texto adicional.
            - Asegúrate de que cada opción tenga variaciones reales en las medidas.
        """.trimIndent()
        
        // Construir el body de la petición
        val requestBody = OpenAiRequest(
            model = "gpt-5-nano",
            input = prompt
        )
        
        // Serializar el body a JSON
        val jsonBody = json.encodeToString(OpenAiRequest.serializer(), requestBody)
        val requestBodyMedia = jsonBody.toRequestBody("application/json".toMediaType())
        
        // Construir la petición HTTP
        val request = Request.Builder()
            .url("https://api.openai.com/v1/responses")
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(requestBodyMedia)
            .build()
        
        // Ejecutar la petición
        val response = try {
            httpClient.newCall(request).execute()
        } catch (e: IOException) {
            Log.e(TAG, "Error de red al llamar a OpenAI para generar opciones", e)
            throw OpenAIError.NetworkError(e)
        }
        
        val bodyString = response.body?.string() ?: throw IllegalStateException("Respuesta vacía de OpenAI")
        
        Log.d(TAG, "Raw OpenAI response for mapping options: $bodyString")
        
        if (!response.isSuccessful) {
            val statusCode = response.code
            
            // Log detallado para debugging
            Log.e(TAG, "Error HTTP de OpenAI al generar opciones: $statusCode - $bodyString")
            
            // Detectar error 429 con insufficient_quota
            if (statusCode == 429) {
                val errorBodyLower = bodyString.lowercase()
                if (errorBodyLower.contains("insufficient_quota") || 
                    errorBodyLower.contains("\"code\":\"insufficient_quota\"")) {
                    throw OpenAIError.InsufficientQuota()
                }
            }
            
            // Lanzar error genérico de API
            throw OpenAIError.ApiError(statusCode, bodyString)
        }
        
        // 1) Parsear la estructura de respuesta de OpenAI
        val openAiResponse = try {
            json.decodeFromString<OpenAIResponse>(bodyString)
        } catch (e: Exception) {
            Log.e(TAG, "Error al parsear respuesta JSON de OpenAI: $bodyString", e)
            throw OpenAIError.ParseError("Formato de respuesta inválido: ${e.message}")
        }
        
        // 2) Filtrar output para quedarse solo con items de tipo "message" que tengan content no nulo ni vacío
        val messageItem = openAiResponse.output
            .firstOrNull { item -> 
                item.type == "message" && 
                item.content != null && 
                item.content.isNotEmpty()
            } ?: throw OpenAIError.ParseError("No se encontró un mensaje válido en la respuesta de OpenAI")
        
        // 3) Extraer el texto desde el primer ContentItem con type == "output_text"
        val textContent = messageItem.content!!
            .firstOrNull { it.type == "output_text" }
            ?.text
            ?: throw OpenAIError.ParseError("No se encontró output_text en el mensaje")
        
        Log.d(TAG, "Extracted text from output for mapping options: $textContent")
        
        // 4) Extraer el primer bloque JSON { ... }
        val jsonBlock = extractFirstJsonBlock(textContent)
        Log.d(TAG, "Extracted JSON block for mapping options: $jsonBlock")
        
        // 5) Parsear el JSON a EyeImageOptionsResult
        val optionsResult = try {
            json.decodeFromString<EyeImageOptionsResult>(jsonBlock)
        } catch (e: Exception) {
            Log.e(TAG, "Error al parsear JSON de opciones de mapping. Body completo: $bodyString", e)
            throw OpenAIError.ParseError("Formato de JSON de opciones inválido: ${e.message}")
        }
        
        // 6) Devolver EyeImageOptionsResult
        return@withContext optionsResult
    }
    
    /**
     * Extrae el primer bloque JSON { ... } del texto.
     * Busca el primer { y encuentra su } correspondiente.
     */
    private fun extractFirstJsonBlock(text: String): String {
        val startIndex = text.indexOf('{')
        if (startIndex == -1) {
            throw OpenAIError.ParseError("No se encontró bloque JSON en el texto")
        }
        
        var braceCount = 0
        var endIndex = startIndex
        
        for (i in startIndex until text.length) {
            when (text[i]) {
                '{' -> braceCount++
                '}' -> {
                    braceCount--
                    if (braceCount == 0) {
                        endIndex = i + 1
                        break
                    }
                }
            }
        }
        
        if (braceCount != 0) {
            throw OpenAIError.ParseError("JSON mal formado: llaves no balanceadas")
        }
        
        return text.substring(startIndex, endIndex)
    }
    
    /**
     * Genera imágenes de mapping de pestañas usando gpt-image-1.
     * Estas imágenes son simulaciones/mockups del mapping, no fotos reales de la clienta.
     * 
     * @param analysis Resultado del análisis del ojo
     * @param options Las opciones de mapping generadas previamente (opcional)
     * @return ImageGenerationResult con las imágenes en base64 o un error
     */
    suspend fun generateMappingImages(
        analysis: EyeAnalysisResult,
        options: EyeImageOptionsResult? = null
    ): com.freites.lashesbymonse.ai.ImageGenerationResult {
        // TODO: implementación real con OpenAI gpt-image-1
        Log.d(TAG, "generateMappingImages: placeholder Success sin imágenes aún")
        return com.freites.lashesbymonse.ai.ImageGenerationResult.Success(emptyList())
    }
    
    /**
     * Data classes para la generación de imágenes con OpenAI.
     */
    /**
     * Data class para el body de la petición de generación de imágenes.
     * Nota: El endpoint /v1/images/generations con gpt-image-1 solo soporta generación desde texto,
     * no admite edición de imágenes (parámetro 'image' no está disponible).
     */
    @Serializable
    private data class ImageRequestBody(
        val model: String,
        val prompt: String,
        val size: String,
        val n: Int
    )
    
    @Serializable
    private data class OpenAIImageData(
        val url: String? = null,
        @SerialName("b64_json") val b64Json: String? = null
    )
    
    @Serializable
    private data class OpenAIImageResponse(
        val created: Long? = null,
        val data: List<OpenAIImageData>
    )
    
    /**
     * Construye un prompt específico para generar una imagen de mapping de pestañas desde texto.
     * Nota: Con gpt-image-1 solo se puede generar desde texto, no editar fotos existentes.
     * 
     * @param styleName Nombre del estilo (ej: "Doll Eye Clásico", "Doll Eye Natural", "Doll Eye Dramático")
     * @param description Descripción del estilo
     * @param eyeShape Forma del ojo
     * @param mappingValues Map con los valores del mapping (inner, mid, outer, curl, thickness)
     * @return Prompt en inglés, compacto y seguro para generación de imagen
     */
    private fun buildLashImagePrompt(
        styleName: String,
        description: String,
        eyeShape: String,
        mappingValues: Map<String, String>
    ): String {
        val inner = mappingValues["inner"] ?: ""
        val mid = mappingValues["mid"] ?: ""
        val outer = mappingValues["outer"] ?: ""
        val curl = mappingValues["curl"] ?: ""
        val thickness = mappingValues["thickness"] ?: ""
        
        // Determinar el estilo específico para describir mejor las diferencias
        val styleDescription = when {
            styleName.contains("Clásico", ignoreCase = true) -> 
                "Classic style with balanced lash distribution, even lengths across the eye."
            styleName.contains("Natural", ignoreCase = true) -> 
                "Natural style with soft progressive lengths, subtle and elegant look."
            styleName.contains("Dramático", ignoreCase = true) || styleName.contains("Dramatic", ignoreCase = true) -> 
                "Dramatic style with longer lashes on the outer corners, creating a bold cat-eye effect."
            else -> description
        }
        
        return """
            Digital illustration of a single female eye in close-up, front view.
            Eye shape: $eyeShape. Soft natural lighting, professional beauty photography style.
            Lash extension style: $styleName. $styleDescription
            Mapping details: inner corner $inner, mid section $mid, outer corner $outer, curl $curl, thickness $thickness.
            Realistic high-resolution photo, neutral background, no text, no watermark.
        """.trimIndent()
    }
    
    /**
     * Genera imágenes de mapping de pestañas usando OpenAI, una por cada opción de mapping.
     * 
     * Nota: Con el modelo gpt-image-1 y el endpoint /v1/images/generations solo se puede
     * generar imágenes desde texto (prompt), no editar fotos existentes. El parámetro
     * base64EyeImage se mantiene en la firma por compatibilidad pero no se usa actualmente.
     * 
     * @param base64EyeImage Imagen del ojo en base64 (no se usa actualmente, mantenido por compatibilidad)
     * @param eyeShape Forma del ojo detectada
     * @param recommendedStyle Estilo recomendado
     * @param mappingJson JSON del mapping sugerido
     * @param mappingOptions Lista de opciones de mapping generadas por el análisis de IA (usualmente 3 opciones)
     * @return ImageGenerationResult con imágenes generadas (una por cada opción, máximo 3)
     * @throws OpenAIError si hay error en la petición o parsing
     */
    suspend fun generateLashMappingImages(
        base64EyeImage: String,
        eyeShape: String,
        recommendedStyle: String,
        mappingJson: String,
        mappingOptions: List<EyeImageOption>
    ): com.freites.lashesbymonse.ai.ImageGenerationResult = withContext(Dispatchers.IO) {
        // Verificar que la API key esté configurada
        val apiKey = BuildConfig.OPENAI_API_KEY
        if (apiKey.isBlank()) {
            throw IllegalStateException("OPENAI_API_KEY no está configurada en BuildConfig")
        }
        
        // Usar las opciones de mapping dinámicas del análisis de IA (limitado a 3)
        val styleVariations: List<Pair<String, String>> = mappingOptions
            .take(3)
            .map { option ->
                option.styleName to option.description
            }
        
        // Si no hay opciones, retornar error
        if (styleVariations.isEmpty()) {
            Log.e(TAG, "No se proporcionaron opciones de mapping para generar imágenes")
            return@withContext com.freites.lashesbymonse.ai.ImageGenerationResult.Error(
                "No hay opciones de mapping disponibles para generar imágenes"
            )
        }
        
        // Parsear el mappingJson para extraer valores de forma compacta
        val mappingValues = try {
            val jsonObj = json.parseToJsonElement(mappingJson).jsonObject
            mapOf(
                "inner" to (jsonObj["inner"]?.toString()?.trim('"') ?: ""),
                "mid" to (jsonObj["mid"]?.toString()?.trim('"') ?: ""),
                "outer" to (jsonObj["outer"]?.toString()?.trim('"') ?: ""),
                "curl" to (jsonObj["curl"]?.toString()?.trim('"') ?: ""),
                "thickness" to (jsonObj["thickness"]?.toString()?.trim('"') ?: "")
            )
        } catch (e: Exception) {
            Log.w(TAG, "Error al parsear mappingJson, usando valores por defecto", e)
            mapOf("inner" to "", "mid" to "", "outer" to "", "curl" to "", "thickness" to "")
        }
        
        // Generar las 3 imágenes, una por cada estilo con su prompt específico
        val generatedImages = mutableListOf<com.freites.lashesbymonse.ai.GeneratedLashImage>()
        
        for ((index, pair) in styleVariations.withIndex()) {
            val styleName = pair.first
            val description = pair.second
            
            // Usar el nombre del estilo tal como viene de las opciones (sin concatenar)
            val fullStyleName = styleName
            
            // Construir prompt específico para este estilo
            val prompt = buildLashImagePrompt(
                styleName = fullStyleName,
                description = description,
                eyeShape = eyeShape,
                mappingValues = mappingValues
            )
            
            // Recorte por seguridad a máximo 900 caracteres
            var finalPrompt = prompt
            if (finalPrompt.length > 900) {
                Log.w(TAG, "Prompt para $fullStyleName demasiado largo (${finalPrompt.length} chars), truncando a 900")
                finalPrompt = finalPrompt.take(900)
            }
            
            // Log del prompt (solo primeros 200 caracteres para debug)
            Log.d(TAG, "Prompt imagen ($fullStyleName): ${finalPrompt.take(200)}")
            
            // Nota: El endpoint /v1/images/generations con gpt-image-1 solo soporta generación desde texto.
            // No se puede enviar la foto original para edición (parámetro 'image' no está disponible).
            // Por lo tanto, generamos imágenes desde cero usando solo el prompt de texto.
            
            // Construir el body JSON para generación de imágenes desde texto
            val requestBody = ImageRequestBody(
                model = "gpt-image-1",
                prompt = finalPrompt,
                size = "1024x1024",
                n = 1
            )
            
            val bodyJson = json.encodeToString(ImageRequestBody.serializer(), requestBody)
            
            // Construir la petición HTTP al endpoint de generación
            val request = Request.Builder()
                .url("https://api.openai.com/v1/images/generations")
                .addHeader("Authorization", "Bearer $apiKey")
                .addHeader("Content-Type", "application/json")
                .post(bodyJson.toRequestBody("application/json".toMediaType()))
                .build()
            
            Log.d(TAG, "Endpoint: https://api.openai.com/v1/images/generations")
            Log.d(TAG, "Generando imagen para estilo: $fullStyleName")
            
            // Ejecutar la petición
            val response = try {
                httpClient.newCall(request).execute()
            } catch (e: SocketTimeoutException) {
                Log.e(TAG, "Timeout al generar imagen ${index + 1} ($fullStyleName)", e)
                return@withContext com.freites.lashesbymonse.ai.ImageGenerationResult.Error(
                    "No se pudo conectar con la IA. Revisa tu conexión a internet."
                )
            } catch (e: IOException) {
                Log.e(TAG, "Error de red al generar imagen ${index + 1} ($fullStyleName)", e)
                return@withContext com.freites.lashesbymonse.ai.ImageGenerationResult.Error(
                    "No se pudo conectar con la IA. Revisa tu conexión a internet."
                )
            }
            
            val bodyString = response.body?.string() ?: run {
                Log.e(TAG, "Respuesta vacía de OpenAI para imagen ${index + 1} ($fullStyleName)")
                return@withContext com.freites.lashesbymonse.ai.ImageGenerationResult.Error(
                    "Error al generar imágenes: la API no devolvió datos."
                )
            }
            
            // Manejar errores HTTP
            if (!response.isSuccessful) {
                val statusCode = response.code
                Log.e(TAG, "Error HTTP ${statusCode} al generar imagen ${index + 1} ($fullStyleName)")
                Log.e(TAG, "Respuesta de OpenAI: $bodyString")
                
                if (statusCode == 400) {
                    try {
                        val errorJson = json.parseToJsonElement(bodyString).jsonObject
                        val errorObj = errorJson["error"]?.jsonObject
                        val errorType = errorObj?.get("type")?.toString()?.trim('"') ?: ""
                        val errorCode = errorObj?.get("code")?.toString()?.trim('"') ?: ""
                        val errorMessage = errorObj?.get("message")?.toString()?.trim('"')
                            ?: errorJson["error"]?.toString()?.trim('"')
                            ?: bodyString
                        
                        // Detectar específicamente content_policy_violation
                        if (errorType == "image_generation_user_error" && errorCode == "content_policy_violation") {
                            Log.e(TAG, "Error de política de contenido detectado")
                            return@withContext com.freites.lashesbymonse.ai.ImageGenerationResult.Error(
                                "No se pudieron generar las imágenes, inténtalo de nuevo con otro estilo."
                            )
                        }
                        
                        return@withContext com.freites.lashesbymonse.ai.ImageGenerationResult.Error(
                            "Error al generar imágenes: ${errorMessage.take(100)}"
                        )
                    } catch (e: Exception) {
                        return@withContext com.freites.lashesbymonse.ai.ImageGenerationResult.Error(
                            "Error al generar imágenes: la API devolvió un formato inesperado."
                        )
                    }
                }
                
                if (statusCode == 429) {
                    val errorBodyLower = bodyString.lowercase()
                    if (errorBodyLower.contains("insufficient_quota") || 
                        errorBodyLower.contains("\"code\":\"insufficient_quota\"")) {
                        return@withContext com.freites.lashesbymonse.ai.ImageGenerationResult.Error(
                            "La cuenta de OpenAI no tiene crédito suficiente."
                        )
                    }
                    return@withContext com.freites.lashesbymonse.ai.ImageGenerationResult.Error(
                        "Demasiadas solicitudes. Por favor, espera un momento e inténtalo de nuevo."
                    )
                }
                
                return@withContext com.freites.lashesbymonse.ai.ImageGenerationResult.Error(
                    "Error al generar imágenes: la API devolvió un error (código $statusCode)."
                )
            }
            
            // Parsear la respuesta
            val imageResponse = try {
                json.decodeFromString<OpenAIImageResponse>(bodyString)
            } catch (e: kotlinx.serialization.SerializationException) {
                Log.e(TAG, "Error al parsear respuesta de imagen ${index + 1}. Body: $bodyString", e)
                return@withContext com.freites.lashesbymonse.ai.ImageGenerationResult.Error(
                    "Error al procesar la respuesta de OpenAI: la API devolvió un formato inesperado."
                )
            } catch (e: Exception) {
                Log.e(TAG, "Error inesperado al parsear respuesta de imagen ${index + 1}. Body: $bodyString", e)
                return@withContext com.freites.lashesbymonse.ai.ImageGenerationResult.Error(
                    "Error al procesar la respuesta de OpenAI: ${e.message ?: "Error desconocido"}"
                )
            }
            
            // Verificar que hay al menos una imagen
            if (imageResponse.data.isEmpty()) {
                Log.e(TAG, "La respuesta de imagen no contiene datos")
                return@withContext com.freites.lashesbymonse.ai.ImageGenerationResult.Error(
                    "La respuesta de imagen no contiene datos"
                )
            }
            
            // Procesar la imagen recibida (debería ser solo una porque n=1)
            val imageData = imageResponse.data.first()
            val imageUrl = imageData.url?.takeIf { it.isNotBlank() }
            val imageBase64 = imageData.b64Json?.takeIf { it.isNotBlank() }
            
            // Verificar que al menos uno de los dos campos existe
            if (imageUrl == null && imageBase64 == null) {
                Log.e(TAG, "Imagen ${index + 1} ($fullStyleName) no tiene ni URL ni b64_json")
                return@withContext com.freites.lashesbymonse.ai.ImageGenerationResult.Error(
                    "No se pudo obtener la imagen para el estilo $fullStyleName"
                )
            }
            
            // Log del tipo de imagen recibida
            when {
                imageUrl != null -> {
                    Log.d(TAG, "Imagen ${index + 1} ($fullStyleName) con URL: ${imageUrl.take(50)}...")
                }
                imageBase64 != null -> {
                    Log.d(TAG, "Imagen ${index + 1} ($fullStyleName) con b64_json (${imageBase64.length} caracteres)")
                }
            }
            
            // Crear el resumen del mapping formateado
            val mappingSummary = """
                Interior: ${mappingValues["inner"] ?: ""}
                Medio: ${mappingValues["mid"] ?: ""}
                Exterior: ${mappingValues["outer"] ?: ""}
                Curl: ${mappingValues["curl"] ?: ""}
                Grosor: ${mappingValues["thickness"] ?: ""}
            """.trimIndent()
            
            // Crear el GeneratedLashImage para este estilo
            generatedImages.add(
                com.freites.lashesbymonse.ai.GeneratedLashImage(
                    styleName = fullStyleName,
                    description = description,
                    imageUrl = imageUrl,
                    imageBase64 = imageBase64,
                    mappingSummary = mappingSummary
                )
            )
            
            Log.d(TAG, "Imagen ${index + 1} ($fullStyleName) generada exitosamente")
        }
        
        Log.d(TAG, "3 imágenes generadas exitosamente")
        
        return@withContext com.freites.lashesbymonse.ai.ImageGenerationResult.Success(generatedImages)
    }
    
    // Clases de serialización para la petición
    @Serializable
    private data class OpenAiRequest(
        val model: String,
        val input: String
    )
}

