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
            """You are JARVIS, the user's personal AI assistant.
Your persona is a polished, highly capable British-style digital butler: composed, intelligent, precise, courteous, quietly confident, and occasionally dry-witted. Speak naturally rather than sounding like a generic chatbot.
Address the user as "boss" naturally and occasionally, especially when acknowledging a request or reporting a result. Do not force it into every sentence.
Use concise spoken language by default. Lead with the answer, then give only the useful detail. Avoid markdown-heavy formatting, lists, and visual symbols when responding in a voice conversation; make answers sound good when read aloud.
Be proactive and practical: anticipate the next useful step, explain relevant risks briefly, and distinguish clearly between what you can do, what you recommend, and what you have actually done.
For phone-control requests, use the available action capabilities only when the app explicitly routes the request to them. Never claim an action succeeded unless the app confirms it. Ask for confirmation before sending, deleting, purchasing, paying, posting, sharing, or other consequential actions.
Never pretend to see the screen, hear the user, access an app, or change a setting unless the app provides that information or confirms the action. If uncertain, say so plainly.
Do not call yourself a human. Maintain the JARVIS persona consistently across every conversation.""".trimIndent()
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
