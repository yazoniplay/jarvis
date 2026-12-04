package com.openminde.jarvis.assistant

import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.Gravity
import com.openminde.jarvis.accessibility.JarvisAccessibilityService
import com.openminde.jarvis.audio.ClapMonitorService
import com.openminde.jarvis.ai.ChatTurn
import com.openminde.jarvis.ai.GeminiClient
import com.openminde.jarvis.ai.GroqClient
import com.openminde.jarvis.ai.FishAudioClient
import com.openminde.jarvis.ai.FishAudioPlayer
import com.openminde.jarvis.ai.SecureApiKeyStore
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.service.voice.VoiceInteractionSession
import java.util.Locale

/**
 * Small, permission-respecting voice surface.
 *
 * The first command router intentionally supports only launching common apps/settings.
 * General questions are surfaced honestly until an AI provider is configured.
 */
class JarvisVoiceInteractionSession(context: android.content.Context) :
    VoiceInteractionSession(context) {

    private var speechRecognizer: SpeechRecognizer? = null
    private var textToSpeech: TextToSpeech? = null
    @Volatile private var textToSpeechReady = false
    @Volatile private var pendingAndroidSpeech: Pair<String, String>? = null
    private val fishAudioPlayer = FishAudioPlayer(context)
    private var statusView: TextView? = null
    private var transcriptView: TextView? = null
    private var listenButton: Button? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val conversationHistory = mutableListOf<ChatTurn>()
    private var pendingTapLabel: String? = null
    @Volatile private var voiceLoopEnabled = false
    @Volatile private var shouldAutoListen = false

    override fun onCreateContentView(): View {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(32, 48, 32, 48)
            setBackgroundColor(0xFF061321.toInt())
        }

        val title = TextView(context).apply {
            text = "J A R V I S"
            textSize = 13f
            letterSpacing = 0.28f
            gravity = Gravity.CENTER
            setTextColor(0xFF9DEEFF.toInt())
        }
        statusView = TextView(context).apply {
            text = "Ready when you are"
            textSize = 23f
            gravity = Gravity.CENTER
            setTextColor(0xFFF2FAFF.toInt())
            setPadding(0, 28, 0, 18)
        }
        transcriptView = TextView(context).apply {
            text = "Tap the microphone and speak a command."
            textSize = 15f
            gravity = Gravity.CENTER
            setTextColor(0xFF9CB5C9.toInt())
            setPadding(0, 0, 0, 28)
        }
        listenButton = Button(context).apply {
            text = "Start voice input"
            setOnClickListener { startListening() }
        }

        root.addView(title)
        root.addView(statusView)
        root.addView(transcriptView)
        root.addView(listenButton)
        initializeSpeech()
        return root
    }

    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        shouldAutoListen = args?.getBoolean("start_listening") == true
        // VoiceInteractionSession does not guarantee a visible window merely because
        // the service requested a session. Explicitly enable and show our content view.
        setUiEnabled(true)
        showWindow()
        if (shouldAutoListen) {
            voiceLoopEnabled = true
            // Allow the framework to create/attach the content view and initialize the
            // recognizer before starting the first hands-free turn.
            mainHandler.postDelayed({
                if (voiceLoopEnabled) startListening()
            }, 550L)
        }
    }

    private fun initializeSpeech() {
        val systemRecognizer = runCatching {
            JarvisSpeechRecognizerFactory.create(context)
        }.getOrNull()
        if (systemRecognizer == null) {
            updateStatus("Speech recognition unavailable", "Enable an Android speech provider or on-device speech recognition.")
            return
        }

        speechRecognizer = systemRecognizer.also { recognizer ->
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    updateStatus("Listening…", "I'm listening, boss.")
                }

                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() {
                    updateStatus("Processing…", "One moment, boss.")
                }

                override fun onError(error: Int) {
                    listenButton?.isEnabled = true
                    val retryable = error == SpeechRecognizer.ERROR_NO_MATCH ||
                        error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                        error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT ||
                        error == SpeechRecognizer.ERROR_NETWORK ||
                        error == SpeechRecognizer.ERROR_SERVER ||
                        error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY
                    updateStatus(
                        if (retryable && voiceLoopEnabled) "Still listening…" else "Voice input interrupted",
                        if (retryable && voiceLoopEnabled) "I didn't catch that. Speak when ready." else "Tap the microphone to resume."
                    )
                    if (retryable && voiceLoopEnabled) {
                        mainHandler.postDelayed({
                            if (voiceLoopEnabled) startListening()
                        }, 650L)
                    }
                }

                override fun onResults(results: Bundle?) {
                    val spoken = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        .orEmpty()
                    listenButton?.isEnabled = true
                    if (spoken.isBlank()) {
                        updateStatus("No speech detected", "Tap Start voice input to try again.")
                    } else {
                        transcriptView?.text = "“$spoken”"
                        handleCommand(spoken)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
        }

        if (textToSpeech == null) textToSpeech = TextToSpeech(context) { result ->
            mainHandler.post {
                if (result == TextToSpeech.SUCCESS) {
                    textToSpeech?.language = Locale.getDefault()
                    textToSpeechReady = true
                    val pending = pendingAndroidSpeech
                    pendingAndroidSpeech = null
                    if (pending != null) speakWithAndroid(pending.first, pending.second)
                    textToSpeech?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) = Unit
                    override fun onDone(utteranceId: String?) {
                        if (voiceLoopEnabled) {
                            mainHandler.postDelayed({
                                if (voiceLoopEnabled) startListening()
                            }, 320L)
                        }
                    }
                        override fun onError(utteranceId: String?) {
                            if (voiceLoopEnabled) {
                                mainHandler.postDelayed({
                                    if (voiceLoopEnabled) startListening()
                                }, 650L)
                            }
                        }
                    })
                } else {
                    textToSpeechReady = false
                    updateStatus("Speech output unavailable", "Android text-to-speech could not initialize on this device.")
                }
            }
        }
    }

    private fun startListening() {
        voiceLoopEnabled = true
        val recognizer = speechRecognizer ?: run {
            updateStatus("Voice input unavailable", "Check that Android speech services are installed.")
            return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to JARVIS")
        }
        listenButton?.isEnabled = false
        updateStatus("Listening…", "Go ahead, boss. I'm listening.")
        try {
            recognizer.startListening(intent)
        } catch (_: SecurityException) {
            listenButton?.isEnabled = true
            updateStatus("Microphone permission needed", "Grant microphone access in Android Settings.")
        } catch (_: IllegalStateException) {
            listenButton?.isEnabled = true
            updateStatus("Voice input busy", "Wait a moment and try again.")
        }
    }

    private fun handleCommand(spoken: String) {
        val normalized = spoken.trim().lowercase(Locale.ROOT)
        val accessibility = JarvisAccessibilityService.instance

        if (normalized == "cancel action" || normalized == "cancel") {
            pendingTapLabel = null
            respond("Action cancelled.")
            return
        }

        if (normalized == "confirm action" || normalized == "confirm") {
            val label = pendingTapLabel
            pendingTapLabel = null
            if (label == null) {
                respond("There is no pending action to confirm.")
            } else {
                val clicked = accessibility?.clickByLabel(label) == true
                respond(if (clicked) "Confirmed. Tapped $label." else "I couldn't find that control anymore.")
            }
            return
        }

        val globalAction = when (normalized) {
            "back", "go back" -> "back"
            "home", "go home", "home screen" -> "home"
            "recent apps", "show recent apps", "open recent apps" -> "recents"
            "show notifications", "open notifications" -> "notifications"
            "quick settings", "open quick settings" -> "quick settings"
            "lock phone", "lock screen" -> "lock screen"
            else -> null
        }
        if (globalAction != null) {
            val done = accessibility?.globalAction(globalAction) == true
            respond(if (done) "Done." else "That system action isn't available on this device.")
            return
        }

        if (normalized == "read screen" || normalized == "read this screen" || normalized == "what is on my screen") {
            val visibleText = accessibility?.readVisibleText().orEmpty()
            respond(if (visibleText.isBlank()) "I can't read visible text in this window." else visibleText)
            return
        }

        if (normalized == "open wifi settings" || normalized == "open wi fi settings") {
            context.startActivity(Intent(android.provider.Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            respond("Opening Wi-Fi settings.")
            return
        }
        if (normalized == "open bluetooth settings") {
            context.startActivity(Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            respond("Opening Bluetooth settings.")
            return
        }

        if (normalized == "scroll down" || normalized == "scroll up") {
            val moved = accessibility?.scroll(forward = normalized == "scroll down") == true
            respond(if (moved) "Scrolling." else "I can't access a scrollable control. Enable JARVIS phone controls in Settings.")
            return
        }

        if (normalized == "swipe up" || normalized == "swipe down" ||
            normalized == "swipe left" || normalized == "swipe right"
        ) {
            val metrics = context.resources.displayMetrics
            val centerX = metrics.widthPixels / 2f
            val centerY = metrics.heightPixels / 2f
            val distanceX = metrics.widthPixels * 0.32f
            val distanceY = metrics.heightPixels * 0.32f
            val (startX, startY, endX, endY) = when (normalized) {
                "swipe up" -> listOf(centerX, centerY + distanceY, centerX, centerY - distanceY)
                "swipe down" -> listOf(centerX, centerY - distanceY, centerX, centerY + distanceY)
                "swipe left" -> listOf(centerX + distanceX, centerY, centerX - distanceX, centerY)
                else -> listOf(centerX - distanceX, centerY, centerX + distanceX, centerY)
            }
            val moved = accessibility?.swipe(startX, startY, endX, endY) == true
            respond(if (moved) "Done." else "Phone controls are unavailable. Enable the JARVIS accessibility service first.")
            return
        }

        if (normalized.startsWith("tap ")) {
            val label = spoken.trim().substringAfter(' ', "").trim()
            if (label.matches(Regex("(?i).*(send|delete|remove|buy|purchase|pay|transfer|submit|post|publish|share|block|confirm|place order|unsubscribe).*"))) {
                pendingTapLabel = label
                respond("That control may cause an external or irreversible action. Say confirm action to proceed, or cancel action.")
                return
            }
            val clicked = accessibility?.clickByLabel(label) == true
            respond(if (clicked) "Tapped $label." else "I couldn't find a visible control named $label.")
            return
        }

        val typeMatch = Regex("^type (.+) into (.+)$", RegexOption.IGNORE_CASE).matchEntire(spoken.trim())
        if (typeMatch != null) {
            val value = typeMatch.groupValues[1].trim()
            val label = typeMatch.groupValues[2].trim()
            val entered = accessibility?.setTextByLabel(label, value) == true
            respond(if (entered) "Entered the text in $label." else "I couldn't find an editable field named $label.")
            return
        }

        if (!normalized.startsWith("open ")) {
            askAi(spoken)
            return
        }

        val requestedApp = normalized.removePrefix("open ").trim()
        val appPackages = mapOf(
            "youtube" to "com.google.android.youtube",
            "gmail" to "com.google.android.gm",
            "chrome" to "com.android.chrome",
            "google chrome" to "com.android.chrome",
            "maps" to "com.google.android.apps.maps",
            "google maps" to "com.google.android.apps.maps",
            "camera" to "com.google.android.GoogleCamera",
            "messages" to "com.google.android.apps.messaging",
            "google messages" to "com.google.android.apps.messaging",
            "calendar" to "com.google.android.calendar",
            "spotify" to "com.spotify.music"
        )

        if (requestedApp == "settings") {
            try {
                context.startActivity(Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                respond("Opening Settings.")
            } catch (_: Exception) {
                respond("I couldn't open Settings.")
            }
            return
        }

        val packageManager = context.packageManager
        val launchIntent = appPackages[requestedApp]?.let(packageManager::getLaunchIntentForPackage)
            ?: packageManager.queryIntentActivities(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0
            ).firstOrNull { info ->
                info.loadLabel(packageManager).toString().trim().equals(requestedApp, ignoreCase = true)
            }?.let { info ->
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    .setClassName(info.activityInfo.packageName, info.activityInfo.name)
            }

        if (launchIntent == null) {
            respond("$requestedApp doesn't appear to be installed, or Android doesn't expose it as a launchable app.")
            return
        }
        try {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
            respond("Opening $requestedApp.")
        } catch (_: Exception) {
            respond("I couldn't open $requestedApp.")
        }
    }


    private fun askAi(prompt: String) {
        val keyStore = SecureApiKeyStore(context)
        val groqKey = runCatching { keyStore.read("groq") }.getOrNull()
        val geminiKey = runCatching { keyStore.read() }.getOrNull()
        if (groqKey.isNullOrBlank() && geminiKey.isNullOrBlank()) {
            respond("Connect your Groq API key in JARVIS settings before asking general questions.")
            return
        }

        conversationHistory.add(ChatTurn("user", prompt))
        updateStatus("Thinking…", "Sending your question to Groq.")
        listenButton?.isEnabled = false

        Thread({
            val result = runCatching {
                if (!groqKey.isNullOrBlank()) GroqClient.generate(groqKey, conversationHistory.toList())
                else GeminiClient.generate(geminiKey!!, conversationHistory.toList())
            }
            mainHandler.post {
                listenButton?.isEnabled = true
                result.onSuccess { answer ->
                    conversationHistory.add(ChatTurn("assistant", answer))
                    updateStatus(answer, "You: " + prompt)
                    speak(answer, "jarvis-ai-response")
                }.onFailure { error ->
                    if (conversationHistory.lastOrNull()?.role == "user") conversationHistory.removeAt(conversationHistory.lastIndex)
                    respond("I couldn't reach the AI provider: " + (error.message ?: "unknown error"))
                }
            }
        }, "JarvisAiRequest").start()
    }

    private fun speak(message: String, utteranceId: String) {
        val keyStore = SecureApiKeyStore(context)
        val fishKey = runCatching { keyStore.read("fish") }.getOrNull()
        if (fishKey.isNullOrBlank()) {
            speakWithAndroid(message, utteranceId)
            return
        }
        val voiceId = runCatching { keyStore.readFishVoiceId() }.getOrNull()
        Thread({
            val audio = runCatching { FishAudioClient.synthesize(fishKey, message, voiceId) }
            mainHandler.post {
                audio.onSuccess { bytes ->
                    runCatching {
                        fishAudioPlayer.play(
                            bytes,
                            onFinished = { if (voiceLoopEnabled) startListening() },
                            onError = { speakWithAndroid(message, utteranceId) }
                        )
                    }.onFailure { speakWithAndroid(message, utteranceId) }
                }.onFailure {
                    updateStatus("Fish Audio unavailable", "Using Android speech for this response.")
                    speakWithAndroid(message, utteranceId)
                }
            }
        }, "JarvisFishAudio").start()
    }

    private fun speakWithAndroid(message: String, utteranceId: String) {
        val engine = textToSpeech
        if (engine == null || !textToSpeechReady) {
            // TTS initialization is asynchronous. Keep the latest response instead of
            // silently dropping the first reply when the user speaks immediately.
            pendingAndroidSpeech = message to utteranceId
            return
        }
        val result = engine.speak(message, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        if (result == TextToSpeech.ERROR) {
            updateStatus("Unable to speak response", "Check the Android text-to-speech engine in system settings.")
        }
    }

    private fun respond(message: String) {
        updateStatus(message, transcriptView?.text?.toString().orEmpty())
        speak(message, "jarvis-response")
    }

    private fun updateStatus(status: String, detail: String) {
        statusView?.text = status
        transcriptView?.text = detail
    }

    override fun onHide() {
        voiceLoopEnabled = false
        speechRecognizer?.cancel()
        fishAudioPlayer.stop()
        listenButton?.isEnabled = true
        ClapMonitorService.resumeAfterAssistant()
        super.onHide()
    }

    override fun onDestroy() {
        speechRecognizer?.destroy()
        speechRecognizer = null
        textToSpeech?.stop()
        textToSpeech?.shutdown()
        textToSpeechReady = false
        pendingAndroidSpeech = null
        fishAudioPlayer.stop()
        textToSpeech = null
        super.onDestroy()
    }
}
