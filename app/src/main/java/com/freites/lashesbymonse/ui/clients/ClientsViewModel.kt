package com.freites.lashesbymonse.ui.clients

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.freites.lashesbymonse.data.local.ClientDao
import com.freites.lashesbymonse.data.local.ClientEntity
import com.freites.lashesbymonse.data.local.SessionDao
import com.freites.lashesbymonse.data.local.SessionEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class ClientsViewModel(
    private val clientDao: ClientDao,
    private val sessionDao: SessionDao
) : ViewModel() {

    private val _clients = MutableStateFlow<List<ClientEntity>>(emptyList())
    val clients: StateFlow<List<ClientEntity>> = _clients.asStateFlow()

    init {
        viewModelScope.launch {
            clientDao.getAllClients().collect { clientList ->
                _clients.value = clientList
            }
        }
    }

    fun addClient(name: String, phone: String, notes: String) {
        viewModelScope.launch {
            val newClient = ClientEntity(
                name = name,
                phone = phone,
                notes = notes
            )
            clientDao.insertClient(newClient)
        }
    }

    fun sessionsForClient(clientId: Long): Flow<List<SessionEntity>> {
        return sessionDao.getSessionsForClient(clientId)
    }

    suspend fun insertSession(session: SessionEntity): Long {
        return sessionDao.insertSession(session)
    }
    
    suspend fun updateMappingImages(sessionId: Long, img1: String?, img2: String?, img3: String?) {
        sessionDao.updateMappingImages(sessionId, img1, img2, img3)
    }

    fun sessionById(sessionId: Long): Flow<SessionEntity?> {
        return sessionDao.getSessionById(sessionId)
    }

    fun deleteSession(session: SessionEntity) {
        viewModelScope.launch {
            sessionDao.deleteSession(session)
        }
    }

    fun updateClient(client: ClientEntity) {
        viewModelScope.launch {
            clientDao.updateClient(client)
        }
    }

    fun deleteClient(client: ClientEntity) {
        viewModelScope.launch {
            clientDao.deleteClient(client)
        }
    }
}

