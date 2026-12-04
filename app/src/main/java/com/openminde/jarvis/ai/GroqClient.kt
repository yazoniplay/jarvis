package com.openminde.jarvis.ai

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Groq's OpenAI-compatible chat-completions client. */
object GroqClient {
    const val DEFAULT_MODEL = "openai/gpt-oss-20b"

    fun generate(apiKey: String, turns: List<ChatTurn>, model: String = DEFAULT_MODEL): String {
        require(apiKey.isNotBlank()) { "Add your Groq API key in JARVIS settings first." }
        require(turns.isNotEmpty()) { "There is no message to send." }

        val messages = JSONArray().put(JSONObject().put("role", "system").put(
            "content",
            "You are JARVIS, a capable, concise, helpful personal AI assistant. Be transparent about uncertainty. Never claim to have performed a phone action unless the app confirms it. Ask for confirmation before consequential actions."
        ))
        turns.takeLast(24).forEach { turn ->
            messages.put(JSONObject()
                .put("role", if (turn.role == "assistant") "assistant" else "user")
                .put("content", turn.text))
        }

        val body = JSONObject()
            .put("model", model)
            .put("messages", messages)
            .put("temperature", 0.7)
            .put("max_tokens", 1200)

        val connection = (URL("https://api.groq.com/openai/v1/chat/completions")
            .openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 45_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Authorization", "Bearer $apiKey")
        }

        try {
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val response = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val json = JSONObject(response)
            if (status !in 200..299) {
                val detail = json.optJSONObject("error")?.optString("message")
                    ?.takeIf { it.isNotBlank() } ?: "Groq request failed (HTTP $status)."
                throw IllegalStateException(detail)
            }
            val answer = json.optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content")
                ?.trim()
                .orEmpty()
            if (answer.isBlank()) throw IllegalStateException("Groq returned an empty response.")
            return answer
        } finally {
            connection.disconnect()
        }
    }
}
