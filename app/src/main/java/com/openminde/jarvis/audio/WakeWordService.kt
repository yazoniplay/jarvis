package com.openminde.jarvis.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.app.NotificationCompat
import com.openminde.jarvis.MainActivity
import com.openminde.jarvis.assistant.JarvisVoiceInteractionService
import java.util.Locale

/**
 * Explicitly user-started, visible wake phrase listener.
 *
 * Uses the device's configured Android speech recognition service, not a hidden
 * microphone or private Google hotword API. Recognition may use network services.
 * The persistent notification and Android microphone indicator remain visible.
 */
class WakeWordService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    @Volatile private var running = false
    private var restartQueued = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (running) return START_NOT_STICKY

        createNotificationChannel()
        startForeground(NOTIFICATION_ID, notification("Listening for “Hey JARVIS”"))
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            updateNotification("Android speech recognition is unavailable")
            stopSelf()
            return START_NOT_STICKY
        }

        running = true
        recognizer = SpeechRecognizer.createSpeechRecognizer(applicationContext).also { service ->
            service.setRecognitionListener(listener)
        }
        startRecognition()
        return START_NOT_STICKY
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: android.os.Bundle?) {
            updateNotification("Listening for “Hey JARVIS” · microphone active")
        }
        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit

        override fun onPartialResults(partialResults: android.os.Bundle?) {
            inspect(partialResults)
        }

        override fun onResults(results: android.os.Bundle?) {
            if (!inspect(results)) scheduleRestart(250L)
        }

        override fun onError(error: Int) {
            if (running) scheduleRestart(if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 900L else 400L)
        }

        override fun onEvent(eventType: Int, params: android.os.Bundle?) = Unit
    }

    private fun inspect(bundle: android.os.Bundle?): Boolean {
        if (!running) return false
        val phrases = bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) ?: return false
        val matched = phrases.any { phrase ->
            val normalized = phrase.lowercase(Locale.ROOT)
                .replace(Regex("[^a-z ]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            normalized.contains("hey jarvis") || normalized.contains("hey j a r v i s")
        }
        if (matched) {
            running = false
            handler.removeCallbacksAndMessages(null)
            try { recognizer?.cancel() } catch (_: Exception) { }
            recognizer?.destroy()
            recognizer = null
            updateNotification("Wake phrase detected — opening JARVIS")
            JarvisVoiceInteractionService.showFromWakeWord()
            stopSelf()
        }
        return matched
    }

    private fun startRecognition() {
        if (!running) return
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Listening for Hey JARVIS")
        }
        try {
            recognizer?.startListening(intent)
        } catch (error: Exception) {
            Log.w(TAG, "Could not restart wake phrase recognition", error)
            scheduleRestart(1_000L)
        }
    }

    private fun scheduleRestart(delay: Long) {
        if (!running || restartQueued) return
        restartQueued = true
        handler.postDelayed({
            restartQueued = false
            startRecognition()
        }, delay)
    }

    private fun notification(message: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java)
        val openPending = PendingIntent.getActivity(
            this, 20, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = Intent(this, WakeWordService::class.java).setAction(ACTION_STOP)
        val stopPending = PendingIntent.getService(
            this, 21, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("JARVIS wake phrase active")
            .setContentText(message)
            .setContentIntent(openPending)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(0, "Stop listening", stopPending)
            .build()
    }

    private fun updateNotification(message: String) {
        getSystemService(NotificationManager::class.java)
            .notify(NOTIFICATION_ID, notification(message))
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "JARVIS wake phrase", NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Visible microphone status while JARVIS listens for its wake phrase."
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        running = false
        handler.removeCallbacksAndMessages(null)
        try { recognizer?.cancel() } catch (_: Exception) { }
        recognizer?.destroy()
        recognizer = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.openminde.jarvis.action.STOP_WAKE_WORD"
        private const val TAG = "JarvisWakeWord"
        private const val CHANNEL_ID = "jarvis_wake_phrase"
        private const val NOTIFICATION_ID = 42
    }
}
