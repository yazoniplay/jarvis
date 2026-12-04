package com.openminde.jarvis.assistant

import android.service.voice.VoiceInteractionSession

/**
 * Minimal session implementation. The conversational UI and speech pipeline will be
 * attached here in the next milestone; this class deliberately does not claim to
 * provide always-on custom hotword detection yet.
 */
class JarvisVoiceInteractionSession(context: android.content.Context) :
    VoiceInteractionSession(context)
