package com.nex.assistant.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nex.assistant.domain.OrbState
import com.nex.assistant.ui.theme.NexCyan
import com.nex.assistant.ui.theme.NexError
import com.nex.assistant.ui.theme.NexOffline
import com.nex.assistant.ui.theme.NexOnSurfaceMuted
import com.nex.assistant.ui.theme.NexPurple

@Composable
fun NexScreen(
    viewModel: NexViewModel,
    onRequestMicPermission: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val orbState by viewModel.orbState.collectAsStateWithLifecycle()
    val online by viewModel.online.collectAsStateWithLifecycle()
    val micGranted by viewModel.micPermissionGranted.collectAsStateWithLifecycle()
    val hasApiKey by viewModel.hasApiKey.collectAsStateWithLifecycle()
    val sessionActive by viewModel.sessionActive.collectAsStateWithLifecycle()
    val lastError by viewModel.lastError.collectAsStateWithLifecycle()
    val inputText by viewModel.inputTranscription.collectAsStateWithLifecycle()
    val outputText by viewModel.outputTranscription.collectAsStateWithLifecycle()

    var showSettings by remember { mutableStateOf(false) }

    Surface(modifier = modifier.fillMaxSize(), color = Color.Black) {
        Box(Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                // Header
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("NEX", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onBackground)
                        Text("Personal AI Operating Companion", style = MaterialTheme.typography.labelSmall, color = NexOnSurfaceMuted)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusDot(if (online) NexCyan else NexOffline)
                        Spacer(Modifier.width(6.dp))
                        Text(if (online) "Online" else "Offline", style = MaterialTheme.typography.labelSmall, color = NexOnSurfaceMuted)
                        Spacer(Modifier.width(12.dp))
                        IconButton(onClick = { showSettings = true }) {
                            Icon(Icons.Filled.Settings, contentDescription = "Settings", tint = NexOnSurfaceMuted)
                        }
                    }
                }

                // Central orb + status
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    NexOrb(state = orbState, size = 240.dp)
                    Spacer(Modifier.height(24.dp))
                    Text(labelFor(orbState), style = MaterialTheme.typography.titleMedium, color = colorForState(orbState))
                    Spacer(Modifier.height(8.dp))
                    // Microphone activity indicator
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (micGranted) Icons.Filled.Mic else Icons.Outlined.MicOff,
                            contentDescription = if (micGranted) "Microphone active" else "Microphone off",
                            tint = if (orbState == OrbState.LISTENING) NexCyan else NexOnSurfaceMuted,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            when {
                                !micGranted -> "Microphone permission needed"
                                orbState == OrbState.LISTENING -> "Listening"
                                sessionActive -> "Voice session active"
                                else -> "Microphone ready"
                            },
                            style = MaterialTheme.typography.labelSmall, color = NexOnSurfaceMuted,
                        )
                    }

                    if (lastError != null) {
                        Spacer(Modifier.height(12.dp))
                        Text(lastError!!, style = MaterialTheme.typography.bodyMedium, color = NexError)
                    }
                }

                // Transcript + controls
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (inputText.isNotBlank() || outputText.isNotBlank()) {
                        Transcript("You", inputText)
                        if (outputText.isNotBlank()) Transcript("NEX", outputText)
                        Spacer(Modifier.height(16.dp))
                    }

                    if (!hasApiKey) {
                        Text("Add a Gemini API key in Settings to start.", style = MaterialTheme.typography.labelSmall, color = NexOnSurfaceMuted)
                        Spacer(Modifier.height(8.dp))
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        // Emergency stop
                        OutlinedButton(
                            onClick = { viewModel.emergencyStop() },
                            enabled = sessionActive,
                            shape = CircleShape,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = NexError),
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Emergency stop", modifier = Modifier.size(22.dp))
                        }

                        // Mic toggle
                        Button(
                            onClick = {
                                if (!micGranted) onRequestMicPermission()
                                else viewModel.toggleSession()
                            },
                            shape = CircleShape,
                            modifier = Modifier.size(72.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (sessionActive) NexPurple else NexCyan,
                                contentColor = Color.Black,
                            ),
                        ) {
                            Icon(
                                imageVector = if (sessionActive) Icons.Filled.Stop else Icons.Filled.Mic,
                                contentDescription = if (sessionActive) "Stop voice" else "Start voice",
                                modifier = Modifier.size(30.dp),
                            )
                        }

                        // Settings
                        OutlinedButton(onClick = { showSettings = true }, shape = CircleShape) {
                            Icon(Icons.Filled.Settings, contentDescription = "Settings", modifier = Modifier.size(22.dp))
                        }
                    }
                }
            }
        }
    }

    if (showSettings) {
        SettingsDialog(
            hasApiKey = hasApiKey,
            onSave = { viewModel.setApiKey(it); showSettings = false },
            onClear = { viewModel.clearApiKey() },
            onDismiss = { showSettings = false },
        )
    }
}

@Composable
private fun StatusDot(color: Color) {
    Box(Modifier.size(8.dp).clip(CircleShape).background(color))
}

@Composable
private fun Transcript(who: String, text: String) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f), RoundedCornerShape(12.dp))
            .padding(12.dp),
    ) {
        Text(who, style = MaterialTheme.typography.labelSmall, color = NexCyan)
        Spacer(Modifier.width(8.dp))
        Text(text.takeLast(160), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun SettingsDialog(
    hasApiKey: Boolean,
    onSave: (String) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    var key by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Gemini API key") },
        text = {
            Column {
                Text(
                    "Stored encrypted on this device. Never committed to source control. " +
                        "For production, use a secure backend with ephemeral tokens.",
                    style = MaterialTheme.typography.bodyMedium, color = NexOnSurfaceMuted,
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = key, onValueChange = { key = it },
                    label = { Text("Paste your Gemini API key") },
                    singleLine = true, visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (hasApiKey) {
                    Spacer(Modifier.height(8.dp))
                    Text("A key is currently saved.", style = MaterialTheme.typography.labelSmall, color = NexOnSurfaceMuted)
                }
            }
        },
        confirmButton = { Button(onClick = { if (key.isNotBlank()) onSave(key) }, enabled = key.isNotBlank()) { Text("Save") } },
        dismissButton = {
            Row {
                if (hasApiKey) OutlinedButton(onClick = { onClear(); onDismiss() }) { Text("Clear") }
                OutlinedButton(onClick = onDismiss) { Text("Close") }
            }
        },
    )
}

private fun labelFor(state: OrbState): String = when (state) {
    OrbState.IDLE -> "IDLE"
    OrbState.LISTENING -> "LISTENING"
    OrbState.THINKING -> "THINKING"
    OrbState.EXECUTING -> "EXECUTING"
    OrbState.SPEAKING -> "SPEAKING"
    OrbState.INTERRUPTED -> "INTERRUPTED"
    OrbState.ERROR -> "ERROR"
    OrbState.OFFLINE -> "OFFLINE"
}

private fun colorForState(state: OrbState): Color = when (state) {
    OrbState.ERROR -> NexError
    OrbState.OFFLINE -> NexOffline
    OrbState.THINKING, OrbState.INTERRUPTED -> NexPurple
    else -> NexCyan
}
