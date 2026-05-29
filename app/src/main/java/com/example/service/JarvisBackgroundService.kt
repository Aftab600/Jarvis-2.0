package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.annotation.SuppressLint
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.data.database.JarvisDatabase
import com.example.data.repository.JarvisRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import android.speech.SpeechRecognizer
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.data.model.ChatEntity
import com.example.data.model.MemoryEntity
import java.util.Locale

class JarvisBackgroundService : Service() {

    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private lateinit var repository: JarvisRepository

    private var windowManager: WindowManager? = null
    private var floatingView: FloatingJarvisView? = null
    private var isFloatingViewAdded = false
    private val mainHandler = Handler(Looper.getMainLooper())

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var isRecognitionRequestActive = false

    companion object {
        const val CHANNEL_ID = "jarvis_background_channel"
        const val NOTIFICATION_ID = 1107

        const val ACTION_START = "com.example.ACTION_START"
        const val ACTION_STOP = "com.example.ACTION_STOP"
        const val ACTION_UPDATE_AUTO_LISTENING = "com.example.ACTION_UPDATE_AUTO_LISTENING"

        val isServiceListening = MutableStateFlow(false)
        val isServiceTalking = MutableStateFlow(false)
        val isServiceProcessing = MutableStateFlow(false)
        val serviceSpeechError = MutableStateFlow<String?>(null)
        val isAppTyping = MutableStateFlow(false)

        @SuppressLint("StaticFieldLeak")
        private var instance: JarvisBackgroundService? = null

        var isAppInForeground: Boolean = false
            set(value) {
                field = value
                instance?.updateFloatingVisibility()
            }
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val dao = JarvisDatabase.getDatabase(this).jarvisDao()
        repository = JarvisRepository(dao, this)
        createNotificationChannel()

        // Sync and monitor foreground typing state to auto-pause/resume listening
        serviceScope.launch {
            isAppTyping.collect { typing ->
                if (typing) {
                    stopBackgroundListening()
                } else {
                    if (repository.autoListeningEnabled) {
                        startBackgroundListening()
                    }
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_START

        if (action == ACTION_STOP) {
            stopBackgroundMode()
        } else if (action == ACTION_UPDATE_AUTO_LISTENING) {
            if (repository.autoListeningEnabled) {
                initTts()
                startBackgroundListening()
            } else {
                stopBackgroundListening()
            }
        } else {
            startForegroundService()
            if (repository.autoListeningEnabled) {
                initTts()
                startBackgroundListening()
            }
        }

        return START_STICKY
    }

    private fun startForegroundService() {
        val notification = buildServiceNotification("Jarvis Active Status", "Scientific intelligence matrices are standing by.")
        
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            e.printStackTrace()
            try {
                // Defensive fallback to plain startForeground if type permission check fails temporarily
                startForeground(NOTIFICATION_ID, notification)
            } catch (ex: Exception) {
                ex.printStackTrace()
            }
        }

        // Keep repository synced
        serviceScope.launch {
            repository.backgroundRunEnabled = true
        }

        updateFloatingVisibility()
    }

    private fun stopBackgroundMode() {
        serviceScope.launch {
            repository.backgroundRunEnabled = false
            stopBackgroundListening()
            try {
                tts?.stop()
                tts?.shutdown()
            } catch (e: Exception) {
                e.printStackTrace()
            }
            tts = null
            removeFloatingView()
            stopSelf()
        }
    }

    fun updateFloatingVisibility() {
        mainHandler.post {
            if (isAppInForeground || !repository.floatingOverlayEnabled) {
                removeFloatingView()
            } else {
                showFloatingView()
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showFloatingView() {
        if (isFloatingViewAdded || !Settings.canDrawOverlays(this)) return

        val layoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            },
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            // Position to middle-right of screen by default
            val metrics = resources.displayMetrics
            x = metrics.widthPixels - (80 * metrics.density).toInt()
            y = (metrics.heightPixels * 0.35f).toInt()
        }

        val view = FloatingJarvisView(this)

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var dragStartedTime = 0L

        view.setOnTouchListener { _, event ->
            try {
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        initialX = layoutParams.x
                        initialY = layoutParams.y
                        initialTouchX = event.rawX
                        initialTouchY = event.rawY
                        dragStartedTime = System.currentTimeMillis()
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = event.rawX - initialTouchX
                        val dy = event.rawY - initialTouchY
                        layoutParams.x = initialX + dx.toInt()
                        layoutParams.y = initialY + dy.toInt()

                        // Boundary checking for screen limits
                        val metrics = resources.displayMetrics
                        val maxX = metrics.widthPixels - view.width
                        val maxY = metrics.heightPixels - view.height
                        layoutParams.x = layoutParams.x.coerceIn(0, maxX)
                        layoutParams.y = layoutParams.y.coerceIn(100, maxY)

                        windowManager?.updateViewLayout(view, layoutParams)
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        val finishTime = System.currentTimeMillis()
                        val dx = Math.abs(event.rawX - initialTouchX)
                        val dy = Math.abs(event.rawY - initialTouchY)

                        // Treat as click/tap if movement was negligible (< 10px) and fast (< 250ms)
                        if (dx < 10f && dy < 10f && (finishTime - dragStartedTime) < 250L) {
                            launchMainApp()
                        }
                        true
                    }
                    else -> false
                }
            } catch (e: Exception) {
                e.printStackTrace()
                false
            }
        }

        try {
            windowManager?.addView(view, layoutParams)
            floatingView = view
            isFloatingViewAdded = true
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun removeFloatingView() {
        if (!isFloatingViewAdded) return
        try {
            floatingView?.let { windowManager?.removeView(it) }
            floatingView = null
            isFloatingViewAdded = false
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun launchMainApp() {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            putExtra("TRIGGER_VOICE", true) // Bring app to the front and trigger the vocal core instantly!
        }
        startActivity(launchIntent)
    }

    private fun buildServiceNotification(title: String, text: String): Notification {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra("TRIGGER_VOICE", true)
        }

        val pendingIntentFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }

        val contentPendingIntent = PendingIntent.getActivity(
            this, 0, intent, pendingIntentFlags
        )

        val stopIntent = Intent(this, JarvisBackgroundService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this, 1, stopIntent, pendingIntentFlags
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(contentPendingIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Deactivate", stopPendingIntent)
            .addAction(android.R.drawable.ic_btn_speak_now, "Talk to Jarvis", contentPendingIntent)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = "Jarvis Standby Service"
            val descriptionText = "Handles standby tasks, background running metrics, and voice trigger routing."
            val importance = NotificationManager.IMPORTANCE_LOW
            val channel = NotificationChannel(CHANNEL_ID, name, importance).apply {
                description = descriptionText
            }
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        removeFloatingView()
        instance = null
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun initTts() {
        if (tts == null) {
            tts = TextToSpeech(this) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    tts?.let { t ->
                        t.language = Locale.US
                        t.setPitch(repository.voicePitch)
                        t.setSpeechRate(repository.voiceRate)
                        t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) {
                                isServiceTalking.value = true
                                isServiceListening.value = false
                            }

                            override fun onDone(utteranceId: String?) {
                                isServiceTalking.value = false
                                if (repository.autoListeningEnabled) {
                                    mainHandler.post {
                                        startBackgroundListening()
                                    }
                                }
                            }

                            @Deprecated("Deprecated in Java")
                            override fun onError(utteranceId: String?) {
                                isServiceTalking.value = false
                                if (repository.autoListeningEnabled) {
                                    mainHandler.post {
                                        startBackgroundListening()
                                    }
                                }
                            }
                        })
                    }
                }
            }
        }
    }

    private fun speakText(text: String) {
        initTts()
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

        if (repository.isLowPowerMode) {
            val shortText = if (text.length > 100) text.substring(0, 97) + "..." else text
            tts?.speak(shortText, TextToSpeech.QUEUE_FLUSH, null, "jarvis_bg_tts")
        } else {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis_bg_tts")
        }
    }

    private fun startBackgroundListening() {
        if (!repository.autoListeningEnabled) return
        if (isServiceTalking.value || isServiceProcessing.value || isAppTyping.value) return
        if (isRecognitionRequestActive) return

        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Log.e("JarvisBgService", "Speech recognition is not functional on this build.")
            return
        }

        if (androidx.core.content.ContextCompat.checkSelfPermission(
                this,
                android.Manifest.permission.RECORD_AUDIO
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            Log.e("JarvisBgService", "RECORD_AUDIO is not granted. Cannot start listening.")
            return
        }

        isRecognitionRequestActive = true

        mainHandler.post {
            try {
                if (speechRecognizer == null) {
                    speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
                        setRecognitionListener(object : RecognitionListener {
                            override fun onReadyForSpeech(params: Bundle?) {
                                isServiceListening.value = true
                                serviceSpeechError.value = null
                            }

                            override fun onBeginningOfSpeech() {}
                            override fun onRmsChanged(rmsdB: Float) {}
                            override fun onBufferReceived(buffer: ByteArray?) {}

                            override fun onEndOfSpeech() {
                                isServiceListening.value = false
                            }

                            override fun onError(error: Int) {
                                isServiceListening.value = false
                                isRecognitionRequestActive = false
                                val msg = when (error) {
                                    SpeechRecognizer.ERROR_AUDIO -> "Audio recording error"
                                    SpeechRecognizer.ERROR_CLIENT -> "Client connection timeout"
                                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Permissions required"
                                    SpeechRecognizer.ERROR_NETWORK -> "Network protocol failure"
                                    SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Response link timed out"
                                    SpeechRecognizer.ERROR_NO_MATCH -> "No speech matched"
                                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Vocal core occupied"
                                    SpeechRecognizer.ERROR_SERVER -> "Server dispatch failure"
                                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected"
                                    else -> "Speech error: $error"
                                }
                                Log.d("JarvisBgService", "Background recognizer error: $msg")

                                if (repository.autoListeningEnabled && !isServiceTalking.value && !isServiceProcessing.value && !isAppTyping.value) {
                                    val delay = if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 1500L else 1000L
                                    mainHandler.postDelayed({
                                        startBackgroundListening()
                                    }, delay)
                                }
                            }

                            override fun onResults(results: Bundle?) {
                                isRecognitionRequestActive = false
                                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                val text = matches?.firstOrNull() ?: ""
                                if (text.isNotEmpty() && repository.autoListeningEnabled && !isAppTyping.value) {
                                    processBackgroundQuery(text)
                                } else {
                                    if (repository.autoListeningEnabled && !isServiceTalking.value && !isServiceProcessing.value && !isAppTyping.value) {
                                        mainHandler.postDelayed({
                                            startBackgroundListening()
                                        }, 1000)
                                    }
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
                isServiceListening.value = false
                isRecognitionRequestActive = false
                Log.e("JarvisBgService", "Failed starting background recognition: ${e.message}")
                if (repository.autoListeningEnabled && !isAppTyping.value) {
                    mainHandler.postDelayed({ startBackgroundListening() }, 2000)
                }
            }
        }
    }

    private fun stopBackgroundListening() {
        try {
            speechRecognizer?.stopListening()
            speechRecognizer?.destroy()
            speechRecognizer = null
        } catch (e: Exception) {
            e.printStackTrace()
        }
        isServiceListening.value = false
        isRecognitionRequestActive = false
    }

    private fun processBackgroundQuery(query: String) {
        if (query.trim().isEmpty()) return
        isServiceProcessing.value = true
        isServiceListening.value = false

        serviceScope.launch {
            try {
                repository.insertChat(ChatEntity(role = "user", message = query, isVoice = true))

                val lowerQuery = query.lowercase().trim()

                when {
                    lowerQuery.startsWith("remember that ") -> {
                        val factContent = query.substring(14).trim()
                        if (factContent.isNotEmpty()) {
                            val category = "General"
                            repository.insertMemory(MemoryEntity(fact = factContent, category = category))
                            val answer = "I have integrated this new fact into my primary cognitive memory, Sir."
                            repository.insertChat(ChatEntity(role = "model", message = answer))
                            speakText(answer)
                        } else {
                            val answer = "Sir, what fact would you like me to remember?"
                            repository.insertChat(ChatEntity(role = "model", message = answer))
                            speakText(answer)
                        }
                    }
                    lowerQuery == "clear database" || lowerQuery == "erase memories" -> {
                        repository.clearMemories()
                        repository.clearChatHistory()
                        val answer = "Memory matrices wiped successfully, Sir. Clean slate initialized."
                        repository.insertChat(ChatEntity(role = "model", message = answer))
                        speakText(answer)
                    }
                    else -> {
                        val words = lowerQuery.split(" ").filter { it.length > 4 }
                        val relevantFacts = mutableListOf<String>()
                        for (w in words) {
                            repository.searchMemories(w).forEach { m ->
                                if (!relevantFacts.contains(m.fact)) relevantFacts.add(m.fact)
                            }
                        }

                        val contextBuilder = java.lang.StringBuilder()
                        if (relevantFacts.isNotEmpty()) {
                            contextBuilder.append("User facts in memory:\n")
                            relevantFacts.forEach { contextBuilder.append("- $it\n") }
                        }

                        val finalPrompt = if (contextBuilder.isNotEmpty()) {
                            contextBuilder.toString() + "\nRequest: " + query
                        } else {
                            query
                        }

                        val answer = com.example.data.api.JarvisAiClient.generateContent(
                            prompt = finalPrompt,
                            systemInstruction = repository.systemInstruction,
                            chatHistory = emptyList(),
                            maxWordsLimit = repository.maxResponseWords
                        )

                        repository.insertChat(ChatEntity(role = "model", message = answer))
                        speakText(answer)
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
                speakText("Error in processing communication matrix: ${e.localizedMessage}")
            } finally {
                isServiceProcessing.value = false
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? {
        return null
    }
}
