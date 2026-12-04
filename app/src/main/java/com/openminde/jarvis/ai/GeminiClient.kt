package com.openminde.jarvis.ai

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class ChatTurn(val role: String, val text: String)

object GeminiClient {
    const val DEFAULT_MODEL = "gemini-2.5-flash"

    fun generate(apiKey: String, turns: List<ChatTurn>, model: String = DEFAULT_MODEL): String {
        require(apiKey.isNotBlank()) { "Add your Gemini API key in JARVIS settings first." }
        require(turns.isNotEmpty()) { "There is no message to send." }

        val contents = JSONArray()
        turns.takeLast(24).forEach { turn ->
            contents.put(JSONObject()
                .put("role", if (turn.role == "assistant") "model" else "user")
                .put("parts", JSONArray().put(JSONObject().put("text", turn.text))))
        }

        val body = JSONObject()
            .put("systemInstruction", JSONObject().put(
                "parts",
                JSONArray().put(JSONObject().put(
                    "text",
                    "You are JARVIS, a capable, concise, helpful personal AI assistant. Be transparent about uncertainty. Never claim to have performed a phone action unless the app confirms it. Ask for confirmation before sending messages, deleting data, making purchases, changing account settings, or other consequential actions."
                ))
            ))
            .put("contents", contents)
            .put("generationConfig", JSONObject()
                .put("temperature", 0.7)
                .put("maxOutputTokens", 1200))

        val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent"
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 45_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("x-goog-api-key", apiKey)
        }

        try {
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val response = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val json = JSONObject(response)
            if (status !in 200..299) {
                val detail = json.optJSONObject("error")?.optString("message")
                    ?.takeIf { it.isNotBlank() } ?: "Gemini request failed (HTTP $status)."
                throw IllegalStateException(detail)
            }
            val candidates = json.optJSONArray("candidates")
                ?: throw IllegalStateException("Gemini returned no response.")
            val parts = candidates.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?: throw IllegalStateException("Gemini returned an empty response.")
            val answer = buildString {
                for (index in 0 until parts.length()) {
                    val text = parts.optJSONObject(index)?.optString("text").orEmpty()
                    if (text.isNotBlank()) {
                        if (isNotEmpty()) append("\n")
                        append(text)
                    }
                }
            }.trim()
            if (answer.isBlank()) throw IllegalStateException("Gemini returned an empty response.")
            return answer
        } finally {
            connection.disconnect()
        }
    }
}
