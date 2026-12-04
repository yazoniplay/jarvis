package com.openminde.jarvis.assistant

import android.service.voice.VoiceInteractionService
import android.util.Log

/**
 * Android-managed entry point for the selected digital assistant.
 *
 * The system owns this service lifecycle. Do not start a hidden microphone loop here.
 * Hotword enrollment/detection must be implemented with the supported Android hotword
 * APIs available to the device and must respect microphone indicators and permissions.
 */
class JarvisVoiceInteractionService : VoiceInteractionService() {
    override fun onReady() {
        super.onReady()
        Log.i(TAG, "JARVIS voice interaction service is ready")
    }

    override fun onShutdown() {
        Log.i(TAG, "JARVIS voice interaction service shutting down")
        super.onShutdown()
    }

    private companion object {
        const val TAG = "JarvisVoice"
    }
}
