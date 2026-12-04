package com.openminde.jarvis.ai

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Fish Audio TTS client. Successful responses are raw MP3 audio bytes. */
object FishAudioClient {
    const val DEFAULT_MODEL = "s2.1-pro-free"

    fun synthesize(
        apiKey: String,
        text: String,
        referenceId: String? = null,
        model: String = DEFAULT_MODEL
    ): ByteArray {
        require(apiKey.isNotBlank()) { "Add your Fish Audio API key in JARVIS settings first." }
        require(text.isNotBlank()) { "There is no text to speak." }

        val payload = JSONObject().put("text", text.take(2500)).put("format", "mp3")
        if (!referenceId.isNullOrBlank()) payload.put("reference_id", referenceId.trim())

        val connection = (URL("https://api.fish.audio/v1/tts")
            .openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 60_000
            doOutput = true
            setRequestProperty("Authorization", "Bearer $apiKey")
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("model", model)
            setRequestProperty("Accept", "audio/mpeg")
        }

        try {
            connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            if (status !in 200..299) {
                val detail = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                val message = runCatching { JSONObject(detail).optString("message") }.getOrNull()
                throw IllegalStateException(
                    message?.takeIf { it.isNotBlank() } ?: "Fish Audio request failed (HTTP $status)."
                )
            }
            return connection.inputStream.use { it.readBytes() }.also {
                if (it.isEmpty()) throw IllegalStateException("Fish Audio returned an empty audio file.")
            }
        } finally {
            connection.disconnect()
        }
    }
}
