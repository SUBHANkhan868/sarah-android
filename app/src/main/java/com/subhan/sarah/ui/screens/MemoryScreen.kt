package com.subhan.sarah.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.subhan.sarah.ui.MainViewModel
import com.subhan.sarah.ui.components.GlassSurface

private enum class ConfirmTarget { None, Memory, Chat }

@Composable
fun MemoryScreen(vm: MainViewModel, onBack: () -> Unit) {
    val facts by vm.memory.collectAsState()
    var confirm by remember { mutableStateOf(ConfirmTarget.None) }

    ScreenScaffold("Sarah's memory", onBack) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "Facts Sarah has learned about you. She uses them in every conversation, typed or spoken, across sessions.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { confirm = ConfirmTarget.Memory },
                    enabled = facts.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Clear memory") }
                OutlinedButton(onClick = { confirm = ConfirmTarget.Chat }) { Text("Clear chat history") }
            }
            if (facts.isEmpty()) {
                Text("Nothing saved yet. Tell Sarah things like \"I prefer tea over coffee\" and she'll remember.", style = MaterialTheme.typography.bodyMedium)
            }
            LazyColumn(
                Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(facts, key = { it.id }) { f ->
                    GlassSurface(Modifier.fillMaxWidth(), corner = 16.dp) {
                        Row(Modifier.padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(f.key.replace('_', ' '), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                Text(f.value, style = MaterialTheme.typography.bodyMedium)
                            }
                            IconButton(onClick = { vm.deleteMemory(f.id) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Forget", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirm != ConfirmTarget.None) {
        val isMemory = confirm == ConfirmTarget.Memory
        AlertDialog(
            onDismissRequest = { confirm = ConfirmTarget.None },
            title = { Text(if (isMemory) "Clear Sarah's memory?" else "Clear chat history?") },
            text = { Text(if (isMemory) "She will forget everything she learned about you. This cannot be undone." else "All messages will be deleted from this device. Her memory facts are kept.") },
            confirmButton = {
                TextButton(onClick = {
                    if (isMemory) vm.clearMemory() else vm.clearChat()
                    confirm = ConfirmTarget.None
                }) { Text("Clear", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirm = ConfirmTarget.None }) { Text("Cancel") } }
        )
    }
}
