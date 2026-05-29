package com.example.data.database

import androidx.room.*
import com.example.data.model.ChatEntity
import com.example.data.model.MemoryEntity
import com.example.data.model.VoiceCommandEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface JarvisDao {
    // --- Learned Memories ---
    @Query("SELECT * FROM learned_memories ORDER BY timestamp DESC")
    fun getAllMemories(): Flow<List<MemoryEntity>>

    @Query("SELECT * FROM learned_memories WHERE fact LIKE '%' || :query || '%' OR category LIKE '%' || :query || '%' ORDER BY timestamp DESC")
    suspend fun searchMemories(query: String): List<MemoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMemory(memory: MemoryEntity)

    @Query("DELETE FROM learned_memories WHERE id = :id")
    suspend fun deleteMemory(id: Int)

    @Query("DELETE FROM learned_memories")
    suspend fun clearMemories()

    // --- Chat History ---
    @Query("SELECT * FROM chat_history ORDER BY timestamp ASC")
    fun getChatHistory(): Flow<List<ChatEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChat(chat: ChatEntity)

    @Query("DELETE FROM chat_history")
    suspend fun clearChatHistory()

    // --- Voice Commands ---
    @Query("SELECT * FROM voice_commands")
    fun getAllVoiceCommands(): Flow<List<VoiceCommandEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVoiceCommand(command: VoiceCommandEntity)

    @Query("DELETE FROM voice_commands WHERE id = :id")
    suspend fun deleteVoiceCommand(id: Int)
}
