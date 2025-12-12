package com.freites.lashesbymonse.ai

import kotlinx.serialization.json.Json

object EyeAnalysisMock {

    // Esta IA falsa analiza la foto y devuelve cosas realistas
    fun analyze(photoUri: String?): EyeAnalysisResult {
        // Para MVP devolvemos valores aleatorios pero creíbles
        val shapes = listOf("Almendrado", "Redondo", "Hooded", "Monolid")
        val styles = listOf("Cat Eye", "Doll Eye", "Wispy", "Natural")
        
        val mappingJson = """
            {
              "inner": "8mm",
              "mid": "10mm",
              "outer": "12mm",
              "curl": "C",
              "thickness": "0.15"
            }
        """.trimIndent()

        return EyeAnalysisResult(
            eyeShape = shapes.random(),
            recommendedStyle = styles.random(),
            mapping = mappingJson
        )
    }
}

