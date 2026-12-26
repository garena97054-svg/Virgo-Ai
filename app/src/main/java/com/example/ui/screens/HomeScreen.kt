package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.OrbState
import com.example.data.model.StreamState
import com.example.ui.components.GlassCard
import com.example.ui.components.StatusPill
import com.example.ui.components.VirgoOrb
import com.example.ui.theme.AmberNotice
import com.example.ui.theme.CoolSilver
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.GlassNavy
import com.example.ui.theme.HologramViolet
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.PlasmaBlue
import com.example.ui.viewmodel.VirgoViewModel
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class QuickActionItem(
    val label: String,
    val icon: ImageVector,
    val tag: String,
    val active: Boolean = false,
    val onClick: () -> Unit
)

@Composable
fun HomeScreen(
    viewModel: VirgoViewModel,
    onRequestMicPermissionAndListen: () -> Unit,
    onOpenChat: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val orbState by viewModel.orbState.collectAsStateWithLifecycle()
    val rmsLevel by viewModel.rmsLevel.collectAsStateWithLifecycle()
    val isListening by viewModel.isListening.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()
    val partial by viewModel.partialTranscript.collectAsStateWithLifecycle()
    val lastMsg by viewModel.lastAssistantMessage.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val weather by viewModel.weather.collectAsStateWithLifecycle()
    val weatherError by viewModel.weatherError.collectAsStateWithLifecycle()
    val commandsState by viewModel.voiceCommands.collectAsStateWithLifecycle()
    val wakeRunning by viewModel.wakeWordRunning.collectAsStateWithLifecycle()

    var quickInput by remember { mutableStateOf("") }
    var currentTime by remember { mutableStateOf(Date()) }

    LaunchedEffect(Unit) {
        viewModel.refreshDeviceStatus()
        while (true) {
            currentTime = Date()
            delay(15_000L)
        }
    }

    val timeStr = remember(currentTime) {
        SimpleDateFormat("h:mm a", Locale.getDefault()).format(currentTime)
    }
    val dateStr = remember(currentTime) {
        SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(currentTime)
    }

    val orbDotColor = when (orbState) {
        OrbState.LISTENING -> PlasmaBlue
        OrbState.THINKING -> AmberNotice
        OrbState.SPEAKING -> HologramViolet
        OrbState.ERROR -> ErrorCoral
        OrbState.IDLE -> EmeraldOnline
    }

    val quickActions = listOf(
        QuickActionItem(
            label = if (telemetry.flashlightOn) "Torch ON" else "Flashlight",
            icon = if (telemetry.flashlightOn) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff,
            tag = "quick_flashlight",
            active = telemetry.flashlightOn
        ) {
            viewModel.runQuickAction(if (telemetry.flashlightOn) "FLASHLIGHT_OFF" else "FLASHLIGHT_ON")
        },
        QuickActionItem("Camera", Icons.Rounded.CameraAlt, "quick_camera") {
            viewModel.runQuickAction("OPEN_CAMERA")
        },
        QuickActionItem("Free Fire", Icons.Rounded.SportsEsports, "quick_freefire") {
            viewModel.runQuickAction("OPEN_FREE_FIRE")
        },
        QuickActionItem("YouTube", Icons.Rounded.PlayArrow, "quick_youtube") {
            viewModel.runQuickAction("OPEN_YOUTUBE")
        },
        QuickActionItem("Game Turbo", Icons.Rounded.Speed, "quick_gameturbo") {
            viewModel.runQuickAction("OPEN_GAME_BOOSTER")
        },
        QuickActionItem("Lock Screen", Icons.Rounded.Lock, "quick_lock") {
            viewModel.runQuickAction("LOCK_SCREEN")
        },
        QuickActionItem("Alarm", Icons.Rounded.Alarm, "quick_alarm") {
            viewModel.openAlarmShortcut(7, 0)
        },
        QuickActionItem("Settings", Icons.Rounded.Settings, "quick_settings") {
            onOpenSettings()
        }
    )

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top Brand Bar
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "VIRGO AI",
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "$timeStr  •  $dateStr",
                            style = MaterialTheme.typography.labelMedium,
                            color = CoolSilver
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StatusPill(
                            text = if (wakeRunning) "Wake ON" else orbState.label,
                            dotColor = if (wakeRunning) PlasmaBlue else orbDotColor
                        )
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.testTag("home_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = "Open settings",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // Centerpiece Holographic Orb
            item {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    VirgoOrb(
                        state = orbState,
                        rmsLevel = rmsLevel,
                        size = 210.dp,
                        onClick = {
                            if (isListening || isSpeaking) viewModel.stopVoice()
                            else onRequestMicPermissionAndListen()
                        }
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (partial.isNotBlank()) "“$partial”" else lastMsg,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(horizontal = 12.dp)
                            .clickable { onOpenChat() }
                    )
                }
            }

            // Voice + Quick Chat Bar
            item {
                GlassCard(cornerRadius = 26.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = quickInput,
                            onValueChange = { quickInput = it },
                            placeholder = {
                                Text(
                                    "Ask Virgo or say a command…",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(18.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                                focusedContainerColor = MidnightSurface.copy(alpha = 0.7f),
                                unfocusedContainerColor = MidnightSurface.copy(alpha = 0.55f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("home_chat_input")
                        )
                        FilledIconButton(
                            onClick = {
                                if (quickInput.isNotBlank()) {
                                    val msg = quickInput
                                    quickInput = ""
                                    viewModel.handleUserPrompt(msg, inputSource = "text", speakReply = false)
                                    onOpenChat()
                                } else if (isListening || isSpeaking) {
                                    viewModel.stopVoice()
                                } else {
                                    onRequestMicPermissionAndListen()
                                }
                            },
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = if (isListening) ErrorCoral else MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .size(50.dp)
                                .testTag("home_mic_button")
                        ) {
                            Icon(
                                imageVector = when {
                                    quickInput.isNotBlank() -> Icons.AutoMirrored.Rounded.Send
                                    isListening || isSpeaking -> Icons.Rounded.Stop
                                    else -> Icons.Rounded.Mic
                                },
                                contentDescription = if (quickInput.isNotBlank()) "Send message" else "Speak to VIRGO AI"
                            )
                        }
                    }
                }
            }

            // Battery & Weather Telemetry Row
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    GlassCard(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (telemetry.charging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryStd,
                                contentDescription = "Battery",
                                tint = if (telemetry.batteryPercent > 20) EmeraldOnline else ErrorCoral,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = "${telemetry.batteryPercent}%",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (telemetry.charging) "Charging" else "${String.format(Locale.US, "%.1f", telemetry.batteryTempC)}°C • ${String.format(Locale.US, "%.0f", telemetry.storageUsedGb)}/${String.format(Locale.US, "%.0f", telemetry.storageTotalGb)} GB",
                            style = MaterialTheme.typography.labelSmall,
                            color = CoolSilver,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    GlassCard(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Cloud,
                                    contentDescription = "Weather",
                                    tint = PlasmaBlue,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = weather?.let { "${it.temperatureC.toInt()}°C" } ?: "--°",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            IconButton(onClick = { viewModel.refreshWeather() }) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Refresh weather",
                                    tint = CoolSilver,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Text(
                            text = weather?.let { "${it.city} · ${it.condition}" }
                                ?: weatherError ?: "Fetching weather…",
                            style = MaterialTheme.typography.labelSmall,
                            color = CoolSilver,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Quick Action Shortcuts Grid (2 rows x 4)
            item {
                Text(
                    text = "Quick Actions",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    quickActions.chunked(4).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rowItems.forEach { item ->
                                QuickActionTile(
                                    item = item,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            // Recent Voice & Command History
            item {
                Text(
                    text = "Recent Commands",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(8.dp))
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    when (val state = commandsState) {
                        is StreamState.Loading -> Text(
                            "Loading command history…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = CoolSilver
                        )
                        is StreamState.Error -> Text(
                            state.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = ErrorCoral
                        )
                        is StreamState.Success -> {
                            val recent = state.data.take(4)
                            if (recent.isEmpty()) {
                                Text(
                                    "Try saying “Hey Virgo, turn on flashlight” or “Open YouTube”.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = CoolSilver
                                )
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    recent.forEach { cmd ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = cmd.transcript,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = cmd.actionResult.ifBlank { cmd.intent },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = CoolSilver,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Spacer(Modifier.width(8.dp))
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(if (cmd.succeeded) EmeraldOnline else ErrorCoral)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun QuickActionTile(
    item: QuickActionItem,
    modifier: Modifier = Modifier
) {
    val bgBrush = if (item.active) {
        Brush.verticalGradient(
            listOf(
                MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                MaterialTheme.colorScheme.secondary.copy(alpha = 0.25f)
            )
        )
    } else {
        Brush.verticalGradient(
            listOf(
                GlassNavy.copy(alpha = 0.78f),
                MidnightSurface.copy(alpha = 0.72f)
            )
        )
    }
    Surface(
        modifier = modifier
            .height(78.dp)
            .testTag(item.tag),
        shape = RoundedCornerShape(18.dp),
        color = Color.Transparent,
        border = BorderStroke(
            width = 1.dp,
            color = if (item.active) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
        ),
        onClick = item.onClick
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(bgBrush)
                .padding(horizontal = 6.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = item.icon,
                contentDescription = item.label,
                tint = if (item.active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = item.label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}
