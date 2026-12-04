package com.openminde.jarvis.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import com.openminde.jarvis.MainActivity
import com.openminde.jarvis.R
import com.openminde.jarvis.assistant.JarvisVoiceInteractionService
import kotlin.concurrent.thread
import kotlin.math.abs

/**
 * User-started, visible microphone session for double-clap activation.
 *
 * Android requires microphone access to be granted and this service to be started
 * while the app is visible. The persistent notification is intentional. This is
 * not a hidden/background microphone workaround.
 */
class ClapMonitorService : Service() {
    @Volatile private var running = false
    private var recorder: AudioRecord? = null
    private var worker: Thread? = null
    private var lastClapAt = 0L
    private var armed = true
    @Volatile private var pausedForAssistant = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopMonitoring()
            stopSelf()
            return START_NOT_STICKY
        }
        activeInstance = this
        if (running) return START_STICKY

        createNotificationChannel()
        startForeground(NOTIFICATION_ID, notification("Listening for two claps"))
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            stopMonitoring()
            stopSelf()
            return START_NOT_STICKY
        }
        startMonitoring()
        return START_STICKY
    }

    private fun startMonitoring() {
        val sampleRate = 16_000
        val minBytes = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBytes <= 0) {
            updateNotification("Microphone unavailable")
            stopSelf()
            return
        }

        try {
            recorder = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minBytes, 4096)
            )
            if (recorder?.state != AudioRecord.STATE_INITIALIZED) {
                updateNotification("Could not initialize microphone")
                stopSelf()
                return
            }
            recorder?.startRecording()
            running = true
            worker = thread(name = "JarvisClapDetector", isDaemon = true) {
                val samples = ShortArray(1024)
                while (running) {
                    val count = recorder?.read(samples, 0, samples.size) ?: break
                    if (count <= 0) continue
                    var peak = 0
                    for (i in 0 until count) peak = maxOf(peak, abs(samples[i].toInt()))
                    processPeak(peak)
                }
            }
        } catch (error: SecurityException) {
            Log.e(TAG, "Microphone permission was revoked", error)
            updateNotification("Microphone permission unavailable")
            stopSelf()
        } catch (error: Exception) {
            Log.e(TAG, "Unable to start clap monitoring", error)
            updateNotification("Clap monitoring unavailable")
            stopSelf()
        }
    }

    @Synchronized
    private fun processPeak(peak: Int) {
        val now = SystemClock.elapsedRealtime()
        val threshold = 13_500
        if (peak < threshold * 0.55) {
            armed = true
            return
        }
        if (!armed || peak < threshold) return
        armed = false

        if (lastClapAt != 0L) {
            val delta = now - lastClapAt
            if (delta in 250L..1_200L) {
                lastClapAt = 0L
                updateNotification("Double clap detected — opening JARVIS")
                pauseForAssistant()
                val opened = JarvisVoiceInteractionService.showFromClap()
                if (!opened) {
                    resumeAfterAssistant()
                    updateNotification("Select JARVIS as your default assistant to use double-clap")
                }
                return
            }
        }
        lastClapAt = now
    }

    /** Release the microphone before the voice session starts recording speech. */
    private fun pauseForAssistant() {
        if (!running) return
        pausedForAssistant = true
        running = false
        try { recorder?.stop() } catch (_: Exception) { }
        recorder?.release()
        recorder = null
        worker?.interrupt()
        worker = null
        updateNotification("Paused while JARVIS is talking with you")
    }

    private fun resumeAfterAssistant() {
        if (!pausedForAssistant) return
        pausedForAssistant = false
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            startMonitoring()
            updateNotification("Listening for two claps")
        } else {
            updateNotification("Microphone permission needed")
        }
    }

    private fun stopMonitoring() {
        pausedForAssistant = false
        running = false
        try { recorder?.stop() } catch (_: Exception) { }
        recorder?.release()
        recorder = null
        worker?.interrupt()
        worker = null
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    private fun notification(message: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java)
        val openPending = PendingIntent.getActivity(
            this, 0, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = Intent(this, ClapMonitorService::class.java).setAction(ACTION_STOP)
        val stopPending = PendingIntent.getService(
            this, 1, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("JARVIS microphone active")
            .setContentText(message)
            .setContentIntent(openPending)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(0, "Stop listening", stopPending)
            .build()
    }

    private fun updateNotification(message: String) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, notification(message))
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "JARVIS voice activation", NotificationManager.IMPORTANCE_LOW
            ).apply { description = "Visible status while JARVIS listens for the double-clap trigger." }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        stopMonitoring()
        if (activeInstance === this) activeInstance = null
        super.onDestroy()
    }

    companion object {
        @Volatile private var activeInstance: ClapMonitorService? = null

        fun resumeAfterAssistant() {
            activeInstance?.resumeAfterAssistant()
        }

        const val ACTION_STOP = "com.openminde.jarvis.action.STOP_CLAP_MONITOR"
        private const val TAG = "JarvisClap"
        private const val CHANNEL_ID = "jarvis_voice_activation"
        private const val NOTIFICATION_ID = 41
    }
}
