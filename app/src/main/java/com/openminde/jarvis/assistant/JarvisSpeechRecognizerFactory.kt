package com.openminde.jarvis.assistant

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.speech.RecognitionService
import android.speech.SpeechRecognizer

/**
 * Selects a real system recognizer without resolving back to JARVIS.
 *
 * Once JARVIS is selected as the assistant, Android may also select its
 * RecognitionService as the default recognizer. Calling createSpeechRecognizer()
 * without an explicit provider from inside JARVIS would therefore recurse.
 */
object JarvisSpeechRecognizerFactory {
    fun create(context: Context): SpeechRecognizer? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        ) {
            return SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        }

        val services = context.packageManager.queryIntentServices(
            Intent(RecognitionService.SERVICE_INTERFACE),
            PackageManager.MATCH_ALL
        )
        val externalProvider = services
            .mapNotNull { it.serviceInfo }
            .firstOrNull { info ->
                info.packageName != context.packageName &&
                    info.enabled &&
                    info.applicationInfo.enabled &&
                    info.permission == "android.permission.BIND_SPEECH_RECOGNITION"
            } ?: return null

        return SpeechRecognizer.createSpeechRecognizer(
            context,
            ComponentName(externalProvider.packageName, externalProvider.name)
        )
    }
}
