package com.example.ui.viewmodel

import android.app.Application
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.api.JarvisAiClient
import com.example.data.database.JarvisDatabase
import com.example.data.model.ChatEntity
import com.example.data.model.MemoryEntity
import com.example.data.model.VoiceCommandEntity
import com.example.data.repository.JarvisRepository
import com.example.service.JarvisBackgroundService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale

enum class VisualType {
    STARFIELD, DNA, TESSERACT, MATRIX, ATOM
}

data class TopicVisual(
    val topic: String,
    val summary: String,
    val imageUrl: String,
    val visualType: VisualType
)

class JarvisViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: JarvisRepository
    private var tts: TextToSpeech? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private var isRecognitionRequestActive = false

    // --- State flows ---
    private val _topicVisuals = MutableStateFlow<List<TopicVisual>>(emptyList())
    val topicVisuals: StateFlow<List<TopicVisual>> = _topicVisuals.asStateFlow()

    private val _currentVisualIndex = MutableStateFlow(0)
    val currentVisualIndex: StateFlow<Int> = _currentVisualIndex.asStateFlow()

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = combine(
        _isListening,
        JarvisBackgroundService.isServiceListening
    ) { local, service -> local || service }
    .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = combine(
        _isLoading,
        JarvisBackgroundService.isServiceProcessing
    ) { local, service -> local || service }
    .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _speechError = MutableStateFlow<String?>(null)
    val speechError: StateFlow<String?> = combine(
        _speechError,
        JarvisBackgroundService.serviceSpeechError
    ) { local, service -> local ?: service }
    .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    // Preferences configuration state
    private val _voicePitch = MutableStateFlow(1.0f)
    val voicePitch: StateFlow<Float> = _voicePitch.asStateFlow()

    private val _voiceRate = MutableStateFlow(1.0f)
    val voiceRate: StateFlow<Float> = _voiceRate.asStateFlow()

    private val _backgroundRun = MutableStateFlow(false)
    val backgroundRun: StateFlow<Boolean> = _backgroundRun.asStateFlow()

    private val _jetBlackMode = MutableStateFlow(true)
    val jetBlackMode: StateFlow<Boolean> = _jetBlackMode.asStateFlow()

    private val _lowPowerMode = MutableStateFlow(false)
    val lowPowerMode: StateFlow<Boolean> = _lowPowerMode.asStateFlow()

    private val _floatingOverlayEnabled = MutableStateFlow(true)
    val floatingOverlayEnabled: StateFlow<Boolean> = _floatingOverlayEnabled.asStateFlow()

    private val _autoListeningEnabled = MutableStateFlow(false)
    val autoListeningEnabled: StateFlow<Boolean> = _autoListeningEnabled.asStateFlow()

    private val _maxWords = MutableStateFlow(120)
    val maxWords: StateFlow<Int> = _maxWords.asStateFlow()

    private val _systemInstruction = MutableStateFlow(JarvisRepository.DEFAULT_INSTRUCTION)
    val systemInstruction: StateFlow<String> = _systemInstruction.asStateFlow()

    init {
        val database = JarvisDatabase.getDatabase(application)
        repository = JarvisRepository(database.jarvisDao(), application)

        // Read initial preferenced states
        _voicePitch.value = repository.voicePitch
        _voiceRate.value = repository.voiceRate
        _backgroundRun.value = repository.backgroundRunEnabled
        _jetBlackMode.value = repository.isJetBlackMode
        _lowPowerMode.value = repository.isLowPowerMode
        _floatingOverlayEnabled.value = repository.floatingOverlayEnabled
        _autoListeningEnabled.value = repository.autoListeningEnabled
        _maxWords.value = repository.maxResponseWords
        var storedInstruction = repository.systemInstruction
        if (storedInstruction.contains("Sylheti") || !storedInstruction.contains("Hindi")) {
            repository.systemInstruction = JarvisRepository.DEFAULT_INSTRUCTION
            storedInstruction = JarvisRepository.DEFAULT_INSTRUCTION
        }
        _systemInstruction.value = storedInstruction

        initializeTts()
        loadDefaultTopicVisuals()
    }

    private fun loadDefaultTopicVisuals() {
        _topicVisuals.value = listOf(
            TopicVisual(
                topic = "Deep-Space Exploration Core",
                summary = "Analyzing telemetry streams from active planetary deep space telescope arrays, mapping visual gravitational lensing anomalies around celestial sectors, and tracking simulated stellar navigation routes.",
                imageUrl = "https://images.unsplash.com/photo-1614728894747-a83421e2b9c9?q=80&w=600",
                visualType = VisualType.STARFIELD
            ),
            TopicVisual(
                topic = "Organic DNA Sequence Synthesis",
                summary = "Mapping bio-molecular helical representations of human genome sequences, analyzing molecular structural integrity, and visualizing atomic molecular carbon rungs.",
                imageUrl = "https://images.unsplash.com/photo-1530026405186-ed1ea0ac7a63?q=80&w=600",
                visualType = VisualType.DNA
            ),
            TopicVisual(
                topic = "Quantum Superposition Grid",
                summary = "Modeling non-Euclidean quantum computer gates, maintaining dynamic qubit superposition lattice matrices, and processing encrypted cryptographic tesseract states.",
                imageUrl = "https://images.unsplash.com/photo-1634017839464-5c339ebe3cb4?q=80&w=600",
                visualType = VisualType.TESSERACT
            ),
            TopicVisual(
                topic = "Cognitive Neural Net Matrix",
                summary = "Visualizing synaptic weight optimization matrices under deep transformers, processing multi-channel cognitive reasoning steps, and tracking AI verbal core diagnostics.",
                imageUrl = "https://images.unsplash.com/photo-1620712943543-bcc4688e7485?q=80&w=600",
                visualType = VisualType.MATRIX
            ),
            TopicVisual(
                topic = "Thermonuclear Atomic Reactor",
                summary = "Simulating stable subatomic particles within nuclear fusion core grids, visualizing orbital electron tracking states, and analyzing molecular decay parameters for energy grids.",
                imageUrl = "https://images.unsplash.com/photo-1532187863486-abf9d39d66e8?q=80&w=600",
                visualType = VisualType.ATOM
            )
        )
    }

    fun addTopicVisual(topic: String, summary: String, type: VisualType? = null) {
        val determinedType = type ?: when {
            topic.lowercase().contains("dna") || topic.lowercase().contains("bio") || topic.lowercase().contains("life") || topic.lowercase().contains("organ") -> VisualType.DNA
            topic.lowercase().contains("atom") || topic.lowercase().contains("nuclear") || topic.lowercase().contains("phys") || topic.lowercase().contains("chem") -> VisualType.ATOM
            topic.lowercase().contains("space") || topic.lowercase().contains("star") || topic.lowercase().contains("planet") || topic.lowercase().contains("mars") || topic.lowercase().contains("galaxy") -> VisualType.STARFIELD
            topic.lowercase().contains("neural") || topic.lowercase().contains("ai") || topic.lowercase().contains("network") || topic.lowercase().contains("mind") || topic.lowercase().contains("learn") -> VisualType.MATRIX
            else -> VisualType.TESSERACT
        }

        val imageUrl = when (determinedType) {
            VisualType.DNA -> "https://images.unsplash.com/photo-1530026405186-ed1ea0ac7a63?q=80&w=600"
            VisualType.ATOM -> "https://images.unsplash.com/photo-1532187863486-abf9d39d66e8?q=80&w=600"
            VisualType.STARFIELD -> "https://images.unsplash.com/photo-1614728894747-a83421e2b9c9?q=80&w=600"
            VisualType.MATRIX -> "https://images.unsplash.com/photo-1620712943543-bcc4688e7485?q=80&w=600"
            VisualType.TESSERACT -> "https://images.unsplash.com/photo-1634017839464-5c339ebe3cb4?q=80&w=600"
        }

        val newVisual = TopicVisual(
            topic = topic,
            summary = summary,
            imageUrl = imageUrl,
            visualType = determinedType
        )
        val updatedList = (listOf(newVisual) + _topicVisuals.value).take(12)
        _topicVisuals.value = updatedList
        _currentVisualIndex.value = 0
    }

    fun selectVisualIndex(index: Int) {
        _currentVisualIndex.value = index
    }

    // --- Repositories exposure ---
    val chatHistory: StateFlow<List<ChatEntity>> = repository.chatHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val memories: StateFlow<List<MemoryEntity>> = repository.allMemories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val voiceCommands: StateFlow<List<VoiceCommandEntity>> = repository.allVoiceCommands
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Initialize TTS
    private fun initializeTts() {
        tts = TextToSpeech(getApplication()) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.let {
                    val result = it.setLanguage(Locale.US)
                    if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                        Log.e("JarvisViewModel", "US Locale not supported for TTS")
                    } else {
                        applyTtsSettings()
                    }
                }
            } else {
                Log.e("JarvisViewModel", "TTS initialization failed")
            }
        }
    }

    private fun applyTtsSettings() {
        tts?.setPitch(_voicePitch.value)
        tts?.setSpeechRate(_voiceRate.value)
    }

    fun speak(text: String) {
        val hasHindi = text.any { it.code in 0x0900..0x097F } || 
                text.contains("hai", ignoreCase = true) || 
                text.contains("hoon", ignoreCase = true) || 
                text.contains("aap ", ignoreCase = true) || 
                text.contains("namaste", ignoreCase = true) || 
                text.contains("kaise", ignoreCase = true)
        val targetLocale = if (hasHindi) Locale("hi", "IN") else Locale.US
        try {
            tts?.setLanguage(targetLocale)
        } catch (e: Exception) {
            e.printStackTrace()
        }

        if (_lowPowerMode.value) {
            // Power saving: Only speak basic summary or truncate long text to limit compute power
            val shortText = if (text.length > 100) text.substring(0, 97) + "..." else text
            tts?.speak(shortText, TextToSpeech.QUEUE_FLUSH, null, "jarvis_tts_id")
        } else {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis_tts_id")
        }
    }

    fun stopSpeaking() {
        tts?.stop()
    }

    // Settings actions
    fun setVoicePitch(pitch: Float) {
        _voicePitch.value = pitch
        repository.voicePitch = pitch
        applyTtsSettings()
    }

    fun setVoiceRate(rate: Float) {
        _voiceRate.value = rate
        repository.voiceRate = rate
        applyTtsSettings()
    }

    fun setJetBlackMode(enabled: Boolean) {
        _jetBlackMode.value = enabled
        repository.isJetBlackMode = enabled
    }

    fun setLowPowerMode(enabled: Boolean) {
        _lowPowerMode.value = enabled
        repository.isLowPowerMode = enabled
        if (enabled) {
            // Automatically limit response depth to conserve CPU/cellular energy
            setMaxWords(60)
            speak("Low energy matrix activated, Sir. Response limit constrained.")
        } else {
            setMaxWords(120)
            speak("Full battery performance initialized.")
        }
    }

    fun setFloatingOverlayEnabled(enabled: Boolean) {
        _floatingOverlayEnabled.value = enabled
        repository.floatingOverlayEnabled = enabled
        
        val intent = Intent(getApplication(), JarvisBackgroundService::class.java)
        if (repository.backgroundRunEnabled) {
            intent.action = JarvisBackgroundService.ACTION_START
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                getApplication<Application>().startForegroundService(intent)
            } else {
                getApplication<Application>().startService(intent)
            }
        }
    }

    fun setAutoListeningEnabled(enabled: Boolean) {
        _autoListeningEnabled.value = enabled
        repository.autoListeningEnabled = enabled
        
        val intent = Intent(getApplication(), JarvisBackgroundService::class.java).apply {
            action = JarvisBackgroundService.ACTION_UPDATE_AUTO_LISTENING
        }
        
        if (enabled && !repository.backgroundRunEnabled) {
            _backgroundRun.value = true
            repository.backgroundRunEnabled = true
        }
        
        try {
            getApplication<Application>().startService(intent)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun setMaxWords(words: Int) {
        _maxWords.value = words
        repository.maxResponseWords = words
    }

    fun setSystemInstruction(instruction: String) {
        _systemInstruction.value = instruction
        repository.systemInstruction = instruction
    }

    fun setBackgroundRun(enabled: Boolean) {
        _backgroundRun.value = enabled
        repository.backgroundRunEnabled = enabled
        
        val intent = Intent(getApplication(), JarvisBackgroundService::class.java)
        if (enabled) {
            intent.action = JarvisBackgroundService.ACTION_START
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                getApplication<Application>().startForegroundService(intent)
            } else {
                getApplication<Application>().startService(intent)
            }
            showToast("Jarvis Standby Service Activated")
        } else {
            intent.action = JarvisBackgroundService.ACTION_STOP
            getApplication<Application>().startService(intent)
            showToast("Jarvis Standby Service Terminated")
        }
    }

    // --- Core Natural Language Voice Recognition & Processing (NLP) ---
    private fun processUserQuery(query: String, isFromVoice: Boolean = false) {
        if (query.trim().isEmpty()) return

        stopSpeaking()
        _isLoading.value = true

        viewModelScope.launch {
            // Save query in chat history database
            repository.insertChat(ChatEntity(role = "user", message = query, isVoice = isFromVoice))

            // Match Voice Commands or execute natural NLP tasks locally first if possible
            val lowerQuery = query.lowercase().trim()
            
            when {
                // Command type 1: Self-Learning Fact entry ("remember that ...")
                lowerQuery.startsWith("remember that ") -> {
                    val factContent = query.substring(14).trim()
                    if (factContent.isNotEmpty()) {
                        // Classify category based on key metrics - set like for everything, not just science!
                        val category = when {
                            lowerQuery.contains("work") || lowerQuery.contains("job") || lowerQuery.contains("office") || lowerQuery.contains("meet") -> "Work"
                            lowerQuery.contains("remind") || lowerQuery.contains("todo") || lowerQuery.contains("task") || lowerQuery.contains("calendar") -> "Reminders"
                            lowerQuery.contains("code") || lowerQuery.contains("program") || lowerQuery.contains("tech") || lowerQuery.contains("api") || lowerQuery.contains("computer") -> "Tech"
                            lowerQuery.contains("money") || lowerQuery.contains("finance") || lowerQuery.contains("business") || lowerQuery.contains("invest") -> "Business"
                            lowerQuery.contains("person") || lowerQuery.contains("log") || lowerQuery.contains("diary") || lowerQuery.contains("private") -> "Personal"
                            lowerQuery.contains("physics") || lowerQuery.contains("chem") || lowerQuery.contains("science") -> "Science"
                            else -> "General"
                        }
                        
                        repository.insertMemory(MemoryEntity(fact = factContent, category = category))
                        
                        val confirmation = "I have integrated this new fact into my primary cognitive memory, Sir. Associated category: $category."
                        repository.insertChat(ChatEntity(role = "model", message = confirmation))
                        speak(confirmation)
                    } else {
                        val reply = "Sir, what fact would you like me to remember? Please state it clearly."
                        repository.insertChat(ChatEntity(role = "model", message = reply))
                        speak(reply)
                    }
                    _isLoading.value = false
                }

                // Command type 2: Command triggers / Settings tuning
                lowerQuery == "activate battery saver" || lowerQuery == "activate low power mode" -> {
                    setLowPowerMode(true)
                    repository.insertChat(ChatEntity(role = "model", message = "System telemetry successfully adjusted. Eco-black constraints active, Sir."))
                    _isLoading.value = false
                }

                lowerQuery == "disable battery saver" || lowerQuery == "disable low power mode" -> {
                    setLowPowerMode(false)
                    repository.insertChat(ChatEntity(role = "model", message = "Maximum throughput matrices returned online, Sir."))
                    _isLoading.value = false
                }

                lowerQuery == "activate background mode" || lowerQuery == "turn on standby" -> {
                    setBackgroundRun(true)
                    repository.insertChat(ChatEntity(role = "model", message = "Jarvis background telemetry initialized. Standby service operational."))
                    _isLoading.value = false
                }

                lowerQuery == "disable background mode" || lowerQuery == "turn off standby" -> {
                    setBackgroundRun(false)
                    repository.insertChat(ChatEntity(role = "model", message = "Standby telemetry suspended."))
                    _isLoading.value = false
                }

                lowerQuery == "clear database" || lowerQuery == "erase memories" -> {
                    repository.clearMemories()
                    repository.clearChatHistory()
                    val response = "Memory matrices wiped successfully, Sir. Clean slate initialized."
                    repository.insertChat(ChatEntity(role = "model", message = response))
                    speak(response)
                    _isLoading.value = false
                }

                // Command type 3: Conversational scientific query (Retrieve relevant facts securely)
                else -> {
                    // Extract potential scientific words to query our local Self-Learning memory database
                    val words = lowerQuery.split(" ").filter { it.length > 4 }
                    val relevantFacts = mutableListOf<String>()
                    
                    for (word in words) {
                        val matching = repository.searchMemories(word)
                        matching.forEach { memory ->
                            if (!relevantFacts.contains(memory.fact)) {
                                relevantFacts.add(memory.fact)
                            }
                        }
                    }

                    // Build context prompt
                    val contextBuilder = StringBuilder()
                    if (relevantFacts.isNotEmpty()) {
                        contextBuilder.append("Here is relevant scientific context previously stored in your memory banks by the investigator:\n")
                        relevantFacts.forEachIndexed { idx, fact ->
                            contextBuilder.append("- $fact\n")
                        }
                        contextBuilder.append("\nIncorporate this knowledge seamlessly in answering the following request.\n")
                    }

                    val finalPrompt = if (contextBuilder.isNotEmpty()) {
                        contextBuilder.toString() + "\nRequest: " + query
                    } else {
                        query
                    }

                    // Format chat history for context to Gemini API
                    // Only send last 8 turns to optimize performance and save battery power!
                    val recentChats = repository.chatHistory
                        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
                        .value
                        .takeLast(8)
                        .map { Pair(it.role, it.message) }

                    val answer = JarvisAiClient.generateContent(
                        prompt = finalPrompt,
                        systemInstruction = _systemInstruction.value,
                        chatHistory = recentChats,
                        maxWordsLimit = _maxWords.value
                    )

                    repository.insertChat(ChatEntity(role = "model", message = answer))
                    // Add automatic topic visual entry with extracted name
                    val extractedTopic = if (query.length > 36) query.take(33) + "..." else query
                    addTopicVisual(extractedTopic, answer)
                    speak(answer)
                    _isLoading.value = false
                }
            }
        }
    }

    // Public method to submit text query manually
    fun submitTextQuery(query: String) {
        processUserQuery(query, isFromVoice = false)
    }

    // --- Speech Recognition Action Launcher ---
    fun startVoiceListening() {
        if (isRecognitionRequestActive) return
        _speechError.value = null
        stopSpeaking()

        val context = getApplication<Application>()
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            _speechError.value = "Speech recognition is not functional on this build. Fallback to manual entry interface."
            return
        }

        isRecognitionRequestActive = true

        try {
            if (speechRecognizer == null) {
                speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                    setRecognitionListener(object : RecognitionListener {
                        override fun onReadyForSpeech(params: Bundle?) {
                            _isListening.value = true
                        }

                        override fun onBeginningOfSpeech() {}

                        override fun onRmsChanged(rmsdB: Float) {}

                        override fun onBufferReceived(buffer: ByteArray?) {}

                        override fun onEndOfSpeech() {
                            _isListening.value = false
                        }

                        override fun onError(error: Int) {
                            _isListening.value = false
                            isRecognitionRequestActive = false
                            val message = when (error) {
                                SpeechRecognizer.ERROR_AUDIO -> "Audio recording error"
                                SpeechRecognizer.ERROR_CLIENT -> "Client connection timeout"
                                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Permission required for voice diagnostic"
                                SpeechRecognizer.ERROR_NETWORK -> "Network protocol failure"
                                SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Response link timed out"
                                SpeechRecognizer.ERROR_NO_MATCH -> "No vocal matched. State query again, Sir."
                                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Vocal core currently occupied"
                                SpeechRecognizer.ERROR_SERVER -> "Server dispatch failure"
                                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected"
                                else -> "Telemetry recognition error CODE: $error"
                            }
                            _speechError.value = message
                        }

                        override fun onResults(results: Bundle?) {
                            isRecognitionRequestActive = false
                            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            val recognizedText = matches?.firstOrNull() ?: ""
                            if (recognizedText.isNotEmpty()) {
                                processUserQuery(recognizedText, isFromVoice = true)
                            } else {
                                _speechError.value = "Unable to process verbal input. Speak clearly, Sir."
                            }
                        }

                        override fun onPartialResults(partialResults: Bundle?) {}

                        override fun onEvent(eventType: Int, params: Bundle?) {}
                    })
                }
            }

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US")
                putExtra("android.speech.extra.EXTRA_ADDITIONAL_LANGUAGES", arrayOf("hi-IN", "en-IN"))
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                
                // Request Google Online Server Engine for superior noise cancellation & primary speaker focus
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false)
                // Enable dictation mode for persistent and high voice sensitivity
                putExtra("android.speech.extra.DICTATION_MODE", true)
                // High-quality hands-free acoustic parameters to isolate near-field speech and filter far-field murmur/background voices
                putExtra("android.speech.extra.noise_suppression", true)
                putExtra("android.speech.extra.gain_control", true)
            }

            speechRecognizer?.startListening(intent)
        } catch (e: Exception) {
            _isListening.value = false
            isRecognitionRequestActive = false
            _speechError.value = "Vocal driver fault: ${e.localizedMessage}"
        }
    }

    fun stopVoiceListening() {
        try {
            speechRecognizer?.stopListening()
        } catch (e: Exception) {
            e.printStackTrace()
        }
        _isListening.value = false
        isRecognitionRequestActive = false
    }

    private val _isUserTyping = MutableStateFlow(false)
    val isUserTyping: StateFlow<Boolean> = _isUserTyping.asStateFlow()

    fun setUserTyping(typing: Boolean) {
        if (_isUserTyping.value == typing) return // Filter redundant event flows & recompositions
        _isUserTyping.value = typing
        try {
            JarvisBackgroundService.isAppTyping.value = typing
        } catch (e: Exception) {
            e.printStackTrace()
        }
        if (typing) {
            // Immediately stop any active foreground vocal listener session if user is entering text
            stopVoiceListening()
        }
    }

    fun addManualMemory(fact: String, category: String) {
        viewModelScope.launch {
            repository.insertMemory(MemoryEntity(fact = fact, category = category))
            showToast("Successfully educated Jarvis: $fact")
        }
    }

    fun deleteMemoryItem(id: Int) {
        viewModelScope.launch {
            repository.deleteMemory(id)
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearChatHistory()
            showToast("Vocal and intelligence histories wiped, Sir.")
        }
    }

    fun showToast(msg: String) {
        _toastMessage.value = msg
    }

    fun resetToast() {
        _toastMessage.value = null
    }

    override fun onCleared() {
        tts?.shutdown()
        speechRecognizer?.destroy()
        super.onCleared()
    }
}
