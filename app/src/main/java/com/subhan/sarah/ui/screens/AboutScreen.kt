package com.subhan.sarah.ui.screens

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.subhan.sarah.core.SarahState
import com.subhan.sarah.ui.components.GlassSurface
import com.subhan.sarah.ui.components.SarahOrb
import com.subhan.sarah.ui.components.SectionCard

@Composable
fun AboutScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val version = remember {
        try {
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "1.0.0"
        } catch (e: Exception) {
            "1.0.0"
        }
    }

    ScreenScaffold("About", onBack) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SarahOrb(SarahState.Idle, 0f, Modifier.fillMaxWidth().height(200.dp))
            Text("SARAH", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black, letterSpacing = 8.sp, color = MaterialTheme.colorScheme.primary)
            GlassSurface(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Created by Subhan", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        "Sarah is a personal AI assistant, inspired by J.A.R.V.I.S., designed and built by her creator Subhan. She speaks English and Roman Urdu.",
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
            SectionCard("Version") {
                InfoRow("App version", version)
                InfoRow("Android", "API ${Build.VERSION.SDK_INT} (${Build.VERSION.RELEASE})")
                InfoRow("Device", "${Build.MANUFACTURER} ${Build.MODEL}")
            }
            SectionCard("Architecture") {
                InfoRow("Language / UI", "Kotlin 2.0 + Jetpack Compose + Material 3")
                InfoRow("Pattern", "Single SarahEngine (state machine) + MVVM ViewModel")
                InfoRow("Brain", "Google Gemini REST (generateContent, JSON actions)")
                InfoRow("Voice out", "ElevenLabs TTS -> Android TTS fallback")
                InfoRow("Voice in", "Android SpeechRecognizer (hands-free loop)")
                InfoRow("Memory", "Room (chat + facts) and DataStore (settings)")
                InfoRow("Wake word", "Foreground microphone service")
                InfoRow("Automation", "Intents + AccessibilityService + optional root (su)")
                InfoRow("Notifications", "NotificationListenerService + inline reply")
                InfoRow("Overlay", "WindowManager floating orb service")
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Text(label, Modifier.weight(0.38f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, Modifier.weight(0.62f), style = MaterialTheme.typography.bodyMedium)
    }
}
