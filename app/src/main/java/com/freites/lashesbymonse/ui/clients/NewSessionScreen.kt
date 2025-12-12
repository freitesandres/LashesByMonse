package com.freites.lashesbymonse.ui.clients

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.compose.ui.graphics.ImageBitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.ui.unit.size
import androidx.compose.ui.window.Dialog
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.size
import coil.compose.SubcomposeAsyncImage
import coil.compose.rememberAsyncImagePainter
import android.util.Log
import com.freites.lashesbymonse.ai.EyeAnalysisResult
import com.freites.lashesbymonse.ai.EyeImageOptionsResult
import com.freites.lashesbymonse.ai.GeneratedLashImage
import com.freites.lashesbymonse.ai.ImageGenerationResult
import com.freites.lashesbymonse.ai.OpenAIError
import com.freites.lashesbymonse.ai.OpenAiClient
import java.io.InputStream
import com.freites.lashesbymonse.data.local.ClientEntity
import com.freites.lashesbymonse.data.local.SessionEntity
import com.freites.lashesbymonse.ui.clients.ClientsViewModel
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

@Composable
fun NewSessionScreen(
    client: ClientEntity,
    viewModel: ClientsViewModel,
    onSave: (Uri?, Uri?, String?, String?, String?) -> Unit,
    onCancel: () -> Unit
) {
    val context = LocalContext.current
    var beforeUri by remember { mutableStateOf<Uri?>(null) }
    var afterUri by remember { mutableStateOf<Uri?>(null) }
    var aiResult by remember { mutableStateOf<EyeAnalysisResult?>(null) }
    var aiError by remember { mutableStateOf<String?>(null) }
    var isAnalyzing by remember { mutableStateOf(false) }
    var imageOptionsResult by remember { mutableStateOf<EyeImageOptionsResult?>(null) }
    var isGeneratingImages by remember { mutableStateOf(false) }
    var imageGenerationError by remember { mutableStateOf<OpenAIError?>(null) }
    var generatedImages by remember { mutableStateOf<List<GeneratedLashImage>?>(null) }
    var iaGeneratedImages by remember { mutableStateOf<List<GeneratedLashImage>>(emptyList()) }
    var imageGenerationErrorText by remember { mutableStateOf<String?>(null) }
    val coroutineScope = rememberCoroutineScope()
    
    // Extraer valores del resultado para compatibilidad con onSave
    val eyeShape = aiResult?.eyeShape
    val recommendedStyle = aiResult?.recommendedStyle
    // mapping ya es un String JSON, usarlo directamente
    val mappingJson = aiResult?.mapping

    val beforePhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let {
            try {
                // Guardar permiso persistente para este URI
                context.contentResolver.takePersistableUriPermission(
                    it,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (e: SecurityException) {
                // ignorar si ya lo tenemos
            }
            beforeUri = it
        }
    }

    val afterPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let {
            try {
                context.contentResolver.takePersistableUriPermission(
                    it,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (e: SecurityException) {
                // ignorar si ya lo tenemos
            }
            afterUri = it
        }
    }

    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            Text(text = "Nueva sesión – ${client.name}", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(16.dp))

            // Foto antes
            Text(text = "Foto antes")
            Spacer(modifier = Modifier.height(8.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .background(Color(0xFFEFEFEF)),
                contentAlignment = Alignment.Center
            ) {
                if (beforeUri != null) {
                    Image(
                        painter = rememberAsyncImagePainter(beforeUri),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Text("Sin foto")
                }
            }

            Button(
                onClick = { beforePhotoLauncher.launch(arrayOf("image/*")) },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Seleccionar foto antes") }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = {
                    if (beforeUri != null) {
                        isAnalyzing = true
                        aiError = null
                        aiResult = null
                        
                        // Usar corrutina para la llamada asíncrona
                        coroutineScope.launch {
                            try {
                                // Llamar a la API real de OpenAI
                                val result = OpenAiClient.analyzeEyeWithOpenAi()
                                aiResult = result
                                aiError = null // Limpiar error previo si hay éxito
                                
                                // Después de recibir el análisis, generar opciones de mapping
                                try {
                                    val basePhotoDescription = "Primer plano del ojo derecho de una mujer, luz suave, sin maquillaje pesado."
                                    val options = OpenAiClient.generateLashMappingImages(basePhotoDescription, result)
                                    imageOptionsResult = options
                                    Log.d("NewSessionScreen", "Opciones de mapping recibidas: ${options.options.size} opciones")
                                    options.options.forEachIndexed { index, option ->
                                        Log.d("NewSessionScreen", "Opción ${index + 1}: ${option.styleName} - ${option.description}")
                                    }
                                    
                                    // Generar imágenes después de recibir las opciones
                                    isGeneratingImages = true
                                    imageGenerationError = null
                                    generatedImages = null
                                    
                                    val imageResult = OpenAiClient.generateMappingImages(result, options)
                                    when (imageResult) {
                                        is ImageGenerationResult.Success -> {
                                            // Solo guardar imágenes si la lista no está vacía
                                            if (imageResult.images.isNotEmpty()) {
                                                generatedImages = imageResult.images
                                                Log.d("NewSessionScreen", "Imágenes generadas exitosamente: ${imageResult.images.size}")
                                            } else {
                                                generatedImages = null
                                                Log.d("NewSessionScreen", "Generación de imágenes completada (lista vacía - aún no implementada)")
                                            }
                                            imageGenerationError = null
                                        }
                                        is ImageGenerationResult.Error -> {
                                            imageGenerationErrorText = imageResult.message
                                            Log.e("NewSessionScreen", "Error al generar imágenes: ${imageResult.message}")
                                        }
                                    }
                                } catch (e: OpenAIError) {
                                    Log.e("NewSessionScreen", "Error al generar opciones de mapping", e)
                                    // No mostramos error al usuario por ahora, solo logueamos
                                } catch (e: Exception) {
                                    Log.e("NewSessionScreen", "Error inesperado al generar opciones de mapping", e)
                                } finally {
                                    isGeneratingImages = false
                                }
                            } catch (e: OpenAIError) {
                                // Manejar errores específicos de OpenAI
                                aiError = when (e) {
                                    is OpenAIError.InsufficientQuota -> 
                                        "La IA no está disponible porque tu cuenta de OpenAI no tiene crédito suficiente. Revisa tu plan o inténtalo más tarde."
                                    is OpenAIError.NetworkError -> 
                                        "No se pudo conectar con la IA. Verifica tu conexión a internet e inténtalo de nuevo."
                                    is OpenAIError.ApiError -> 
                                        "No se pudo analizar el ojo. Inténtalo de nuevo más tarde."
                                    is OpenAIError.ParseError -> 
                                        "No se pudo procesar la respuesta de la IA. Inténtalo de nuevo."
                                }
                                // Log detallado para debugging (solo en Logcat)
                                Log.e("NewSessionScreen", "Error de OpenAI", e)
                            } catch (e: IllegalStateException) {
                                // Error de configuración (API key no configurada)
                                aiError = "Error: API key no configurada. Contacta al desarrollador."
                                Log.e("NewSessionScreen", "Error de configuración", e)
                            } catch (e: Exception) {
                                // Error genérico
                                aiError = "No se pudo analizar el ojo. Inténtalo de nuevo más tarde."
                                Log.e("NewSessionScreen", "Error inesperado al analizar ojo", e)
                            } finally {
                                isAnalyzing = false
                            }
                        }
                    }
                },
                enabled = beforeUri != null && !isAnalyzing,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (isAnalyzing) "Analizando..." else "Analizar ojo con IA")
            }
            
            // Mostrar mensaje de error si existe (con estilo bonito)
            aiError?.let { error ->
                Spacer(modifier = Modifier.height(8.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = Color(0xFFFFCDD2) // rojo claro para errores
                    )
                ) {
                    Text(
                        text = error,
                        color = Color(0xFFC62828),
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            // Mostrar resultado de IA si existe
            aiResult?.let { result ->
                Spacer(modifier = Modifier.height(16.dp))
                AiResultCard(result = result)
                
                // Mostrar opciones de mapping si existen
                imageOptionsResult?.let { options ->
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Opciones de mapping:",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                    options.options.forEach { option ->
                        Spacer(modifier = Modifier.height(8.dp))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                        ) {
                            Text(
                                text = option.styleName,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = option.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                            )
                        }
                    }
                    
                    // Botón para generar imágenes
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = {
                            if (beforeUri != null && eyeShape != null && recommendedStyle != null && mappingJson != null && imageOptionsResult != null) {
                                imageGenerationError = null
                                imageGenerationErrorText = null
                                isGeneratingImages = true
                                iaGeneratedImages = emptyList()
                                
                                coroutineScope.launch {
                                    try {
                                        // Convertir la imagen a base64
                                        val base64Image = uriToBase64(context, beforeUri!!)
                                        
                                        // Llamar a la función de generación con las opciones de mapping dinámicas
                                        val imageResult = OpenAiClient.generateLashMappingImages(
                                            base64EyeImage = base64Image,
                                            eyeShape = eyeShape,
                                            recommendedStyle = recommendedStyle,
                                            mappingJson = mappingJson,
                                            mappingOptions = imageOptionsResult!!.options
                                        )
                                        
                                        when (imageResult) {
                                            is ImageGenerationResult.Success -> {
                                                iaGeneratedImages = imageResult.images
                                                imageGenerationError = null
                                                imageGenerationErrorText = null
                                                Log.d("NewSessionScreen", "Imágenes IA generadas: ${imageResult.images.size}")
                                            }
                                            is ImageGenerationResult.Error -> {
                                                imageGenerationErrorText = imageResult.message
                                                Log.e("NewSessionScreen", "Error al generar imágenes IA: ${imageResult.message}")
                                            }
                                        }
                                    } catch (e: OpenAIError) {
                                        imageGenerationError = e
                                        imageGenerationErrorText = when (e) {
                                            is OpenAIError.InsufficientQuota -> 
                                                "La IA no está disponible porque tu cuenta de OpenAI no tiene crédito suficiente."
                                            is OpenAIError.NetworkError -> 
                                                "No se pudo conectar con la IA. Verifica tu conexión a internet."
                                            is OpenAIError.ApiError -> {
                                                // Para error 400, mostrar mensaje más descriptivo
                                                if (e.statusCode == 400) {
                                                    val errorMsg = e.errorBody
                                                    if (errorMsg.contains("model") || errorMsg.contains("gpt-image-1")) {
                                                        "El modelo 'gpt-image-1' no está disponible. Intenta más tarde o contacta al desarrollador."
                                                    } else {
                                                        "Error en la petición: ${e.errorBody.take(200)}"
                                                    }
                                                } else {
                                                    "Error en la API de OpenAI: ${e.statusCode}"
                                                }
                                            }
                                            is OpenAIError.ParseError -> 
                                                "Error al procesar la respuesta: ${e.message}"
                                        }
                                        Log.e("NewSessionScreen", "Error al generar imágenes IA", e)
                                    } catch (e: Exception) {
                                        imageGenerationErrorText = "Error inesperado: ${e.message}"
                                        Log.e("NewSessionScreen", "Error inesperado al generar imágenes IA", e)
                                    } finally {
                                        isGeneratingImages = false
                                    }
                                }
                            }
                        },
                        enabled = !isGeneratingImages && beforeUri != null && eyeShape != null && recommendedStyle != null && mappingJson != null && imageOptionsResult != null,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (isGeneratingImages) "Generando imágenes..." else "Generar imágenes de mapping (IA)")
                    }
                    
                    // Mostrar estado de carga
                    if (isGeneratingImages) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = Color(0xFFFF69B4)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Generando imágenes...",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.Gray
                            )
                        }
                    }
                    
                    // Mostrar error de generación
                    imageGenerationErrorText?.let { errorText ->
                        Spacer(modifier = Modifier.height(8.dp))
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = Color(0xFFFFCDD2)
                            )
                        ) {
                            Text(
                                text = errorText,
                                color = Color(0xFFC62828),
                                modifier = Modifier.padding(16.dp),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                    
                    // Mostrar imágenes generadas
                    if (iaGeneratedImages.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Imágenes sugeridas por IA",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            iaGeneratedImages.forEach { image ->
                                LashImageCard(
                                    image = image,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
                
                // Mostrar estado de generación de imágenes
                if (isGeneratingImages) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = Color(0xFFFFE4EC)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                color = Color(0xFFFF69B4)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text("Generando imágenes de mapping...")
                        }
                    }
                }
                
                // Mostrar error de generación de imágenes (solo si hay un error real)
                imageGenerationError?.let { error ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = Color(0xFFFFCDD2)
                        )
                    ) {
                        val errorMessage = when (error) {
                            is OpenAIError.InsufficientQuota -> 
                                "La IA no está disponible porque tu cuenta de OpenAI no tiene crédito suficiente."
                            is OpenAIError.NetworkError -> 
                                "No se pudo conectar con la IA. Verifica tu conexión a internet."
                            is OpenAIError.ApiError -> 
                                "Error en la API de OpenAI: ${error.statusCode}"
                            is OpenAIError.ParseError -> 
                                "Error al procesar la respuesta: ${error.message}"
                        }
                        Text(
                            text = "Error al generar imágenes: $errorMessage",
                            color = Color(0xFFC62828),
                            modifier = Modifier.padding(16.dp),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
                
                // Mostrar imágenes generadas (solo si hay imágenes)
                generatedImages?.takeIf { it.isNotEmpty() }?.let { images ->
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Visualizaciones de mapping sugerido",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        images.forEachIndexed { index, imageInfo ->
                            MappingImageCard(
                                imageInfo = imageInfo,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Foto después
            Text(text = "Foto después")
            Spacer(modifier = Modifier.height(8.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .background(Color(0xFFEFEFEF)),
                contentAlignment = Alignment.Center
            ) {
                if (afterUri != null) {
                    Image(
                        painter = rememberAsyncImagePainter(afterUri),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Text("Sin foto")
                }
            }

            Button(
                onClick = { afterPhotoLauncher.launch(arrayOf("image/*")) },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Seleccionar foto después") }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            TextButton(onClick = onCancel) {
                Text("Cancelar")
            }

            Button(
                onClick = {
                    coroutineScope.launch {
                        try {
                            // Guardar la sesión primero
                            val session = SessionEntity(
                                clientId = client.id,
                                date = System.currentTimeMillis(),
                                beforePhotoPath = beforeUri?.toString(),
                                afterPhotoPath = afterUri?.toString(),
                                eyeShape = eyeShape,
                                recommendedStyle = recommendedStyle,
                                mappingJson = mappingJson,
                                // Las imágenes ahora vienen como URLs, no se guardan en la base de datos
                                mappingImage1 = null,
                                mappingImage2 = null,
                                mappingImage3 = null
                            )
                            val sessionId = viewModel.insertSession(session)
                            Log.d("NewSessionScreen", "Sesión guardada con ID: $sessionId, imágenes: ${iaGeneratedImages.size}")
                            
                            // Las imágenes ahora vienen como URLs, no se guardan en la base de datos
                            
                            // Llamar al callback de guardado
                            onSave(
                                beforeUri,
                                afterUri,
                                eyeShape,
                                recommendedStyle,
                                mappingJson
                            )
                        } catch (e: Exception) {
                            Log.e("NewSessionScreen", "Error al guardar sesión", e)
                            aiError = "Error al guardar la sesión: ${e.message}"
                        }
                    }
                },
                enabled = beforeUri != null && eyeShape != null
            ) {
                Text("Guardar sesión")
            }
        }
    }
}

/**
 * Composable que muestra el resultado del análisis de IA en una tarjeta.
 * Parsea el mapping JSON de forma segura sin usar try/catch alrededor de composables.
 */
@Composable
private fun AiResultCard(result: EyeAnalysisResult) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFFFFE4EC) // rosa clarito
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Resultado de IA",
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(modifier = Modifier.height(8.dp))

            Text("Forma de ojo: ${result.eyeShape}")
            Text("Estilo recomendado: ${result.recommendedStyle}")

            Spacer(modifier = Modifier.height(8.dp))
            Text("Mapping sugerido:", style = MaterialTheme.typography.bodyMedium)
            Spacer(modifier = Modifier.height(4.dp))

            // Mostrar mapping formateado de forma segura
            MappingDisplay(mappingJson = result.mapping)
        }
    }
}

/**
 * Composable que muestra el mapping JSON de forma formateada.
 * Parsea el JSON string de forma segura sin usar try/catch alrededor de composables.
 */
@Composable
private fun MappingDisplay(mappingJson: String) {
    // Parsear el JSON de forma segura fuera del composable
    val parsedMapping = remember(mappingJson) {
        parseMappingJson(mappingJson)
    }

    if (parsedMapping != null) {
        Column {
            Text("• Interior: ${parsedMapping.inner}")
            Text("• Medio: ${parsedMapping.mid}")
            Text("• Exterior: ${parsedMapping.outer}")
            Text("• Curl: ${parsedMapping.curl}")
            Text("• Grosor: ${parsedMapping.thickness}")
        }
    } else {
        // Si falla el parsing, mostrar el JSON crudo
        Text(
            text = mappingJson,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

/**
 * Data class para almacenar el mapping parseado de forma segura.
 */
private data class ParsedMapping(
    val inner: String,
    val mid: String,
    val outer: String,
    val curl: String,
    val thickness: String
)

/**
 * Función auxiliar que parsea el JSON del mapping de forma segura.
 * Esta función puede usar try/catch porque no es un composable.
 */
private fun parseMappingJson(json: String): ParsedMapping? {
    return try {
        val jsonObj = Json.parseToJsonElement(json).jsonObject
        ParsedMapping(
            inner = jsonObj["inner"]?.toString()?.trim('"') ?: "",
            mid = jsonObj["mid"]?.toString()?.trim('"') ?: "",
            outer = jsonObj["outer"]?.toString()?.trim('"') ?: "",
            curl = jsonObj["curl"]?.toString()?.trim('"') ?: "",
            thickness = jsonObj["thickness"]?.toString()?.trim('"') ?: ""
        )
    } catch (e: Exception) {
        null
    }
}

/**
 * Función helper para convertir URI a base64.
 */
private fun uriToBase64(context: android.content.Context, uri: Uri): String {
    return try {
        val inputStream: InputStream? = context.contentResolver.openInputStream(uri)
        val bytes = inputStream?.readBytes() ?: throw Exception("No se pudo leer la imagen")
        inputStream.close()
        Base64.encodeToString(bytes, Base64.NO_WRAP)
    } catch (e: Exception) {
        Log.e("NewSessionScreen", "Error al convertir URI a base64", e)
        throw Exception("Error al procesar la imagen: ${e.message}")
    }
}

/**
 * Composable que muestra una imagen de pestañas generada por IA.
 */
@Composable
private fun LashImageCard(
    image: GeneratedLashImage,
    modifier: Modifier = Modifier
) {
    // Estado para controlar el Dialog de pantalla completa
    var showFullScreen by remember { mutableStateOf(false) }
    
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = Color.White
        ),
        shape = MaterialTheme.shapes.medium
    ) {
        Column(
            modifier = Modifier.padding(12.dp)
        ) {
            Text(
                text = image.styleName,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 4.dp)
            )
            Text(
                text = image.description,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.Gray,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .clickable { showFullScreen = true },
                contentAlignment = Alignment.Center
            ) {
                val url = image.imageUrl
                val base64 = image.imageBase64
                
                when {
                    !url.isNullOrBlank() -> {
                        // Caso 1: tenemos URL → usamos SubcomposeAsyncImage normalmente
                        SubcomposeAsyncImage(
                            model = url,
                            contentDescription = "Imagen de mapping: ${image.styleName}",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                            loading = {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator()
                                }
                            },
                            error = {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.LightGray),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "No se pudo cargar la imagen",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.Gray
                                    )
                                }
                            }
                        )
                    }
                    !base64.isNullOrBlank() -> {
                        // Caso 2: solo tenemos base64 → decodificamos y mostramos
                        val imageBitmap by remember(base64) {
                            mutableStateOf(
                                try {
                                    val bytes = Base64.decode(base64, Base64.DEFAULT)
                                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                                } catch (e: Exception) {
                                    Log.e("LashImageCard", "Error al decodificar base64", e)
                                    null
                                }
                            )
                        }
                        
                        if (imageBitmap != null) {
                            Image(
                                bitmap = imageBitmap!!,
                                contentDescription = "Imagen de mapping (base64): ${image.styleName}",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            // Fallback si falla el decode
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.LightGray),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "No se pudo cargar la imagen",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.Gray
                                )
                            }
                        }
                    }
                    else -> {
                        // Sin URL ni base64 → fallback
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.LightGray),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No se pudo cargar la imagen",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.Gray
                            )
                        }
                    }
                }
            }
            
            // Mostrar el mapping sugerido debajo de la imagen
            if (image.mappingSummary.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Mapping sugerido:",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.Gray,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
                Text(
                    text = image.mappingSummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.Black,
                    lineHeight = 16.sp
                )
            }
        }
    }
    
    // Dialog para mostrar imagen en pantalla completa
    if (showFullScreen) {
        Dialog(onDismissRequest = { showFullScreen = false }) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.9f)
                    .background(Color.Black)
                    .clickable { showFullScreen = false },
                contentAlignment = Alignment.Center
            ) {
                val url = image.imageUrl
                val base64 = image.imageBase64
                
                when {
                    !url.isNullOrBlank() -> {
                        // Caso 1: tenemos URL → usamos SubcomposeAsyncImage normalmente
                        SubcomposeAsyncImage(
                            model = url,
                            contentDescription = "Imagen de mapping: ${image.styleName}",
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(),
                            contentScale = ContentScale.Fit,
                            loading = {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(32.dp),
                                        color = Color.White
                                    )
                                }
                            },
                            error = {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "No se pudo cargar la imagen",
                                        color = Color.White
                                    )
                                }
                            }
                        )
                    }
                    !base64.isNullOrBlank() -> {
                        // Caso 2: solo tenemos base64 → decodificamos y mostramos
                        val imageBitmap by remember(base64) {
                            mutableStateOf(
                                try {
                                    val bytes = Base64.decode(base64, Base64.DEFAULT)
                                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                                } catch (e: Exception) {
                                    Log.e("LashImageCard", "Error al decodificar base64 en dialog", e)
                                    null
                                }
                            )
                        }
                        
                        if (imageBitmap != null) {
                            Image(
                                bitmap = imageBitmap!!,
                                contentDescription = "Imagen de mapping (base64): ${image.styleName}",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight(),
                                contentScale = ContentScale.Fit
                            )
                        } else {
                            // Fallback si falla el decode
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "No se pudo cargar la imagen",
                                    color = Color.White
                                )
                            }
                        }
                    }
                    else -> {
                        // Sin URL ni base64 → fallback
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No se pudo cargar la imagen",
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Composable que muestra una imagen de mapping generada.
 * Estas imágenes son simulaciones/mockups del mapping, no fotos reales de la clienta.
 */
@Composable
private fun MappingImageCard(
    imageInfo: GeneratedLashImage,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(8.dp)
    ) {
        Text(
            text = imageInfo.styleName,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = imageInfo.description,
            style = MaterialTheme.typography.bodySmall
        )
        
        Spacer(modifier = Modifier.height(8.dp))
        
        val url = imageInfo.imageUrl
        val base64 = imageInfo.imageBase64
        
        when {
            !url.isNullOrBlank() -> {
                // Caso 1: tenemos URL → usamos SubcomposeAsyncImage normalmente
                SubcomposeAsyncImage(
                    model = url,
                    contentDescription = "Imagen de mapping ${imageInfo.styleName}",
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(3f / 2f)
                        .clip(MaterialTheme.shapes.medium),
                    contentScale = ContentScale.Crop,
                    loading = {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.LightGray),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        }
                    },
                    error = {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.LightGray),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No se pudo cargar la imagen",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.Gray
                            )
                        }
                    }
                )
            }
            !base64.isNullOrBlank() -> {
                // Caso 2: solo tenemos base64 → decodificamos y mostramos
                val imageBitmap by remember(base64) {
                    mutableStateOf(
                        try {
                            val bytes = Base64.decode(base64, Base64.DEFAULT)
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                        } catch (e: Exception) {
                            Log.e("MappingImageCard", "Error al decodificar base64", e)
                            null
                        }
                    )
                }
                
                if (imageBitmap != null) {
                    Image(
                        bitmap = imageBitmap!!,
                        contentDescription = "Imagen de mapping (base64): ${imageInfo.styleName}",
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(3f / 2f)
                            .clip(MaterialTheme.shapes.medium),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    // Fallback si falla el decode
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(3f / 2f)
                            .background(Color.LightGray),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No se pudo cargar la imagen",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.Gray
                        )
                    }
                }
            }
            else -> {
                // Sin URL ni base64 → fallback
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(3f / 2f)
                        .background(Color.LightGray),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No se pudo cargar la imagen",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.Gray
                    )
                }
            }
        }
    }
}

