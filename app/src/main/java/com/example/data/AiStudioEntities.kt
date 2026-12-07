package com.example.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "ai_chat_messages")
data class AiChatMessageRecord(
    @PrimaryKey val id: String,
    val role: String,
    val text: String,
    val modelUsed: String = "",
    val groundedSourcesRaw: String = "",
    val createdAt: Long = System.currentTimeMillis()
) {
    val groundedSources: List<String>
        get() = if (groundedSourcesRaw.isBlank()) {
            emptyList()
        } else {
            groundedSourcesRaw.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
        }
}

@Entity(tableName = "ai_creations")
data class AiCreationRecord(
    @PrimaryKey val id: String,
    val kind: String,
    val title: String,
    val content: String,
    val modelUsed: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Dao
interface AiStudioDao {
    @Query("SELECT * FROM ai_chat_messages ORDER BY createdAt ASC")
    fun observeChatMessages(): Flow<List<AiChatMessageRecord>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChatMessage(message: AiChatMessageRecord)

    @Query("DELETE FROM ai_chat_messages")
    suspend fun clearChatMessages()

    @Query("SELECT * FROM ai_creations ORDER BY createdAt DESC")
    fun observeCreations(): Flow<List<AiCreationRecord>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCreation(creation: AiCreationRecord)

    @Query("DELETE FROM ai_creations WHERE id = :creationId")
    suspend fun deleteCreation(creationId: String)
}
