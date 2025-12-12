package com.freites.lashesbymonse.ui.clients

import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil.compose.rememberAsyncImagePainter
import com.freites.lashesbymonse.data.local.ClientEntity
import com.freites.lashesbymonse.data.local.SessionEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SessionDetailScreen(
    client: ClientEntity,
    session: SessionEntity,
    onBack: () -> Unit
) {
    var fullScreenPhoto by remember { mutableStateOf<String?>(null) }
    val dateText = formatDate(session.date)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFFFFF1F5),
                        Color(0xFFFDF2FF)
                    )
                )
            )
            .padding(16.dp)
    ) {

        Column(
            modifier = Modifier.fillMaxSize()
        ) {

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {

                TextButton(onClick = onBack) {
                    Text("← ${client.name}")
                }

                Text(
                    text = "Detalle de sesión",
                    style = MaterialTheme.typography.titleMedium
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Card principal con info
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = Color(0xFFFFE4EC)
                )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(text = dateText, style = MaterialTheme.typography.titleSmall)
                    Spacer(modifier = Modifier.height(8.dp))

                    session.eyeShape?.let {
                        Text(text = "Forma de ojo: $it")
                    }
                    session.recommendedStyle?.let {
                        Text(text = "Estilo recomendado: $it")
                    }

                    session.mappingJson?.let {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(text = "Mapping sugerido:", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            
            // Visualizaciones de mapping sugerido (imágenes IA generadas)
            val mappingImages = listOfNotNull(
                session.mappingImage1,
                session.mappingImage2,
                session.mappingImage3
            )
            
            if (mappingImages.isNotEmpty()) {
                Text(
                    text = "Imágenes IA generadas",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    mappingImages.forEachIndexed { index, imageBase64 ->
                        var showFullScreen by remember { mutableStateOf(false) }
                        
                        SavedMappingImageCard(
                            imageBase64 = imageBase64,
                            optionNumber = index + 1,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showFullScreen = true }
                        )
                        
                        // Dialog para mostrar imagen en grande
                        if (showFullScreen) {
                            Dialog(onDismissRequest = { showFullScreen = false }) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .fillMaxHeight(0.9f)
                                        .background(Color.Black),
                                    contentAlignment = Alignment.Center
                                ) {
                                    val bitmap = remember(imageBase64) {
                                        try {
                                            val imageBytes = Base64.decode(imageBase64, Base64.DEFAULT)
                                            BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)?.asImageBitmap()
                                        } catch (e: Exception) {
                                            Log.e("SessionDetailScreen", "Error al decodificar imagen", e)
                                            null
                                        }
                                    }
                                    
                                    if (bitmap != null) {
                                        Image(
                                            bitmap = bitmap,
                                            contentDescription = "Imagen de mapping opción ${index + 1}",
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Fit
                                        )
                                    } else {
                                        Text(
                                            text = "Error al cargar imagen",
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                
                Spacer(modifier = Modifier.height(16.dp))
            }

            // Fotos antes / después
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {

                PhotoCard(
                    title = "Antes",
                    photoPath = session.beforePhotoPath,
                    modifier = Modifier.weight(1f),
                    onPhotoClick = { path -> fullScreenPhoto = path }
                )

                PhotoCard(
                    title = "Después",
                    photoPath = session.afterPhotoPath,
                    modifier = Modifier.weight(1f),
                    onPhotoClick = { path -> fullScreenPhoto = path }
                )
            }
        }

        fullScreenPhoto?.let { path ->
            Dialog(onDismissRequest = { fullScreenPhoto = null }) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.9f)
                        .background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = rememberAsyncImagePainter(path),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit
                    )
                }
            }
        }
    }
}

@Composable
private fun PhotoCard(
    title: String,
    photoPath: String?,
    modifier: Modifier = Modifier,
    onPhotoClick: (String) -> Unit
) {
    Card(
        modifier = modifier
            .height(220.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color.White
        )
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(8.dp)
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp),
                contentAlignment = Alignment.Center
            ) {
                if (photoPath != null) {
                    Image(
                        painter = rememberAsyncImagePainter(photoPath),
                        contentDescription = null,
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable { onPhotoClick(photoPath) },
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Text("Sin foto")
                }
            }
        }
    }
}

/**
 * Composable que muestra una imagen de mapping guardada desde base64.
 * Estas imágenes son simulaciones/mockups del mapping, no fotos reales de la clienta.
 */
@Composable
private fun SavedMappingImageCard(
    imageBase64: String,
    optionNumber: Int,
    modifier: Modifier = Modifier
) {
    val bitmap = remember(imageBase64) {
        try {
            val imageBytes = Base64.decode(imageBase64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)?.asImageBitmap()
        } catch (e: Exception) {
            Log.e("SavedMappingImageCard", "Error al decodificar imagen base64", e)
            null
        }
    }
    
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = Color.White
        ),
        shape = MaterialTheme.shapes.medium
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            Text(
                text = "Opción $optionNumber",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(12.dp)
            )
            
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(250.dp)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap,
                        contentDescription = "Imagen de mapping opción $optionNumber",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Text(
                        text = "Error al cargar imagen",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.Gray
                    )
                }
            }
            
            Text(
                text = "Toca para ver en grande",
                style = MaterialTheme.typography.bodySmall,
                color = Color.Gray,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            )
        }
    }
}

private fun formatDate(millis: Long): String {
    val sdf = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
    return sdf.format(Date(millis))
}

