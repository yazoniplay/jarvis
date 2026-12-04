package com.openminde.jarvis

import android.Manifest
import android.app.role.RoleManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.openminde.jarvis.ai.ChatTurn
import com.openminde.jarvis.ai.GeminiClient
import com.openminde.jarvis.ai.GroqClient
import com.openminde.jarvis.ai.FishAudioClient
import com.openminde.jarvis.ai.FishAudioPlayer
import com.openminde.jarvis.ai.SecureApiKeyStore
import com.openminde.jarvis.audio.ClapMonitorService
import com.openminde.jarvis.audio.WakeWordService
import java.util.concurrent.Executors

private data class ChatMessage(val role: String, val text: String)

class MainActivity : ComponentActivity() {
    private val assistantRole = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        val roleManager = getSystemService(RoleManager::class.java)
        val isDefault = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            roleManager?.isRoleHeld(RoleManager.ROLE_ASSISTANT) == true
        Toast.makeText(
            this,
            if (isDefault) "JARVIS is now your default digital assistant."
            else "JARVIS was not selected as the default assistant.",
            Toast.LENGTH_LONG
        ).show()
    }

    private var pendingActivation = "clap"

    private val notificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    private val microphonePermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startActivationService()
    }

    private val worker = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var keyStore: SecureApiKeyStore
    private lateinit var fishAudioPlayer: FishAudioPlayer

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        keyStore = SecureApiKeyStore(this)
        fishAudioPlayer = FishAudioPlayer(this)
        setContent {
            MaterialTheme {
                JarvisHome(
                    hasGroqKey = runCatching { keyStore.read("groq") != null }.getOrDefault(false),
                    hasFishKey = runCatching { keyStore.read("fish") != null }.getOrDefault(false),
                    savedFishVoiceId = runCatching { keyStore.readFishVoiceId().orEmpty() }.getOrDefault(""),
                    onSetAssistant = ::requestAssistantRole,
                    onAccessibility = { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                    onEnableClap = ::requestClapPermissions,
                    onEnableHotword = ::requestHotwordPermissions,
                    onSaveGroqKey = { key -> keyStore.save("groq", key) },
                    onSaveFishKey = { key -> keyStore.save("fish", key) },
                    onSaveFishVoiceId = { voiceId -> keyStore.saveFishVoiceId(voiceId) },
                    onTestGroq = { complete ->
                        worker.execute {
                            val result = runCatching {
                                val key = keyStore.read("groq")
                                    ?: throw IllegalStateException("Add your Groq API key first.")
                                GroqClient.generate(key, listOf(ChatTurn("user", "Reply with exactly: Groq connection successful.")))
                            }
                            mainHandler.post { complete(result) }
                        }
                    },
                    onTestFish = { voiceId, complete ->
                        worker.execute {
                            val result = runCatching {
                                val key = keyStore.read("fish")
                                    ?: throw IllegalStateException("Add your Fish Audio API key first.")
                                FishAudioClient.synthesize(key, "JARVIS voice test. All systems operational.", voiceId)
                            }
                            mainHandler.post {
                                result.onSuccess { audio ->
                                    runCatching {
                                        fishAudioPlayer.play(audio, onFinished = { complete(Result.success(Unit)) }, onError = { complete(Result.failure(IllegalStateException("Could not play Fish Audio output."))) })
                                    }.onFailure { complete(Result.failure(it)) }
                                }.onFailure { complete(Result.failure(it)) }
                            }
                        }
                    },
                    onSend = { prompt, history, complete ->
                        worker.execute {
                            val result = runCatching {
                                val groqKey = keyStore.read("groq")
                                if (!groqKey.isNullOrBlank()) {
                                    GroqClient.generate(groqKey, history)
                                } else {
                                    val geminiKey = keyStore.read()
                                        ?: throw IllegalStateException("Add your Groq API key in AI settings first.")
                                    GeminiClient.generate(geminiKey, history)
                                }
                            }
                            mainHandler.post { complete(result) }
                        }
                    }
                )
            }
        }
    }

    private fun requestClapPermissions() = requestActivationPermissions("clap")

    private fun requestHotwordPermissions() = requestActivationPermissions("hotword")

    private fun requestActivationPermissions(mode: String) {
        pendingActivation = mode
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun startActivationService() {
        val service = if (pendingActivation == "hotword") WakeWordService::class.java
            else ClapMonitorService::class.java
        val otherService = if (pendingActivation == "hotword") ClapMonitorService::class.java
            else WakeWordService::class.java
        stopService(Intent(this, otherService))
        val intent = Intent(this, service)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent)
        else startService(intent)
    }

    private fun requestAssistantRole() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            Toast.makeText(this, "Android's assistant role requires Android 10 or newer.", Toast.LENGTH_LONG).show()
            return
        }

        val roleManager = getSystemService(RoleManager::class.java)
        if (roleManager == null || !roleManager.isRoleAvailable(RoleManager.ROLE_ASSISTANT)) {
            Toast.makeText(this, "Android does not currently expose the assistant role. Opening voice input settings.", Toast.LENGTH_LONG).show()
            openVoiceInputSettings()
            return
        }

        if (roleManager.isRoleHeld(RoleManager.ROLE_ASSISTANT)) {
            Toast.makeText(this, "JARVIS is already your default digital assistant.", Toast.LENGTH_SHORT).show()
            openVoiceInputSettings()
            return
        }

        assistantRole.launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_ASSISTANT))
    }

    private fun openVoiceInputSettings() {
        runCatching {
            startActivity(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS))
        }.onFailure {
            runCatching { startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) }
        }
    }

    override fun onDestroy() {
        worker.shutdown()
        fishAudioPlayer.stop()
        super.onDestroy()
    }
}

@Composable
private fun JarvisHome(
    hasGroqKey: Boolean,
    hasFishKey: Boolean,
    savedFishVoiceId: String,
    onSetAssistant: () -> Unit,
    onAccessibility: () -> Unit,
    onEnableClap: () -> Unit,
    onEnableHotword: () -> Unit,
    onSaveGroqKey: (String) -> Unit,
    onSaveFishKey: (String) -> Unit,
    onSaveFishVoiceId: (String) -> Unit,
    onTestGroq: (((Result<String>) -> Unit) -> Unit),
    onTestFish: (String, (Result<Unit>) -> Unit) -> Unit,
    onSend: (String, List<ChatTurn>, (Result<String>) -> Unit) -> Unit
) {
    val messages = remember { mutableStateListOf<ChatMessage>() }
    var prompt by remember { mutableStateOf("") }
    var groqKeyDraft by remember { mutableStateOf("") }
    var fishKeyDraft by remember { mutableStateOf("") }
    var fishVoiceDraft by remember { mutableStateOf(savedFishVoiceId) }
    var groqSaved by remember { mutableStateOf(hasGroqKey) }
    var fishSaved by remember { mutableStateOf(hasFishKey) }
    var testing by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(!hasGroqKey || !hasFishKey) }
    var sending by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf(if (hasGroqKey) "GROQ CONNECTED" else "GROQ NOT CONNECTED") }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
    }

    val background = Brush.verticalGradient(
        listOf(Color(0xFF07182A), Color(0xFF030912), Color(0xFF071522))
    )

    Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF030912)) {
        Column(
            modifier = Modifier.fillMaxSize().background(background)
                .padding(horizontal = 18.dp).imePadding()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("J A R V I S", color = Color(0xFFB9F4FF), fontSize = 12.sp, letterSpacing = 4.sp, fontWeight = FontWeight.Bold)
                    Text("PERSONAL INTELLIGENCE", color = Color(0xFF68869F), fontSize = 9.sp, letterSpacing = 2.sp)
                }
                TextButton(onClick = { showSettings = !showSettings }) {
                    Text(if (showSettings) "CLOSE SETTINGS" else "AI SETTINGS", color = Color(0xFF8EEBFA), fontSize = 10.sp, letterSpacing = 1.sp)
                }
            }

            AnimatedVisibility(visible = showSettings) {
                Card(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xCC0D2438)),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text("AI ENGINE · GROQ", color = Color(0xFFB7F5FF), fontSize = 11.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(5.dp))
                        Text(if (groqSaved) "Groq key encrypted on this device." else "Groq powers JARVIS general intelligence.", color = Color(0xFF9BB4C8), fontSize = 12.sp)
                        OutlinedTextField(
                            value = groqKeyDraft,
                            onValueChange = { groqKeyDraft = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("Groq API key") },
                            placeholder = { Text("gsk_…") },
                            visualTransformation = PasswordVisualTransformation(),
                            colors = jarvisFieldColors()
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Button(onClick = {
                                if (groqKeyDraft.isNotBlank()) {
                                    onSaveGroqKey(groqKeyDraft)
                                    groqKeyDraft = ""
                                    groqSaved = true
                                    status = "GROQ KEY SAVED"
                                }
                            }, enabled = groqKeyDraft.isNotBlank(), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF167F9C))) {
                                Text("Save Groq", fontSize = 12.sp)
                            }
                            TextButton(onClick = {
                                testing = true
                                onTestGroq { result ->
                                    testing = false
                                    status = result.fold({ "GROQ TEST PASSED" }, { "GROQ ERROR: " + (it.message ?: "Unknown") })
                                }
                            }, enabled = groqSaved && !testing) { Text("Test Groq", color = Color(0xFF8EEBFA), fontSize = 11.sp) }
                        }

                        Spacer(Modifier.height(14.dp))
                        Text("VOICE ENGINE · FISH AUDIO", color = Color(0xFFB7F5FF), fontSize = 11.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(5.dp))
                        Text(if (fishSaved) "Fish Audio key encrypted on this device." else "Fish Audio generates JARVIS's spoken replies.", color = Color(0xFF9BB4C8), fontSize = 12.sp)
                        OutlinedTextField(
                            value = fishKeyDraft,
                            onValueChange = { fishKeyDraft = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("Fish Audio API key") },
                            placeholder = { Text("Paste your key") },
                            visualTransformation = PasswordVisualTransformation(),
                            colors = jarvisFieldColors()
                        )
                        OutlinedTextField(
                            value = fishVoiceDraft,
                            onValueChange = { fishVoiceDraft = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("Fish Audio voice model ID (optional)") },
                            placeholder = { Text("Leave blank for default voice") },
                            colors = jarvisFieldColors()
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Button(onClick = {
                                if (fishKeyDraft.isNotBlank()) {
                                    onSaveFishKey(fishKeyDraft)
                                    fishKeyDraft = ""
                                    fishSaved = true
                                    status = "FISH AUDIO KEY SAVED"
                                }
                                onSaveFishVoiceId(fishVoiceDraft)
                            }, enabled = fishKeyDraft.isNotBlank() || fishVoiceDraft.isNotBlank(), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF167F9C))) {
                                Text("Save voice", fontSize = 12.sp)
                            }
                            TextButton(onClick = {
                                testing = true
                                onTestFish(fishVoiceDraft) { result ->
                                    testing = false
                                    status = result.fold({ "FISH AUDIO TEST PASSED" }, { "FISH AUDIO ERROR: " + (it.message ?: "Unknown") })
                                }
                            }, enabled = fishSaved && !testing) { Text("Test voice", color = Color(0xFF8EEBFA), fontSize = 11.sp) }
                        }
                        Text("Groq requests use your Groq account. Fish Audio uses the s2.1-pro-free model for this test. Check provider usage and limits before extended testing.", color = Color(0xFF6E8BA2), fontSize = 10.sp, lineHeight = 15.sp)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                AnimatedJarvisOrb(modifier = Modifier.size(136.dp), active = sending)
            }
            Text(
                if (sending) "THINKING" else status,
                modifier = Modifier.fillMaxWidth(),
                color = if (sending) Color(0xFF8EEBFA) else Color(0xFF65859D),
                fontSize = 9.sp, letterSpacing = 2.4.sp, fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(8.dp))

            if (messages.isEmpty()) {
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("At your service.", color = Color(0xFFE7F7FF), fontSize = 25.sp, fontWeight = FontWeight.Light)
                    Spacer(Modifier.height(8.dp))
                    Text("Ask anything. Think out loud. Let's get to work.", color = Color(0xFF7F9AAF), fontSize = 13.sp)
                    Spacer(Modifier.height(20.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SuggestionChip("Explain a topic") { prompt = "Explain a topic to me: " }
                        SuggestionChip("Plan my day") { prompt = "Help me plan my day." }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 12.dp)
                ) {
                    items(messages) { message ->
                        MessageBubble(message)
                    }
                    if (sending) {
                        item {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color(0xFF72DFF2), strokeWidth = 2.dp)
                                Spacer(Modifier.width(10.dp))
                                Text("JARVIS is thinking…", color = Color(0xFF86A5BA), fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 10.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Message JARVIS…", color = Color(0xFF66839A)) },
                    maxLines = 4,
                    shape = RoundedCornerShape(22.dp),
                    colors = jarvisFieldColors(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = {
                        if (!sending && prompt.isNotBlank()) {
                            val text = prompt.trim()
                            prompt = ""
                            messages.add(ChatMessage("user", text))
                            val history = messages.map { ChatTurn(it.role, it.text) }
                            sending = true
                            onSend(text, history) { result ->
                                result.onSuccess {
                                    messages.add(ChatMessage("assistant", it))
                                    status = "SYSTEM READY"
                                }.onFailure {
                                    messages.add(ChatMessage("assistant", "I couldn't complete that request: ${it.message ?: "Unknown error"}"))
                                    status = "CHECK CONNECTION"
                                }
                                sending = false
                            }
                        }
                    })
                )
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        val text = prompt.trim()
                        if (text.isNotBlank() && !sending) {
                            prompt = ""
                            messages.add(ChatMessage("user", text))
                            val history = messages.map { ChatTurn(it.role, it.text) }
                            sending = true
                            status = "PROCESSING REQUEST"
                            onSend(text, history) { result ->
                                result.onSuccess {
                                    messages.add(ChatMessage("assistant", it))
                                    status = "SYSTEM READY"
                                }.onFailure {
                                    messages.add(ChatMessage("assistant", "I couldn't complete that request: ${it.message ?: "Unknown error"}"))
                                    status = "CHECK CONNECTION"
                                }
                                sending = false
                            }
                        }
                    },
                    enabled = prompt.isNotBlank() && !sending,
                    modifier = Modifier.size(54.dp),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF167F9C), disabledContainerColor = Color(0xFF18364A))
                ) { Text("↑", fontSize = 23.sp, fontWeight = FontWeight.Light) }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TextButton(onClick = onSetAssistant, modifier = Modifier.weight(1f)) {
                    Text("DEFAULT ASSISTANT", color = Color(0xFF7EA2B9), fontSize = 8.sp, letterSpacing = 0.3.sp)
                }
                TextButton(onClick = onEnableHotword, modifier = Modifier.weight(1f)) {
                    Text("HEY JARVIS", color = Color(0xFF8EEBFA), fontSize = 8.sp, letterSpacing = 0.5.sp)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TextButton(onClick = onEnableClap, modifier = Modifier.weight(1f)) {
                    Text("DOUBLE-CLAP", color = Color(0xFF7EA2B9), fontSize = 8.sp, letterSpacing = 0.5.sp)
                }
                TextButton(onClick = onAccessibility, modifier = Modifier.weight(1f)) {
                    Text("PHONE ACCESS", color = Color(0xFF7EA2B9), fontSize = 8.sp, letterSpacing = 0.5.sp)
                }
            }
        }
    }
}

@Composable
private fun jarvisFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color(0xFFEAF8FF),
    unfocusedTextColor = Color(0xFFEAF8FF),
    focusedBorderColor = Color(0xFF4DCBE5),
    unfocusedBorderColor = Color(0xFF25465C),
    cursorColor = Color(0xFF8EEBFA),
    focusedLabelColor = Color(0xFF8EEBFA),
    unfocusedLabelColor = Color(0xFF7794A9)
)

@Composable
private fun SuggestionChip(label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Text(label, color = Color(0xFF8EEBFA), fontSize = 11.sp)
    }
}

@Composable
private fun MessageBubble(message: ChatMessage) {
    val isUser = message.role == "user"
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(0.88f),
            shape = RoundedCornerShape(
                topStart = 18.dp, topEnd = 18.dp,
                bottomStart = if (isUser) 18.dp else 5.dp,
                bottomEnd = if (isUser) 5.dp else 18.dp
            ),
            colors = CardDefaults.cardColors(
                containerColor = if (isUser) Color(0xFF123C53) else Color(0xCC10263A)
            )
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 11.dp)) {
                Text(
                    if (isUser) "YOU" else "JARVIS",
                    color = if (isUser) Color(0xFF80DDF0) else Color(0xFF8DEBF6),
                    fontSize = 9.sp, letterSpacing = 1.8.sp, fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(5.dp))
                Text(message.text, color = Color(0xFFE5F3FA), fontSize = 14.sp, lineHeight = 21.sp)
            }
        }
    }
}

@Composable
private fun AnimatedJarvisOrb(modifier: Modifier = Modifier, active: Boolean) {
    val transition = rememberInfiniteTransition(label = "jarvis-orb")
    val pulse by transition.animateFloat(
        initialValue = 0.91f, targetValue = if (active) 1.09f else 1.025f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (active) 620 else 2100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ), label = "orb-pulse"
    )
    val rotation by transition.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(if (active) 1900 else 11000, easing = androidx.compose.animation.core.LinearEasing)),
        label = "orb-rotation"
    )
    val counterRotation by transition.animateFloat(
        initialValue = 360f, targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(if (active) 2600 else 15000, easing = androidx.compose.animation.core.LinearEasing)),
        label = "orb-counter-rotation"
    )
    val shimmer by transition.animateFloat(
        initialValue = 0.35f, targetValue = 0.9f,
        animationSpec = infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "orb-shimmer"
    )

    Canvas(modifier = modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = size.minDimension * 0.255f * pulse
        val orbit = radius * 1.55f

        // Atmospheric bloom behind the core.
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0x995BEAFF),
                    Color(0x5541BCEB),
                    Color(0x22136DAD),
                    Color.Transparent
                ),
                center = center,
                radius = radius * 3.35f
            ),
            radius = radius * 3.35f,
            center = center
        )

        // Fine outer halo and rotating orbital tracks.
        drawCircle(
            color = Color(0x335CE5F6),
            radius = orbit * 1.28f,
            center = center,
            style = Stroke(width = 0.8.dp.toPx())
        )
        rotate(rotation) {
            drawCircle(
                color = Color(0x885CE5F6),
                radius = orbit,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )
            drawArc(
                brush = Brush.sweepGradient(
                    listOf(Color.Transparent, Color(0xFFBDFBFF), Color(0xFF35CDEB), Color.Transparent),
                    center
                ),
                startAngle = 12f,
                sweepAngle = 108f,
                useCenter = false,
                topLeft = Offset(center.x - orbit * 1.22f, center.y - orbit * 1.22f),
                size = androidx.compose.ui.geometry.Size(orbit * 2.44f, orbit * 2.44f),
                style = Stroke(width = 2.dp.toPx())
            )
            drawCircle(
                color = Color(0xFFE5FFFF),
                radius = 2.6.dp.toPx(),
                center = Offset(center.x + orbit, center.y)
            )
        }
        rotate(counterRotation) {
            drawArc(
                color = Color(0x9971E7F5),
                startAngle = 188f,
                sweepAngle = 92f,
                useCenter = false,
                topLeft = Offset(center.x - orbit * 1.48f, center.y - orbit * 1.48f),
                size = androidx.compose.ui.geometry.Size(orbit * 2.96f, orbit * 2.96f),
                style = Stroke(width = 1.3.dp.toPx())
            )
            drawCircle(
                color = Color(0xFF79EDFA),
                radius = 1.8.dp.toPx(),
                center = Offset(center.x, center.y - orbit * 1.48f)
            )
        }

        // Glass-like energy sphere.
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFFF4FFFF),
                    Color(0xFF9DF6FF),
                    Color(0xFF3ACDEB),
                    Color(0xFF126C9F),
                    Color(0xFF082D55)
                ),
                center = Offset(center.x - radius * 0.32f, center.y - radius * 0.38f),
                radius = radius * 1.72f
            ),
            radius = radius,
            center = center
        )
        drawCircle(
            color = Color.White.copy(alpha = shimmer * 0.34f),
            radius = radius * 0.72f,
            center = Offset(center.x - radius * 0.24f, center.y - radius * 0.3f),
            style = Stroke(width = 0.9.dp.toPx())
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.82f),
            radius = radius * 0.085f,
            center = Offset(center.x - radius * 0.3f, center.y - radius * 0.38f)
        )
    }
}
