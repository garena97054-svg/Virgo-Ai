package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AssistantLanguage
import com.example.data.model.PersonalityTone
import com.example.ui.components.GlassCard
import com.example.ui.theme.AmberNotice
import com.example.ui.theme.CoolSilver
import com.example.ui.theme.EmeraldOnline
import com.example.ui.viewmodel.VirgoViewModel
import java.util.Locale

@Composable
fun SettingsScreen(
    viewModel: VirgoViewModel,
    onBack: () -> Unit,
    onRequestMicPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val perms by viewModel.permissions.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val voices by viewModel.availableVoices.collectAsStateWithLifecycle()
    val wakeRunning by viewModel.wakeWordRunning.collectAsStateWithLifecycle()

    var cityInput by remember(prefs.weatherCity) { mutableStateOf(prefs.weatherCity) }

    LaunchedEffect(Unit) {
        viewModel.refreshDeviceStatus()
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                    Column {
                        Text("Settings", style = MaterialTheme.typography.headlineLarge)
                        Text("Personalize voice, privacy, and Redmi optimization", style = MaterialTheme.typography.bodyMedium, color = CoolSilver)
                    }
                }
            }

            // Language & Personality
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Language & Personality", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(8.dp))
                    Text("Response Language", style = MaterialTheme.typography.labelLarge, color = CoolSilver)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                        AssistantLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = prefs.preferredLanguage == lang.code,
                                onClick = { viewModel.setLanguage(lang.code) },
                                label = { Text(lang.code.uppercase()) }
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("Assistant Personality", style = MaterialTheme.typography.labelLarge, color = CoolSilver)
                    PersonalityTone.entries.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            pair.forEach { tone ->
                                FilterChip(
                                    selected = prefs.personalityTone == tone.key,
                                    onClick = { viewModel.setPersonality(tone.key) },
                                    label = { Text(tone.displayName) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            // Voice Controls
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Voice & Speech Synthesis", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Speech Speed: ${String.format(Locale.US, "%.2fx", prefs.speechRate)}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Slider(
                        value = prefs.speechRate,
                        onValueChange = { viewModel.setSpeechRate(it) },
                        valueRange = 0.65f..1.65f
                    )
                    Text(
                        "Voice Pitch: ${String.format(Locale.US, "%.2f", prefs.speechPitch)}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Slider(
                        value = prefs.speechPitch,
                        onValueChange = { viewModel.setSpeechPitch(it) },
                        valueRange = 0.75f..1.50f
                    )
                    if (voices.isNotEmpty()) {
                        Text("Installed Voice (${voices.size} available)", style = MaterialTheme.typography.labelLarge, color = CoolSilver)
                        voices.take(4).forEach { v ->
                            FilterChip(
                                selected = prefs.selectedVoiceName == v.name,
                                onClick = { viewModel.setSelectedVoice(v.name) },
                                label = { Text(v.label) }
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(onClick = { viewModel.previewVoice() }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null)
                        Spacer(Modifier.padding(horizontal = 4.dp))
                        Text("Preview VIRGO Voice")
                    }
                }
            }

            // Wake Word & Privacy
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Wake Word & Privacy", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("\"Hey Virgo\" Background Listening", style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (wakeRunning) "Active with persistent notification."
                                else "Off by default. Uses periodic SpeechRecognizer bursts with a visible notification.",
                                style = MaterialTheme.typography.labelSmall,
                                color = CoolSilver
                            )
                        }
                        Switch(
                            checked = prefs.wakeWordEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled && !perms.recordAudioGranted) onRequestMicPermission()
                                viewModel.setWakeWordEnabled(enabled)
                            }
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("AI Memory", style = MaterialTheme.typography.titleMedium)
                            Text("Allow VIRGO to use your approved preferences", style = MaterialTheme.typography.labelSmall, color = CoolSilver)
                        }
                        Switch(checked = prefs.memoryEnabled, onCheckedChange = { viewModel.setMemoryEnabled(it) })
                    }
                }
            }

            // Theme Accent & Weather City
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Appearance & Weather", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("cyan_violet" to "Cyber Blue", "aurora_purple" to "Aurora", "emerald_pulse" to "Emerald").forEach { (id, lbl) ->
                            FilterChip(selected = prefs.themeAccent == id, onClick = { viewModel.setThemeAccent(id) }, label = { Text(lbl) })
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = cityInput,
                            onValueChange = { cityInput = it },
                            label = { Text("Weather City") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(onClick = { viewModel.setWeatherCity(cityInput) }) { Text("Set") }
                    }
                }
            }

            // Permissions Checklist
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Permissions & Authorizations", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(8.dp))
                    PermissionRow("Microphone", perms.recordAudioGranted, onRequestMicPermission)
                    PermissionRow("Notifications", perms.postNotificationsGranted, onRequestNotificationPermission)
                    PermissionRow("Notification Listener", perms.notificationListenerEnabled) {
                        viewModel.automationService.openNotificationListenerSettings()
                    }
                    PermissionRow("Device Admin (Screen Lock)", perms.deviceAdminEnabled) {
                        try { context.startActivity(viewModel.automationService.requestDeviceAdminIntent()) } catch (_: Exception) {}
                    }
                }
            }

            // Redmi / MIUI Battery Guidance
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.BatterySaver, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Redmi Note 11 Pro+ 5G Tips", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "On MIUI/HyperOS, background services may be paused aggressively. If you enable Hey Virgo listening, set Battery Saver to \"No restrictions\" for VIRGO AI. Voice tap-to-talk always uses minimal battery.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = CoolSilver
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { viewModel.automationService.openBatteryOptimizationSettings() },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Open Battery Optimization Settings") }
                }
            }

            // About & Sign Out
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("About VIRGO AI", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("Version 1.0 • ${telemetry.deviceModel} • ${telemetry.androidVersion}", style = MaterialTheme.typography.labelSmall, color = CoolSilver)
                    Text("Powered by Gemini via Firebase AI Logic (no client API keys stored). Voice runs locally through Android SpeechRecognizer & TextToSpeech.", style = MaterialTheme.typography.bodyMedium, color = CoolSilver)
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = onSignOut,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                        Spacer(Modifier.padding(horizontal = 4.dp))
                        Text("Sign Out (${viewModel.userDisplayName})")
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun PermissionRow(
    label: String,
    granted: Boolean,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(
                imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                contentDescription = null,
                tint = if (granted) EmeraldOnline else AmberNotice
            )
            Text(label, style = MaterialTheme.typography.bodyLarge)
        }
        TextButton(onClick = onAction) {
            Text(if (granted) "Manage" else "Allow")
        }
    }
}
