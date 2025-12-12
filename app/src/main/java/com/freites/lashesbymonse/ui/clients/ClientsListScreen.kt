package com.freites.lashesbymonse.ui.clients

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.freites.lashesbymonse.data.local.ClientEntity

@Composable
fun ClientsListScreen(
    clients: List<ClientEntity>,
    onBack: () -> Unit,
    onNewClient: () -> Unit,
    onClientClick: (ClientEntity) -> Unit,
    onClientLongPress: (ClientEntity) -> Unit
) {
    var clientToDelete by remember { mutableStateOf<ClientEntity?>(null) }
    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        // Barra superior con botones
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = onBack,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary
                )
            ) {
                Text("Inicio")
            }

            Button(
                onClick = onNewClient,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Nueva clienta")
            }
        }

        // Lista de clientas
        if (clients.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = androidx.compose.ui.Alignment.Center
            ) {
                Text(
                    text = "No hay clientas registradas",
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(clients) { client ->
                    ClientItem(
                        client = client,
                        onClick = { onClientClick(client) },
                        onLongPress = { clientToDelete = client }
                    )
                }
            }
        }

        clientToDelete?.let { client ->
            AlertDialog(
                onDismissRequest = { clientToDelete = null },
                title = { Text("Eliminar clienta") },
                text = { Text("¿Seguro que quieres eliminar a ${client.name}? Se eliminarán también sus sesiones.") },
                confirmButton = {
                    TextButton(onClick = {
                        onClientLongPress(client)
                        clientToDelete = null
                    }) {
                        Text("Eliminar")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { clientToDelete = null }) {
                        Text("Cancelar")
                    }
                }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ClientItem(
    client: ClientEntity,
    onClick: () -> Unit,
    onLongPress: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongPress
            ),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFFE5E7F0)
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(text = client.name, style = MaterialTheme.typography.titleMedium)
            if (client.phone.isNotBlank()) {
                Text(text = "Tel: ${client.phone}", style = MaterialTheme.typography.bodyMedium)
            }
            if (client.notes.isNotBlank()) {
                Text(text = client.notes, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

