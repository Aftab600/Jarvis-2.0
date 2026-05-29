package com.example.data.api

import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object JarvisAiClient {
    private const val TAG = "JarvisAiClient"
    private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash:generateContent"

    private val client = OkHttpClient.Builder()
        .connectTimeout(45, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(45, TimeUnit.SECONDS)
        .build()

    suspend fun generateContent(
        prompt: String,
        systemInstruction: String,
        chatHistory: List<Pair<String, String>> = emptyList(), // role, message
        maxWordsLimit: Int = 120
    ): String = withContext(Dispatchers.IO) {
        val apiKey = BuildConfig.GEMINI_API_KEY
        if (apiKey.isEmpty() || apiKey == "MY_GEMINI_API_KEY_DEFAULT_VALUE" || apiKey == "MY_GEMINI_API_KEY") {
            return@withContext "Sir, my core AI communications key is unconfigured. Please input your GEMINI_API_KEY in the Secrets panel in Google AI Studio to unlock my research matrices."
        }

        try {
            val root = JSONObject()

            // 1. System instruction
            val systemContent = JSONObject()
            val systemPart = JSONObject().put("text", systemInstruction)
            systemContent.put("parts", JSONArray().put(systemPart))
            root.put("systemInstruction", systemContent)

            // 2. Contents (history + current query)
            val contentsArray = JSONArray()

            for (turn in chatHistory) {
                val turnContent = JSONObject()
                val mappedRole = if (turn.first.lowercase() == "user") "user" else "model"
                turnContent.put("role", mappedRole)

                val contentPart = JSONObject().put("text", turn.second)
                turnContent.put("parts", JSONArray().put(contentPart))
                contentsArray.put(turnContent)
            }

            // Current prompt
            val activeContent = JSONObject()
            activeContent.put("role", "user")
            
            // Instruct response constraints directly
            val customizedPrompt = "$prompt\n\n(Direct constraint instruction: Sir, keep the response under $maxWordsLimit words and structure it with succinct research metrics)."
            val activePart = JSONObject().put("text", customizedPrompt)
            activeContent.put("parts", JSONArray().put(activePart))
            contentsArray.put(activeContent)

            root.put("contents", contentsArray)

            // 3. Configurations
            val config = JSONObject()
            config.put("temperature", 0.5f)
            root.put("generationConfig", config)

            val mediaType = "application/json; charset=utf-8".toMediaType()
            val body = root.toString().toRequestBody(mediaType)

            val requestUrl = "$BASE_URL?key=$apiKey"
            val request = Request.Builder()
                .url(requestUrl)
                .post(body)
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val errorBody = response.body?.string() ?: ""
                    Log.e(TAG, "API failed response code: ${response.code}, body: $errorBody")
                    
                    // Specific message for 403 / 400 invalid key to help developer/user
                    if (response.code == 400 || response.code == 403) {
                        return@withContext "Sir, my link to the Google generative systems was rejected. Your API key might be invalid or unauthorized. Please re-check the key in the AI Studio Secrets Panel."
                    }
                    return@withContext "Apologies, Sir. My cognitive link reported an error code [${response.code}]: $errorBody"
                }

                val responseString = response.body?.string() ?: ""
                val responseJson = JSONObject(responseString)
                val candidates = responseJson.optJSONArray("candidates")
                if (candidates != null && candidates.length() > 0) {
                    val candidate = candidates.getJSONObject(0)
                    val contentObj = candidate.optJSONObject("content")
                    if (contentObj != null) {
                        val parts = contentObj.optJSONArray("parts")
                        if (parts != null && parts.length() > 0) {
                            return@withContext parts.getJSONObject(0).optString("text", "I was unable to formulate a verbal answer, Sir.")
                        }
                    }
                }
                "I receive only static from my cognitive core, Sir."
            }
        } catch (e: Exception) {
            Log.e(TAG, "Exception during Generative API call: ", e)
            "Sir, a telemetry interference has occurred: ${e.localizedMessage ?: "Connection state interrupted"}"
        }
    }
}
