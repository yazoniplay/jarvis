package com.openminde.jarvis.assistant

import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognitionService
import android.speech.SpeechRecognizer

/**
 * RecognitionService bridge required by Android's VoiceInteractionService contract.
 * It delegates speech recognition to the device's configured recognition provider;
 * it does not record audio independently or keep a background microphone open.
 */
class JarvisRecognitionService : RecognitionService() {
    private var recognizer: SpeechRecognizer? = null
    private var activeCallback: Callback? = null

    override fun onStartListening(intent: Intent, callback: Callback) {
        releaseRecognizer()
        activeCallback = callback
        val systemRecognizer = runCatching {
            JarvisSpeechRecognizerFactory.create(this)
        }.getOrNull()
        if (systemRecognizer == null) {
            callback.error(SpeechRecognizer.ERROR_CLIENT)
            return
        }

        recognizer = systemRecognizer.also { speech ->
            speech.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    activeCallback?.readyForSpeech(params ?: Bundle())
                }
                override fun onBeginningOfSpeech() {
                    activeCallback?.beginningOfSpeech()
                }
                override fun onRmsChanged(rmsdB: Float) {
                    activeCallback?.rmsChanged(rmsdB)
                }
                override fun onBufferReceived(buffer: ByteArray?) {
                    if (buffer != null) activeCallback?.bufferReceived(buffer)
                }
                override fun onEndOfSpeech() {
                    activeCallback?.endOfSpeech()
                }
                override fun onError(error: Int) {
                    activeCallback?.error(error)
                    releaseRecognizer()
                }
                override fun onResults(results: Bundle?) {
                    activeCallback?.results(results ?: Bundle())
                    releaseRecognizer()
                }
                override fun onPartialResults(partialResults: Bundle?) {
                    activeCallback?.partialResults(partialResults ?: Bundle())
                }
                override fun onEvent(eventType: Int, params: Bundle?) {
                    // RecognitionService.Callback has no event forwarding method.
                }
            })
            speech.startListening(intent)
        }
    }

    override fun onStopListening(callback: Callback) {
        recognizer?.stopListening()
    }

    override fun onCancel(callback: Callback) {
        releaseRecognizer()
    }

    override fun onDestroy() {
        releaseRecognizer()
        super.onDestroy()
    }

    private fun releaseRecognizer() {
        recognizer?.let { speech ->
            runCatching { speech.cancel() }
            speech.destroy()
        }
        recognizer = null
        activeCallback = null
    }
}
