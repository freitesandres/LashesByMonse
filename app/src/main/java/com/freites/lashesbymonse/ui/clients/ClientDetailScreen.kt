package com.freites.lashesbymonse.ui.clients

import android.util.Log
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.freites.lashesbymonse.data.local.ClientEntity
import com.freites.lashesbymonse.data.local.SessionEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ClientDetailScreen(
    client: ClientEntity,
    sessions: List<SessionEntity>,
    onBack: () -> Unit,
    onNewSession: () -> Unit,
    onSessionClick: (SessionEntity) -> Unit,
    onSessionLongPress: (SessionEntity) -> Unit,
    onEditClient: (ClientEntity) -> Unit
) {
    var sessionToDelete by remember { mutableStateOf<SessionEntity?>(null) }
    var editingClient by remember { mutableStateOf<ClientEntity?>(null) }
    var editName by remember(client) { mutableStateOf(client.name) }
    var editPhone by remember(client) { mutableStateOf(client.phone) }
    var editNotes by remember(client) { mutableStateOf(client.notes) }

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
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TextButton(onClick = onBack) {
                    Text("← Inicio")
                }

                Button(onClick = onNewSession) {
                    Text("Nueva sesión")
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Info de la clienta
            ClientHeaderCard(
                client = client,
                onLongPress = {
                    editingClient = client
                    editName = client.name
                    editPhone = client.phone
                    editNotes = client.notes
                }
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(text = "Sesiones", style = MaterialTheme.typography.titleSmall)
            Spacer(modifier = Modifier.height(4.dp))

            if (sessions.isEmpty()) {
                Text(text = "Todavía no hay sesiones para esta clienta.")
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(sessions) { session ->
                        SessionItem(
                            session = session,
                            onClick = { onSessionClick(session) },
                            onLongPress = { sessionToDelete = session }
                        )
                    }
                }
            }
        }

        sessionToDelete?.let { session ->
            AlertDialog(
                onDismissRequest = { sessionToDelete = null },
                title = { Text("Eliminar sesión") },
                text = { Text("¿Seguro que quieres eliminar esta sesión?") },
                confirmButton = {
                    TextButton(onClick = {
                        onSessionLongPress(session)
                        sessionToDelete = null
                    }) {
                        Text("Eliminar")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { sessionToDelete = null }) {
                        Text("Cancelar")
                    }
                }
            )
        }

        editingClient?.let { original ->
            AlertDialog(
                onDismissRequest = { editingClient = null },
                title = { Text("Editar clienta") },
                text = {
                    Column {
                        OutlinedTextField(
                            value = editName,
                            onValueChange = { editName = it },
                            label = { Text("Nombre") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = editPhone,
                            onValueChange = { editPhone = it },
                            label = { Text("Teléfono") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = editNotes,
                            onValueChange = { editNotes = it },
                            label = { Text("Notas") },
                            modifier = Modifier.fillMaxWidth(),
                            maxLines = 3
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        val updated = original.copy(
                            name = editName,
                            phone = editPhone,
                            notes = editNotes
                        )
                        onEditClient(updated)
                        editingClient = null
                    }) {
                        Text("Guardar")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { editingClient = null }) {
                        Text("Cancelar")
                    }
                }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ClientHeaderCard(
    client: ClientEntity,
    onLongPress: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .combinedClickable(
                onClick = { /* nada, solo visual */ },
                onLongClick = onLongPress
            ),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFFFFE4EC)
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = client.name, style = MaterialTheme.typography.titleMedium)
            if (client.phone.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(text = "Tel: ${client.phone}")
            }
            if (client.notes.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(text = client.notes)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SessionItem(
    session: SessionEntity,
    onClick: () -> Unit,
    onLongPress: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .combinedClickable(
                onClick = {
                    Log.d("LashesNav", "SessionItem clicked id=${session.id}")
                    onClick()
                },
                onLongClick = {
                    Log.d("LashesNav", "SessionItem long-pressed id=${session.id}")
                    onLongPress()
                }
            ),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFFF5F3FF)
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(text = formatDate(session.date), style = MaterialTheme.typography.titleSmall)

            session.eyeShape?.let {
                Spacer(modifier = Modifier.height(4.dp))
                Text(text = "Forma de ojo: $it")
            }

            session.recommendedStyle?.let {
                Spacer(modifier = Modifier.height(4.dp))
                Text(text = "Estilo: $it")
            }

            session.mappingJson?.let {
                Spacer(modifier = Modifier.height(4.dp))
                Text(text = "Mapping:", style = MaterialTheme.typography.bodyMedium)
                Text(text = it, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

private fun formatDate(millis: Long): String {
    val sdf = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
    return sdf.format(Date(millis))
}

