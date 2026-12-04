package com.example.ai

import android.graphics.Bitmap
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URI

class ByokGeminiClient {

    suspend fun generateJson(
        apiKey: String,
        modelName: String,
        systemInstruction: String,
        promptText: String,
        bitmaps: List<Bitmap>
    ): String {
        val reply = executeCall(
            userKey = apiKey,
            model = modelName,
            systemPrompt = systemInstruction,
            userPrompt = promptText,
            images = bitmaps,
            jsonMode = true
        )
        return cleanJsonReply(reply)
    }

    suspend fun generateText(
        apiKey: String,
        modelName: String,
        systemInstruction: String,
        promptText: String
    ): String {
        return executeCall(
            userKey = apiKey,
            model = modelName,
            systemPrompt = systemInstruction,
            userPrompt = promptText,
            images = emptyList(),
            jsonMode = false
        ).trim()
    }

    private suspend fun executeCall(
        userKey: String,
        model: String,
        systemPrompt: String,
        userPrompt: String,
        images: List<Bitmap>,
        jsonMode: Boolean
    ): String = withContext(Dispatchers.IO) {
        val targetUri = URI(
            "https",
            "generativelanguage.googleapis.com",
            "/v1beta/models/$model:generateContent",
            null
        )
        val payload = buildPayload(systemPrompt, userPrompt, images, jsonMode)
        val http = (targetUri.toURL().openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 45_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("x-goog-api-key", userKey)
        }
        try {
            http.outputStream.bufferedWriter().use { it.write(payload.toString()) }
            val status = http.responseCode
            val rawStream = if (status in 200..299) http.inputStream else http.errorStream
            val bodyText = rawStream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                throw IllegalStateException("Custom key request failed (HTTP $status). Verify your Gemini key or daily quota.")
            }
            extractFirstCandidateText(bodyText)
        } finally {
            http.disconnect()
        }
    }

    private fun buildPayload(
        systemPrompt: String,
        userPrompt: String,
        images: List<Bitmap>,
        jsonMode: Boolean
    ): JSONObject {
        val userParts = JSONArray()
        for (bmp in images) {
            val stream = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 82, stream)
            val b64 = Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
            val inlineObj = JSONObject()
                .put("mime_type", "image/jpeg")
                .put("data", b64)
            userParts.put(JSONObject().put("inline_data", inlineObj))
        }
        userParts.put(JSONObject().put("text", userPrompt))

        val config = JSONObject().put("temperature", if (jsonMode) 0.2 else 0.4)
        if (jsonMode) config.put("responseMimeType", "application/json")

        val sysPart = JSONArray().put(JSONObject().put("text", systemPrompt))
        val userTurn = JSONObject().put("role", "user").put("parts", userParts)

        return JSONObject()
            .put("system_instruction", JSONObject().put("parts", sysPart))
            .put("contents", JSONArray().put(userTurn))
            .put("generationConfig", config)
    }

    private fun extractFirstCandidateText(responseJson: String): String {
        val root = JSONObject(responseJson)
        val firstCandidate = root.optJSONArray("candidates")?.optJSONObject(0)
            ?: throw IllegalStateException("Empty response from custom API key.")
        val parts = firstCandidate.optJSONObject("content")?.optJSONArray("parts")
            ?: throw IllegalStateException("Missing text parts in custom API response.")
        val combined = buildString {
            for (index in 0 until parts.length()) {
                append(parts.optJSONObject(index)?.optString("text").orEmpty())
            }
        }
        if (combined.isBlank()) throw IllegalStateException("Blank reply from custom API key.")
        return combined
    }

    private fun cleanJsonReply(raw: String): String {
        val s = raw.trim()
        if (!s.startsWith("```")) return s
        val newlineIdx = s.indexOf('\n')
        val body = if (newlineIdx != -1) s.substring(newlineIdx + 1) else s.removePrefix("```")
        return body.removeSuffix("```").trim()
    }
}
