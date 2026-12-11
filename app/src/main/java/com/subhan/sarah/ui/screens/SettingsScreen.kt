package com.subhan.sarah.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.subhan.sarah.data.AppSettings
import com.subhan.sarah.ui.MainViewModel
import com.subhan.sarah.ui.components.SarahBackground
import com.subhan.sarah.ui.components.SectionCard
import com.subhan.sarah.ui.components.SettingSwitch

@Composable
fun ScreenScaffold(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    SarahBackground {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.primary)
                }
                Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            content()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    vm: MainViewModel,
    onBack: () -> Unit,
    onOpenMemory: () -> Unit,
    onOpenAbout: () -> Unit
) {
    val settings by vm.settings.collectAsState()
    val s = settings ?: AppSettings()
    val memory by vm.memory.collectAsState()
    var wakeWord by rememberSaveable { mutableStateOf(s.wakeWord) }

    ScreenScaffold("Settings", onBack) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SectionCard("Appearance") {
                SettingSwitch(
                    title = "Dark mode",
                    subtitle = "Obsidian & cyan J.A.R.V.I.S. look. Turn off for the light theme.",
                    checked = s.darkMode,
                    onCheckedChange = { v -> vm.update { it.copy(darkMode = v) } }
                )
            }

            SectionCard("Voice & behaviour") {
                SettingSwitch(
                    title = "Hands-free continuous mode",
                    subtitle = "Sarah keeps listening after every reply.",
                    checked = s.handsFree,
                    onCheckedChange = { v -> vm.update { it.copy(handsFree = v) } }
                )
                SettingSwitch(
                    title = "Wake word",
                    subtitle = "A foreground service listens for \"${s.wakeWord}\" even when the app is closed.",
                    checked = s.wakeWordEnabled,
                    onCheckedChange = { v -> vm.update { it.copy(wakeWordEnabled = v) } }
                )
                OutlinedTextField(
                    value = wakeWord,
                    onValueChange = {
                        wakeWord = it
                        if (it.isNotBlank()) vm.update { st -> st.copy(wakeWord = it.trim()) }
                    },
                    label = { Text("Wake word phrase") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                SettingSwitch(
                    title = "Speak replies aloud",
                    subtitle = "Applies to typed and spoken conversations alike.",
                    checked = s.speakReplies,
                    onCheckedChange = { v -> vm.update { it.copy(speakReplies = v) } }
                )
                SettingSwitch(
                    title = "Announce notifications",
                    subtitle = "Read new WhatsApp / chat messages aloud and ask before replying.",
                    checked = s.notifAnnounce,
                    onCheckedChange = { v -> vm.update { it.copy(notifAnnounce = v) } }
                )
                SettingSwitch(
                    title = "Floating mini orb",
                    subtitle = "Shows a draggable Sarah orb over other apps (needs overlay permission).",
                    checked = s.floatingOrb,
                    onCheckedChange = { v -> vm.update { it.copy(floatingOrb = v) } }
                )
                Text("Speech recognition language", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        "en-IN" to "English (India) - best for Roman Urdu",
                        "en-US" to "English (US)",
                        "ur-PK" to "Urdu (Pakistan)",
                        "hi-IN" to "Hindi"
                    ).forEach { (tag, label) ->
                        FilterChip(
                            selected = s.speechLang == tag,
                            onClick = { vm.update { it.copy(speechLang = tag) } },
                            label = { Text(label) }
                        )
                    }
                }
            }

            SectionCard("Google Gemini") { GeminiSetupSection(vm) }
            SectionCard("ElevenLabs voice") { ElevenLabsSetupSection(vm) }

            SectionCard("Sarah's long-term memory") {
                Text(
                    "${memory.size} saved fact${if (memory.size == 1) "" else "s"} about you.",
                    style = MaterialTheme.typography.bodyMedium
                )
                NavRow("View / clear memory", onOpenMemory)
            }

            SectionCard("Permissions & root") { PermissionsPanel(vm) }

            SectionCard("About") {
                NavRow("About Sarah  -  Created by Subhan", onOpenAbout)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun NavRow(label: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.primary)
    }
}
