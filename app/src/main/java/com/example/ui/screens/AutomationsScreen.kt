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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AssistantMemory
import com.example.data.model.StreamState
import com.example.ui.components.GlassCard
import com.example.ui.theme.CoolSilver
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.ErrorCoral
import com.example.ui.viewmodel.VirgoViewModel

@Composable
fun AutomationsScreen(viewModel: VirgoViewModel) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var showAddRoutine by remember { mutableStateOf(false) }
    var editingMemory by remember { mutableStateOf<AssistantMemory?>(null) }
    var showAddMemory by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
        ) {
            Text(
                text = "Automations & Memory",
                style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
            )
            TabRow(selectedTabIndex = selectedTab) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Routines") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("AI Memory") })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("History") })
            }
            when (selectedTab) {
                0 -> RoutinesTab(viewModel)
                1 -> MemoryTab(
                    viewModel = viewModel,
                    onEdit = { editingMemory = it; showAddMemory = true }
                )
                else -> CommandHistoryTab(viewModel)
            }
        }

        if (selectedTab == 0 || selectedTab == 1) {
            FloatingActionButton(
                onClick = {
                    if (selectedTab == 0) showAddRoutine = true
                    else { editingMemory = null; showAddMemory = true }
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(18.dp)
                    .testTag("automation_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = if (selectedTab == 0) "Create routine" else "Add memory")
            }
        }
    }

    if (showAddRoutine) {
        AddRoutineDialog(
            onDismiss = { showAddRoutine = false },
            onSave = { name, desc, triggerType, triggerVal, actions, perms ->
                viewModel.saveRoutine(null, name, desc, triggerType, triggerVal, actions, perms, true)
                showAddRoutine = false
            }
        )
    }

    if (showAddMemory) {
        MemoryEditorDialog(
            existing = editingMemory,
            onDismiss = { showAddMemory = false; editingMemory = null },
            onSave = { id, cat, key, value ->
                viewModel.saveMemory(id, cat, key, value, true)
                showAddMemory = false
                editingMemory = null
            }
        )
    }
}

@Composable
private fun RoutinesTab(viewModel: VirgoViewModel) {
    val state by viewModel.routines.collectAsStateWithLifecycle()

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Quick Preset Templates", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            viewModel.saveRoutine(
                                null, "Gaming Mode", "Launch Free Fire & Game Turbo",
                                "voice", "gaming mode",
                                listOf("OPEN_FREE_FIRE", "OPEN_GAME_BOOSTER"),
                                listOf("App launch intent")
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Gaming") }
                    OutlinedButton(
                        onClick = {
                            viewModel.saveRoutine(
                                null, "Night Mode", "Open Display settings & turn torch off",
                                "schedule", "10:30 PM",
                                listOf("FLASHLIGHT_OFF", "OPEN_DISPLAY"),
                                listOf("Flashlight", "Settings shortcut")
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Night") }
                    OutlinedButton(
                        onClick = {
                            viewModel.saveRoutine(
                                null, "Battery Saver", "Open battery optimization panel",
                                "manual", "tap",
                                listOf("FLASHLIGHT_OFF", "OPEN_BATTERY"),
                                listOf("Battery settings")
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Saver") }
                }
            }
        }

        when (val s = state) {
            is StreamState.Loading -> item { Text("Loading routines…", color = CoolSilver) }
            is StreamState.Error -> item { Text(s.message, color = ErrorCoral) }
            is StreamState.Success -> {
                if (s.data.isEmpty()) {
                    item {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text("No custom routines yet", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(4.dp))
                            Text("Tap a preset above or + to build your own Morning, Study, Gaming, or Night routine.", style = MaterialTheme.typography.bodyMedium, color = CoolSilver)
                        }
                    }
                } else {
                    items(s.data, key = { it.id }) { rt ->
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(rt.name, style = MaterialTheme.typography.titleLarge)
                                    Text("${rt.triggerType.uppercase()} • ${rt.triggerValue.ifBlank { "Manual" }}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                                Switch(checked = rt.enabled, onCheckedChange = { viewModel.toggleRoutine(rt.id, it) })
                            }
                            if (rt.description.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(rt.description, style = MaterialTheme.typography.bodyMedium, color = CoolSilver)
                            }
                            if (rt.requiredPermissions.isNotEmpty()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "Permissions: ${rt.requiredPermissions.joinToString(", ")}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldOnline
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { viewModel.runRoutine(rt) }, enabled = rt.enabled) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Run Now")
                                }
                                IconButton(onClick = { viewModel.deleteRoutine(rt.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete routine", tint = CoolSilver)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MemoryTab(
    viewModel: VirgoViewModel,
    onEdit: (AssistantMemory) -> Unit
) {
    val state by viewModel.memories.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Psychology, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text("AI Memory", style = MaterialTheme.typography.titleMedium)
                            Text("Only approved facts are used in chat", style = MaterialTheme.typography.labelSmall, color = CoolSilver)
                        }
                    }
                    Switch(checked = prefs.memoryEnabled, onCheckedChange = { viewModel.setMemoryEnabled(it) })
                }
            }
        }

        when (val s = state) {
            is StreamState.Loading -> item { Text("Loading memories…", color = CoolSilver) }
            is StreamState.Error -> item { Text(s.message, color = ErrorCoral) }
            is StreamState.Success -> {
                if (s.data.isEmpty()) {
                    item {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text("No memories stored yet", style = MaterialTheme.typography.titleMedium)
                            Text("Tap + to save preferences like your favorite language, study goal, or greeting style.", style = MaterialTheme.typography.bodyMedium, color = CoolSilver)
                        }
                    }
                } else {
                    items(s.data, key = { it.id }) { mem ->
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(mem.key, style = MaterialTheme.typography.titleMedium)
                                    Text(mem.category.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                                Row {
                                    IconButton(onClick = { onEdit(mem) }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Edit memory", tint = CoolSilver)
                                    }
                                    IconButton(onClick = { viewModel.deleteMemory(mem.id) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete memory", tint = CoolSilver)
                                    }
                                }
                            }
                            Text(mem.value, style = MaterialTheme.typography.bodyMedium, color = CoolSilver)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommandHistoryTab(viewModel: VirgoViewModel) {
    val state by viewModel.voiceCommands.collectAsStateWithLifecycle()
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        when (val s = state) {
            is StreamState.Loading -> item { Text("Loading history…", color = CoolSilver) }
            is StreamState.Error -> item { Text(s.message, color = ErrorCoral) }
            is StreamState.Success -> {
                if (s.data.isEmpty()) {
                    item { Text("Voice & quick command history will appear here.", color = CoolSilver) }
                } else {
                    items(s.data, key = { it.id }) { cmd ->
                        GlassCard(cornerRadius = 16.dp, modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(cmd.transcript, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text("${cmd.intent} • ${cmd.actionResult}", style = MaterialTheme.typography.labelSmall, color = if (cmd.succeeded) EmeraldOnline else ErrorCoral)
                                }
                                IconButton(onClick = { viewModel.deleteVoiceCommand(cmd.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete entry", tint = CoolSilver)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddRoutineDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, List<String>, List<String>) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var triggerType by remember { mutableStateOf("voice") }
    var triggerVal by remember { mutableStateOf("") }
    var selectedAction by remember { mutableStateOf("FLASHLIGHT_ON") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Routine") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Routine Name") }, singleLine = true)
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, singleLine = true)
                OutlinedTextField(value = triggerVal, onValueChange = { triggerVal = it }, label = { Text("Trigger phrase / time") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("voice", "schedule", "manual").forEach { t ->
                        FilterChip(selected = triggerType == t, onClick = { triggerType = t }, label = { Text(t) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("FLASHLIGHT_ON" to "Torch", "OPEN_YOUTUBE" to "YouTube", "OPEN_FREE_FIRE" to "Free Fire").forEach { (id, lbl) ->
                        FilterChip(selected = selectedAction == id, onClick = { selectedAction = id }, label = { Text(lbl) })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (name.isNotBlank()) {
                    onSave(name, desc, triggerType, triggerVal, listOf(selectedAction), listOf("Standard Android intent"))
                }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun MemoryEditorDialog(
    existing: AssistantMemory?,
    onDismiss: () -> Unit,
    onSave: (String?, String, String, String) -> Unit
) {
    var category by remember { mutableStateOf(existing?.category ?: "preference") }
    var key by remember { mutableStateOf(existing?.key ?: "") }
    var value by remember { mutableStateOf(existing?.value ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Memory" else "Edit Memory") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("preference", "language", "personal").forEach { c ->
                        FilterChip(selected = category == c, onClick = { category = c }, label = { Text(c) })
                    }
                }
                OutlinedTextField(value = key, onValueChange = { key = it }, label = { Text("Label (e.g. Favorite Greeting)") }, singleLine = true)
                OutlinedTextField(value = value, onValueChange = { value = it }, label = { Text("What should Virgo remember?") }, maxLines = 3)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (key.isNotBlank() && value.isNotBlank()) {
                    onSave(existing?.id, category, key, value)
                }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
