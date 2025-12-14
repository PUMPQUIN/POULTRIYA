package com.example.poultriya

import android.util.Log
import com.google.gson.Gson
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

//#region GeminiClient Object
object GeminiClient {

    //#region Client Configuration
    // Extended timeouts to prevent timeout errors
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val gson = Gson()
    private const val TAG = "GeminiClient"
    //#endregion Client Configuration

    //#region Send Prompt Function
    /**
     * Sends a text prompt to Gemini 2.5 Flash API.
     */
    fun sendPrompt(prompt: String, apiKey: String, callback: (String?) -> Unit) {
        if (apiKey.isBlank()) {
            callback("❌ Missing Gemini API key. Please check your local.properties file.")
            return
        }

        //#region Request Body Preparation
        val requestBodyJson = gson.toJson(
            mapOf(
                "contents" to listOf(
                    mapOf(
                        "parts" to listOf(
                            mapOf("text" to prompt)
                        )
                    )
                )
            )
        )

        val requestBody = requestBodyJson.toRequestBody("application/json".toMediaType())

        // ✅ Updated Gemini 2.5 Flash endpoint
        val url =
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$apiKey"

        val request = Request.Builder()
            .url(url)
            .post(requestBody)
            .build()
        //#endregion Request Body Preparation

        Log.d(TAG, "📡 Sending request to Gemini 2.5 Flash...")

        //#region API Call
        client.newCall(request).enqueue(object : Callback {

            //#region Failure Handling
            override fun onFailure(call: Call, e: IOException) {
                Log.e(TAG, "❌ Gemini request failed: ${e.message}", e)
                callback("❌ Gemini request failed: ${e.message}\nCheck your internet connection.")
            }
            //#endregion Failure Handling

            //#region Response Handling
            override fun onResponse(call: Call, response: Response) {
                val bodyString = response.body?.string()
                Log.d(TAG, "📥 Response code: ${response.code}")

                if (!response.isSuccessful || bodyString.isNullOrEmpty()) {
                    callback("⚠️ Gemini API error ${response.code}: ${bodyString ?: "Unknown error"}")
                    return
                }

                try {
                    val json = gson.fromJson(bodyString, Map::class.java)
                    val candidates = json["candidates"] as? List<*>
                    val firstCandidate = candidates?.firstOrNull() as? Map<*, *>
                    val content = firstCandidate?.get("content") as? Map<*, *>
                    val parts = content?.get("parts") as? List<*>
                    val firstPart = parts?.firstOrNull() as? Map<*, *>
                    val text = firstPart?.get("text") as? String

                    if (text.isNullOrBlank()) {
                        callback("⚠️ Gemini returned an empty response.")
                    } else {
                        Log.d(TAG, "✅ Gemini 2.5 Flash response received successfully.")
                        callback(text.trim())
                    }

                } catch (e: Exception) {
                    Log.e(TAG, "⚠️ Failed to parse Gemini response: ${e.message}", e)
                    callback("⚠️ Failed to parse Gemini response: ${e.message}")
                }
            }
            //#endregion Response Handling
        })
        //#endregion API Call
    }
    //#endregion Send Prompt Function
}
//#endregion GeminiClient Object