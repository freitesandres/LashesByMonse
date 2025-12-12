package com.freites.lashesbymonse.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "sessions",
    foreignKeys = [
        ForeignKey(
            entity = ClientEntity::class,
            parentColumns = ["id"],
            childColumns = ["clientId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("clientId")]
)
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val clientId: Long,
    val date: Long,                 // timestamp de la sesión
    val beforePhotoPath: String?,   // URI.toString() de la foto ANTES
    val afterPhotoPath: String?,    // URI.toString() de la foto DESPUÉS
    val eyeShape: String?,          // resultado IA - forma de ojo
    val recommendedStyle: String?,  // resultado IA - estilo recomendado
    val mappingJson: String?,        // resultado IA - mapping en JSON
    val mappingImage1: String? = null, // Imagen base64 del mapping opción 1 (generada con gpt-image-1)
    val mappingImage2: String? = null, // Imagen base64 del mapping opción 2 (generada con gpt-image-1)
    val mappingImage3: String? = null  // Imagen base64 del mapping opción 3 (generada con gpt-image-1)
)

