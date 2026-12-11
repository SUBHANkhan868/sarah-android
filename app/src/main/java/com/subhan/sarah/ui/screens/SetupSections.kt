package com.subhan.sarah.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.subhan.sarah.data.AppSettings
import com.subhan.sarah.ui.MainViewModel
import com.subhan.sarah.ui.components.BusyIndicator
import com.subhan.sarah.ui.components.StatusLine
import kotlinx.coroutines.launch

val GEMINI_PRESETS = listOf(
    "gemini-2.5-flash",
    "gemini-2.5-pro",
    "gemini-2.5-flash-lite",
    "gemini-2.0-flash",
    "gemini-flash-latest"
)

val ELEVEN_MODEL_PRESETS = listOf("eleven_multilingual_v2", "eleven_turbo_v2_5", "eleven_flash_v2_5")

@Composable
private fun SecretField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier
) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        modifier = modifier.fillMaxWidth(),
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, contentDescription = "Toggle visibility")
            }
        }
    )
}

/** Step 1 of onboarding + the Gemini block in Settings. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GeminiSetupSection(vm: MainViewModel) {
    val initial = remember { vm.settings.value ?: AppSettings() }
    var key by rememberSaveable { mutableStateOf(initial.geminiKey) }
    var model by rememberSaveable { mutableStateOf(initial.geminiModel) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var models by remember { mutableStateOf<List<String>>(emptyList()) }
    var menuOpen by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(
            onClick = { uriHandler.openUri("https://aistudio.google.com/apikey") },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Get a free API key (aistudio.google.com/apikey)")
        }

        SecretField(
            value = key,
            onValueChange = {
                key = it
                vm.update { s -> s.copy(geminiKey = it.trim()) }
            },
            label = "Google AI API Key"
        )

        Text("Model", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GEMINI_PRESETS.forEach { preset ->
                FilterChip(
                    selected = model == preset,
                    onClick = {
                        model = preset
                        vm.update { s -> s.copy(geminiModel = preset) }
                    },
                    label = { Text(preset) }
                )
            }
        }
        OutlinedTextField(
            value = model,
            onValueChange = {
                model = it
                vm.update { s -> s.copy(geminiModel = it.trim()) }
            },
            label = { Text("Custom model name") },
            supportingText = { Text("Type any model id, e.g. gemini-2.5-flash. Use a '-latest' alias to avoid deprecations.") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                enabled = !busy && key.isNotBlank(),
                onClick = {
                    scope.launch {
                        busy = true
                        status = null
                        val r = vm.testGemini(key, model)
                        status = r.fold({ true to it }, { false to (it.message ?: "Failed") })
                        busy = false
                    }
                }
            ) {
                if (busy) BusyIndicator() else Icon(Icons.Filled.Wifi, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Test Connection")
            }
            Box {
                OutlinedButton(
                    enabled = !busy && key.isNotBlank(),
                    onClick = {
                        scope.launch {
                            busy = true
                            val r = vm.fetchModels(key)
                            r.onSuccess {
                                models = it
                                status = true to "Found ${it.size} models. Pick one from the list."
                                menuOpen = it.isNotEmpty()
                            }.onFailure { status = false to (it.message ?: "Could not fetch models") }
                            busy = false
                        }
                    }
                ) {
                    Text(if (models.isEmpty()) "Fetch models" else "Models (${models.size})")
                    Icon(Icons.Filled.ArrowDropDown, null)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    models.forEach { m ->
                        DropdownMenuItem(
                            text = { Text(m) },
                            onClick = {
                                model = m
                                vm.update { s -> s.copy(geminiModel = m) }
                                menuOpen = false
                            }
                        )
                    }
                }
            }
        }
        status?.let { StatusLine(it.first, it.second) }
    }
}

/** Step 2 of onboarding + the ElevenLabs block in Settings. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ElevenLabsSetupSection(vm: MainViewModel) {
    val initial = remember { vm.settings.value ?: AppSettings() }
    var key by rememberSaveable { mutableStateOf(initial.elevenKey) }
    var voiceId by rememberSaveable { mutableStateOf(initial.elevenVoiceId) }
    var model by rememberSaveable { mutableStateOf(initial.elevenModel) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(
            onClick = { uriHandler.openUri("https://elevenlabs.io/app/settings/api-keys") },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Open ElevenLabs API keys page")
        }
        SecretField(
            value = key,
            onValueChange = {
                key = it
                vm.update { s -> s.copy(elevenKey = it.trim()) }
            },
            label = "ElevenLabs API Key"
        )
        OutlinedTextField(
            value = voiceId,
            onValueChange = {
                voiceId = it
                vm.update { s -> s.copy(elevenVoiceId = it.trim()) }
            },
            label = { Text("Voice ID") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Text("Voice model", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ELEVEN_MODEL_PRESETS.forEach { preset ->
                FilterChip(
                    selected = model == preset,
                    onClick = {
                        model = preset
                        vm.update { s -> s.copy(elevenModel = preset) }
                    },
                    label = { Text(preset) }
                )
            }
        }
        OutlinedTextField(
            value = model,
            onValueChange = {
                model = it
                vm.update { s -> s.copy(elevenModel = it.trim()) }
            },
            label = { Text("Voice model id") },
            supportingText = { Text("eleven_multilingual_v2 gives the most natural Roman Urdu pronunciation.") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            enabled = !busy && key.isNotBlank() && voiceId.isNotBlank(),
            onClick = {
                scope.launch {
                    busy = true
                    status = null
                    val r = vm.testVoice(key, voiceId, model)
                    status = r.fold({ true to it }, { false to (it.message ?: "Failed") })
                    busy = false
                }
            }
        ) {
            if (busy) BusyIndicator() else Icon(Icons.Filled.RecordVoiceOver, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Test Voice")
        }
        status?.let { StatusLine(it.first, it.second) }
        Text(
            "If ElevenLabs is skipped, offline or out of quota, Sarah automatically speaks with Android's built-in voice.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
