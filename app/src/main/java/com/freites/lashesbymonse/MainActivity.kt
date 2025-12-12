package com.freites.lashesbymonse

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.freites.lashesbymonse.data.local.ClientDao
import com.freites.lashesbymonse.data.local.ClientEntity
import com.freites.lashesbymonse.data.local.LashesDatabase
import com.freites.lashesbymonse.data.local.SessionDao
import com.freites.lashesbymonse.data.local.SessionEntity
import com.freites.lashesbymonse.ui.clients.ClientDetailScreen
import com.freites.lashesbymonse.ui.clients.ClientsListScreen
import com.freites.lashesbymonse.ui.clients.ClientsViewModel
import com.freites.lashesbymonse.ui.clients.NewClientScreen
import com.freites.lashesbymonse.ui.clients.NewSessionScreen
import com.freites.lashesbymonse.ui.clients.SessionDetailScreen
import com.freites.lashesbymonse.ui.theme.LashesByMonseTheme

sealed class Screen {
    object Home : Screen()
    object ClientsList : Screen()
    object NewClient : Screen()
    data class ClientDetail(val client: ClientEntity) : Screen()
    data class NewSession(val client: ClientEntity) : Screen()
    data class SessionDetail(val client: ClientEntity, val session: SessionEntity) : Screen()
}

class ClientsViewModelFactory(
    private val clientDao: ClientDao,
    private val sessionDao: SessionDao
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(ClientsViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return ClientsViewModel(
                clientDao = clientDao,
                sessionDao = sessionDao
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            LashesByMonseTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AppRoot()
                }
            }
        }
    }
}

@Composable
fun AppRoot() {
    val context = LocalContext.current
    val database = remember { LashesDatabase.getInstance(context) }
    val clientDao = remember { database.clientDao() }
    val sessionDao = remember { database.sessionDao() }
    val viewModelFactory = remember { ClientsViewModelFactory(clientDao, sessionDao) }
    val clientsViewModel: ClientsViewModel = viewModel(factory = viewModelFactory)
    
    var currentScreen by remember { mutableStateOf<Screen>(Screen.Home) }
    val clients by clientsViewModel.clients.collectAsState()

    BackHandler(enabled = currentScreen !is Screen.Home) {
        currentScreen = when (val screen = currentScreen) {
            is Screen.ClientsList -> Screen.Home
            is Screen.NewClient -> Screen.Home
            is Screen.ClientDetail -> Screen.ClientsList
            is Screen.NewSession -> Screen.ClientDetail(screen.client)
            is Screen.SessionDetail -> Screen.ClientDetail(screen.client)
            else -> Screen.Home
        }
    }

    when (currentScreen) {
        is Screen.Home -> {
            HomeScreen(
                onNewClient = { currentScreen = Screen.NewClient },
                onViewClients = { currentScreen = Screen.ClientsList }
            )
        }
        is Screen.ClientsList -> {
            ClientsListScreen(
                clients = clients,
                onBack = { currentScreen = Screen.Home },
                onNewClient = { currentScreen = Screen.NewClient },
                onClientClick = { client ->
                    currentScreen = Screen.ClientDetail(client)
                },
                onClientLongPress = { client ->
                    clientsViewModel.deleteClient(client)
                }
            )
        }
        is Screen.NewClient -> {
            NewClientScreen(
                onSaveClient = { name, phone, notes ->
                    clientsViewModel.addClient(
                        name = name,
                        phone = phone ?: "",
                        notes = notes ?: ""
                    )
                    currentScreen = Screen.Home
                },
                onCancel = { currentScreen = Screen.Home }
            )
        }
        is Screen.ClientDetail -> {
            val screen = currentScreen as Screen.ClientDetail

            val sessions by clientsViewModel
                .sessionsForClient(screen.client.id)
                .collectAsState(initial = emptyList())

            ClientDetailScreen(
                client = screen.client,
                sessions = sessions,
                onBack = {
                    Log.d("LashesNav", "Back from ClientDetail -> ClientsList")
                    currentScreen = Screen.ClientsList
                },
                onNewSession = {
                    Log.d("LashesNav", "Navigate ClientDetail -> NewSession for clientId=${screen.client.id}")
                    currentScreen = Screen.NewSession(screen.client)
                },
                onSessionClick = { session ->
                    Log.d("LashesNav", "Navigate ClientDetail -> SessionDetail sessionId=${session.id}")
                    currentScreen = Screen.SessionDetail(
                        client = screen.client,
                        session = session
                    )
                },
                onSessionLongPress = { session ->
                    Log.d("LashesNav", "Delete sessionId=${session.id}")
                    clientsViewModel.deleteSession(session)
                },
                onEditClient = { updated ->
                    clientsViewModel.updateClient(updated)
                    // actualizar la pantalla con el nuevo client
                    currentScreen = Screen.ClientDetail(updated)
                }
            )
        }
        is Screen.NewSession -> {
            val screen = currentScreen as Screen.NewSession

            NewSessionScreen(
                client = screen.client,
                viewModel = clientsViewModel,
                onSave = { beforeUri, afterUri, eyeShape, recommendedStyle, mappingJson ->
                    // La sesión se guarda dentro de NewSessionScreen para poder obtener el sessionId
                    // y actualizar las imágenes después
                    currentScreen = Screen.ClientDetail(screen.client)
                },
                onCancel = { currentScreen = Screen.ClientDetail(screen.client) }
            )
        }
        is Screen.SessionDetail -> {
            val screen = currentScreen as Screen.SessionDetail
            Log.d("LashesNav", "Showing SessionDetail for sessionId=${screen.session.id}")

            SessionDetailScreen(
                client = screen.client,
                session = screen.session,
                onBack = {
                    Log.d("LashesNav", "Back from SessionDetail -> ClientDetail")
                    currentScreen = Screen.ClientDetail(screen.client)
                }
            )
        }
    }
}

@Composable
fun HomeScreen(
    onNewClient: () -> Unit,
    onViewClients: () -> Unit
) {
    Box(
        modifier = Modifier.fillMaxSize()
    ) {
        // Imagen de fondo con opacidad suave
        Image(
            painter = painterResource(id = R.drawable.lashes_logo),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .alpha(0.25f)
        )

        // Contenido principal
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            // Título y descripción
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Lashes by Monse",
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Gestiona tus clientas y mapeos de pestañas con ayuda de IA.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            // Botones principales
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Button(
                    onClick = onNewClient,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(text = "Nueva clienta")
                }

                Button(
                    onClick = onViewClients,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(text = "Ver clientas")
                }
            }

            // Pie de página
            Text(
                text = "v0.1 – Prototype",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
