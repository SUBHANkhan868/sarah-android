package com.subhan.sarah.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.getBottom
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.subhan.sarah.core.SarahState
import com.subhan.sarah.data.ChatMessage
import com.subhan.sarah.ui.MainViewModel
import com.subhan.sarah.ui.components.GlassSurface
import com.subhan.sarah.ui.components.SarahBackground
import com.subhan.sarah.ui.components.SarahOrb
import com.subhan.sarah.ui.theme.SarahColors
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MainScreen(vm: MainViewModel, onOpenSettings: () -> Unit) {
    val settings by vm.settings.collectAsState()
    val messages by vm.messages.collectAsState()
    val state by vm.state.collectAsState()
    val amplitude by vm.amplitude.collectAsState()
    val partial by vm.partialText.collectAsState()

    var input by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()
    val snackbar = remember { SnackbarHostState() }
    val handsFree = settings?.handsFree == true

    LaunchedEffect(Unit) { vm.errors.collect { snackbar.showSnackbar(it) } }
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
    }

    // Mic permission flow shared by the mic button and the hands-free toggle.
    var pendingAfterMic by remember { mutableStateOf<(() -> Unit)?>(null) }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) pendingAfterMic?.invoke()
        pendingAfterMic = null
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    fun withMic(action: () -> Unit) {
        if (com.subhan.sarah.core.Perms.mic(context)) action()
        else {
            pendingAfterMic = action
            micPermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val orbHeight = if (imeVisible) 96.dp else 230.dp

    fun send() {
        val t = input.trim()
        if (t.isNotEmpty()) {
            vm.sendText(t)
            input = ""
        }
    }

    SarahBackground {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            // ---- Top bar ----
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "SARAH",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 6.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        "Personal AI assistant  -  created by Subhan",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Filled.Settings, contentDescription = "Settings", tint = MaterialTheme.colorScheme.primary)
                }
            }

            // ---- Avatar ----
            Column(
                Modifier
                    .fillMaxWidth()
                    .animateContentSize(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                SarahOrb(
                    state = state,
                    amplitude = amplitude,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(orbHeight),
                    onClick = { if (state == SarahState.Idle) withMic { vm.orbTap() } else vm.orbTap() }
                )
                Text(
                    statusLabel(state, handsFree, settings?.wakeWordEnabled == true, settings?.wakeWord.orEmpty()),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                if (partial.isNotBlank()) {
                    Text(
                        "\"$partial\"",
                        style = MaterialTheme.typography.bodyMedium,
                        fontStyle = FontStyle.Italic,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp)
                    )
                }
            }

            // ---- Chat history ----
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (messages.isEmpty()) {
                    EmptyState(onSuggestion = { vm.sendText(it) })
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(messages, key = { it.id }) { MessageBubble(it) }
                    }
                }
            }

            // ---- Input bar: hands-free toggle + text field + mic + send ----
            GlassSurface(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                corner = 28.dp
            ) {
                Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FilterChip(
                            selected = handsFree,
                            onClick = {
                                if (handsFree) vm.update { it.copy(handsFree = false) }
                                else withMic { vm.update { it.copy(handsFree = true) } }
                            },
                            label = { Text("Hands-free continuous mode") },
                            leadingIcon = { Icon(Icons.Filled.Hearing, null, Modifier.size(18.dp)) }
                        )
                    }
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = input,
                            onValueChange = { input = it },
                            modifier = Modifier.weight(1f),
                            placeholder = { Text("Message Sarah  /  Sarah se baat karein") },
                            shape = RoundedCornerShape(22.dp),
                            maxLines = 4,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { send() })
                        )
                        // Mic
                        val listening = state == SarahState.Listening
                        FilledIconButton(
                            onClick = { withMic { vm.toggleMic() } },
                            modifier = Modifier.size(52.dp),
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = if (listening) SarahColors.Mint else MaterialTheme.colorScheme.secondary,
                                contentColor = if (listening) SarahColors.Obsidian else MaterialTheme.colorScheme.onSecondary
                            )
                        ) {
                            Icon(
                                if (listening) Icons.Filled.Stop else Icons.Filled.Mic,
                                contentDescription = "Microphone"
                            )
                        }
                        // Send
                        FilledIconButton(
                            onClick = { send() },
                            enabled = input.isNotBlank(),
                            modifier = Modifier.size(52.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send")
                        }
                    }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.TopCenter).safeDrawingPadding())
    }
}

private fun statusLabel(state: SarahState, handsFree: Boolean, wake: Boolean, wakeWord: String): String = when (state) {
    SarahState.Idle -> when {
        handsFree -> "Hands-free is on"
        wake -> "Say \"$wakeWord\" or tap the orb"
        else -> "Tap the orb or type to talk"
    }
    SarahState.Listening -> "Listening..."
    SarahState.Thinking -> "Thinking..."
    SarahState.Speaking -> "Speaking - tap to stop"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmptyState(onSuggestion: (String) -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            "Assalam o Alaikum, Subhan.",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            "Type a message or tap the mic. Try one of these:",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            listOf("Open WhatsApp", "YouTube par koi acha gana chalao", "Mera naam kya hai?", "Read my screen").forEach {
                FilterChip(selected = false, onClick = { onSuggestion(it) }, label = { Text(it) })
            }
        }
    }
}

@Composable
private fun MessageBubble(m: ChatMessage) {
    val isUser = m.role == "user"
    val isSystem = m.role == "system"
    val bubbleShape = if (isUser) RoundedCornerShape(20.dp, 20.dp, 4.dp, 20.dp) else RoundedCornerShape(20.dp, 20.dp, 20.dp, 4.dp)
    val background = when {
        isUser -> Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary.copy(alpha = 0.9f), MaterialTheme.colorScheme.secondary.copy(alpha = 0.9f)))
        isSystem -> Brush.linearGradient(listOf(MaterialTheme.colorScheme.error.copy(alpha = 0.18f), MaterialTheme.colorScheme.error.copy(alpha = 0.10f)))
        else -> Brush.linearGradient(listOf(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)))
    }
    val textColor = when {
        isUser -> MaterialTheme.colorScheme.onPrimary
        isSystem -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurface
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start) {
        Column(
            Modifier
                .widthIn(max = 300.dp)
                .clip(bubbleShape)
                .background(background)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            if (!isUser && !isSystem) {
                Text("Sarah", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            }
            Text(m.text, color = textColor, style = MaterialTheme.typography.bodyMedium)
            Text(
                DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(m.timestamp)),
                style = MaterialTheme.typography.labelSmall,
                color = textColor.copy(alpha = 0.6f),
                modifier = Modifier.align(Alignment.End)
            )
        }
    }
}
