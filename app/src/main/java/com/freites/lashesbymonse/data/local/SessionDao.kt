package com.freites.lashesbymonse.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SessionDao {

    @Query("SELECT * FROM sessions WHERE clientId = :clientId ORDER BY date DESC")
    fun getSessionsForClient(clientId: Long): Flow<List<SessionEntity>>

    @Insert
    suspend fun insertSession(session: SessionEntity): Long

    @Query("SELECT * FROM sessions WHERE id = :sessionId LIMIT 1")
    fun getSessionById(sessionId: Long): Flow<SessionEntity?>

    @Delete
    suspend fun deleteSession(session: SessionEntity)
    
    @Query("UPDATE sessions SET mappingImage1 = :img1, mappingImage2 = :img2, mappingImage3 = :img3 WHERE id = :sessionId")
    suspend fun updateMappingImages(
        sessionId: Long,
        img1: String?,
        img2: String?,
        img3: String?
    )
}

