package com.openminde.jarvis.assistant

import android.graphics.Color
import android.service.voice.VoiceInteractionSession
import android.view.Gravity
import android.view.View
import android.widget.TextView

class JarvisVoiceInteractionSession(context: android.content.Context) :
    VoiceInteractionSession(context) {

    override fun onCreateContentView(): View {
        return TextView(context).apply {
            text = "J A R V I S\n\nI'm ready. Voice conversation is the next module."
            setTextColor(Color.WHITE)
            textSize = 20f
            gravity = Gravity.CENTER
            setPadding(36, 36, 36, 36)
            setBackgroundColor(Color.rgb(5, 18, 32))
        }
    }
}
