package com.openminde.jarvis.assistant

import android.os.Bundle
import android.service.voice.VoiceInteractionService
import android.util.Log

/**
 * Android-managed entry point for the selected digital assistant.
 * The system owns this service lifecycle; no hidden microphone loop is started here.
 */
class JarvisVoiceInteractionService : VoiceInteractionService() {
    override fun onReady() {
        super.onReady()
        activeInstance = this
        Log.i(TAG, "JARVIS voice interaction service is ready")
    }

    override fun onShutdown() {
        if (activeInstance === this) activeInstance = null
        Log.i(TAG, "JARVIS voice interaction service shutting down")
        super.onShutdown()
    }

    companion object {
        @Volatile private var activeInstance: JarvisVoiceInteractionService? = null

        /** Opens the assistant session after an explicitly enabled clap monitor detects two claps. */
        fun showFromClap() {
            val args = Bundle().apply { putBoolean("start_listening", true) }
            activeInstance?.showSession(args, 0)
        }

        /** Opens the session and begins a foreground, user-visible speech turn. */
        fun showFromWakeWord() {
            val args = Bundle().apply { putBoolean("start_listening", true) }
            activeInstance?.showSession(args, 0)
        }

        private const val TAG = "JarvisVoice"
    }
}
