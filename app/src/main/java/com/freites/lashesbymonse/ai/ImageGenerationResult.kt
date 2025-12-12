package com.freites.lashesbymonse.ai

data class GeneratedLashImage(
    val styleName: String,
    val description: String,
    val imageUrl: String? = null,
    val imageBase64: String? = null,
    val mappingSummary: String = ""
)

/**
 * Resultado de la generación de imágenes de mapping.
 */
sealed class ImageGenerationResult {

    /**
     * Éxito en la generación de imágenes.
     */
    data class Success(val images: List<GeneratedLashImage>) : ImageGenerationResult()

    /**
     * Error en la generación.
     */
    data class Error(val message: String) : ImageGenerationResult()
}
