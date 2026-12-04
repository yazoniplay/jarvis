package com.openminde.jarvis.ai

import android.content.Context
import android.media.MediaPlayer
import java.io.File

/** Plays Fish Audio MP3 bytes from a temporary app-cache file. */
class FishAudioPlayer(context: Context) {
    private val appContext = context.applicationContext
    private var player: MediaPlayer? = null
    private var audioFile: File? = null

    fun play(bytes: ByteArray, onFinished: (() -> Unit)? = null, onError: (() -> Unit)? = null) {
        stop()
        val file = File.createTempFile("jarvis-voice-", ".mp3", appContext.cacheDir)
        audioFile = file
        file.writeBytes(bytes)
        val mediaPlayer = MediaPlayer()
        player = mediaPlayer
        mediaPlayer.setOnCompletionListener {
            stop()
            onFinished?.invoke()
        }
        mediaPlayer.setOnErrorListener { _, _, _ ->
            stop()
            onError?.invoke()
            true
        }
        mediaPlayer.setDataSource(file.absolutePath)
        mediaPlayer.setOnPreparedListener { it.start() }
        mediaPlayer.prepareAsync()
    }

    fun stop() {
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        audioFile?.delete()
        audioFile = null
    }
}
