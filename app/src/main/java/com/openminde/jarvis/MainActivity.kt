package com.openminde.jarvis

import android.Manifest
import android.app.role.RoleManager
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.openminde.jarvis.audio.ClapMonitorService

class MainActivity : ComponentActivity() {
    private val assistantRole = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { }

    private val notificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    private val microphonePermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startClapMonitor()
    }

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Color(0xFF61DDF2),
                background = Color(0xFF06111F),
                surface = Color(0xFF0B1D30),
                onBackground = Color(0xFFEAF8FF),
                onSurface = Color(0xFFEAF8FF)
            )) {
                JarvisHome(
                    onSetAssistant = ::requestAssistantRole,
                    onAccessibility = {
                        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    },
                    onEnableClap = ::requestClapPermissions
                )
            }
        }
    }

    private fun requestClapPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun startClapMonitor() {
        val intent = Intent(this, ClapMonitorService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
    }

    private fun requestAssistantRole() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = getSystemService(RoleManager::class.java)
            if (roleManager.isRoleAvailable(RoleManager.ROLE_ASSISTANT) &&
                !roleManager.isRoleHeld(RoleManager.ROLE_ASSISTANT)
            ) {
                assistantRole.launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_ASSISTANT))
            }
        }
    }
}

@Composable
private fun JarvisHome(
    onSetAssistant: () -> Unit,
    onAccessibility: () -> Unit,
    onEnableClap: () -> Unit
) {
    val background = Brush.verticalGradient(
        listOf(Color(0xFF07182A), Color(0xFF030912), Color(0xFF071522))
    )
    Surface(modifier = Modifier.fillMaxSize(), color = Color.Transparent) {
        Column(
            modifier = Modifier.fillMaxSize().background(background).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text("J A R V I S", color = Color(0xFFB9F4FF), fontSize = 13.sp, letterSpacing = 5.sp)
            Spacer(Modifier.height(30.dp))
            Text("◉", color = Color(0xFF5ADCF3), fontSize = 92.sp, fontWeight = FontWeight.Light)
            Text("Your phone. Your assistant.", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            Text(
                "Native Android foundation for your Pixel 9a. Set JARVIS as assistant, grant phone-control access, and enable a visible double-clap listening session.",
                color = Color(0xFF9BB4C8), fontSize = 14.sp, lineHeight = 21.sp
            )
            Spacer(Modifier.height(28.dp))
            Button(
                onClick = onSetAssistant,
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF147F9B))
            ) { Text("Set JARVIS as default assistant", fontWeight = FontWeight.SemiBold) }
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = onEnableClap,
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16445A))
            ) { Text("Enable double-clap activation") }
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = onAccessibility,
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10283D))
            ) { Text("Configure phone-control permission") }
            Spacer(Modifier.height(20.dp))
            Text(
                "Double-clap monitoring uses a visible ongoing microphone notification. Stop it at any time from that notification. Hey Jarvis hotword activation will use Android's supported assistant hotword path where the device exposes it.",
                color = Color(0xFF718DA5), fontSize = 11.sp, lineHeight = 17.sp
            )
        }
    }
}
