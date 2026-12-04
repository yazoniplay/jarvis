package com.openminde.jarvis.assistant

import android.os.Bundle
import android.os.Handler
import android.os.Looper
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
        private val mainHandler = Handler(Looper.getMainLooper())

        /** Opens the assistant session after an explicitly enabled clap monitor detects two claps. */
        fun showFromClap(): Boolean {
            val service = activeInstance ?: return false
            val args = Bundle().apply { putBoolean("start_listening", true) }
            mainHandler.post {
                if (activeInstance === service) service.showSession(args, 0)
            }
            return true
        }

        /** Opens the session and begins a foreground, user-visible speech turn. */
        fun showFromWakeWord(): Boolean {
            val service = activeInstance ?: return false
            val args = Bundle().apply { putBoolean("start_listening", true) }
            mainHandler.post {
                if (activeInstance === service) service.showSession(args, 0)
            }
            return true
        }

        private const val TAG = "JarvisVoice"
    }
}
