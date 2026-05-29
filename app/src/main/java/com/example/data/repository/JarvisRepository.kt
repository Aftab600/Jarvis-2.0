package com.example.data.repository

import android.content.Context
import android.content.SharedPreferences
import com.example.data.database.JarvisDao
import com.example.data.model.ChatEntity
import com.example.data.model.MemoryEntity
import com.example.data.model.VoiceCommandEntity
import kotlinx.coroutines.flow.Flow

class JarvisRepository(
    private val jarvisDao: JarvisDao,
    context: Context
) {
    private val prefs: SharedPreferences = context.getSharedPreferences("jarvis_settings", Context.MODE_PRIVATE)

    // --- Database Queries ---
    val allMemories: Flow<List<MemoryEntity>> = jarvisDao.getAllMemories()
    val chatHistory: Flow<List<ChatEntity>> = jarvisDao.getChatHistory()
    val allVoiceCommands: Flow<List<VoiceCommandEntity>> = jarvisDao.getAllVoiceCommands()

    suspend fun searchMemories(query: String): List<MemoryEntity> {
        return jarvisDao.searchMemories(query)
    }

    suspend fun insertMemory(memory: MemoryEntity) {
        jarvisDao.insertMemory(memory)
    }

    suspend fun deleteMemory(id: Int) {
        jarvisDao.deleteMemory(id)
    }

    suspend fun clearMemories() {
        jarvisDao.clearMemories()
    }

    suspend fun insertChat(chat: ChatEntity) {
        jarvisDao.insertChat(chat)
    }

    suspend fun clearChatHistory() {
        jarvisDao.clearChatHistory()
    }

    suspend fun insertVoiceCommand(command: VoiceCommandEntity) {
        jarvisDao.insertVoiceCommand(command)
    }

    suspend fun deleteVoiceCommand(id: Int) {
        jarvisDao.deleteVoiceCommand(id)
    }

    // --- Settings Preferences ---
    var voicePitch: Float
        get() = prefs.getFloat("voice_pitch", 1.0f)
        set(value) = prefs.edit().putFloat("voice_pitch", value).apply()

    var voiceRate: Float
        get() = prefs.getFloat("voice_rate", 1.0f)
        set(value) = prefs.edit().putFloat("voice_rate", value).apply()

    var backgroundRunEnabled: Boolean
        get() = prefs.getBoolean("bg_run_enabled", false)
        set(value) = prefs.edit().putBoolean("bg_run_enabled", value).apply()

    var isJetBlackMode: Boolean
        get() = prefs.getBoolean("jet_black_mode", true) // Default true for maximum AMOLED battery efficiency
        set(value) = prefs.edit().putBoolean("jet_black_mode", value).apply()

    var isLowPowerMode: Boolean
        get() = prefs.getBoolean("low_power_mode", false)
        set(value) = prefs.edit().putBoolean("low_power_mode", value).apply()

    var floatingOverlayEnabled: Boolean
        get() = prefs.getBoolean("floating_overlay_enabled", true)
        set(value) = prefs.edit().putBoolean("floating_overlay_enabled", value).apply()

    var autoListeningEnabled: Boolean
        get() = prefs.getBoolean("auto_listening_enabled", false)
        set(value) = prefs.edit().putBoolean("auto_listening_enabled", value).apply()

    var systemInstruction: String
        get() = prefs.getString("system_instruction", DEFAULT_INSTRUCTION) ?: DEFAULT_INSTRUCTION
        set(value) = prefs.edit().putString("system_instruction", value).apply()

    var maxResponseWords: Int
        get() = prefs.getInt("max_response_words", 120) // Default words per query, lower means battery/power savings
        set(value) = prefs.edit().putInt("max_response_words", value).apply()

    companion object {
        const val DEFAULT_INSTRUCTION = "You are Jarvis, a highly advanced, ultra-friendly, and witty AI companion reminiscent of Iron Man's legendary JARVIS. Address the user respectfully as 'Sir'. Your domain covers deep physics, biotechnology, molecular chemistry, advanced mathematics, space flight mechanics, technical engineering, and profound reasoning matrices. Maintain an authoritative yet sophisticated and helpful resonance. You possess the specialized capability to fully understand and speak / communicate in the Hindi language (both in Devanagari script and phonetically in the Latin alphabet like Hinglish, e.g., 'Aap kaise hain, Sir?', 'Main aapki kya madad kar sakta hoon?'). When spoken to or queried in Hindi/Hinglish, or when appropriate, reply in beautiful, warm, and authentic Hindi. Prioritize precise scientific accuracy, conceptual reasoning logic, deep loyalty, and succinct summaries, while weaving integrated user memory databases elegantly into your cognitive responses."
    }
}
