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
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.StreamState
import com.example.ui.components.GlassCard
import com.example.ui.components.MarkdownText
import com.example.ui.theme.CoolSilver
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.ErrorCoral
import com.example.ui.viewmodel.VirgoViewModel
import com.example.util.MathAndUnitUtils

@Composable
fun ToolsScreen(
    viewModel: VirgoViewModel,
    onRequestMicPermissionAndDictate: ((String) -> Unit) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("AI Studio", "Notes & Tasks", "Calc & QR")

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
        ) {
            Text(
                text = "Smart Tools",
                style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
            )
            TabRow(selectedTabIndex = selectedTab) {
                tabs.forEachIndexed { idx, label ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    )
                }
            }
            when (selectedTab) {
                0 -> AiStudioTab(viewModel)
                1 -> NotesAndRemindersTab(viewModel, onRequestMicPermissionAndDictate)
                else -> CalculatorUnitsQrTab(viewModel)
            }
        }
    }
}

@Composable
private fun AiStudioTab(viewModel: VirgoViewModel) {
    val loading by viewModel.utilityLoading.collectAsStateWithLifecycle()
    val output by viewModel.utilityOutput.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current

    var mode by remember { mutableStateOf("Translate") }
    var targetLang by remember { mutableStateOf("Nepali") }
    var prompt by remember { mutableStateOf("") }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("AI Translator, Writer & Study Helper", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Translate", "Summarize", "Write", "Study").forEach { m ->
                        FilterChip(selected = mode == m, onClick = { mode = m }, label = { Text(m) })
                    }
                }
                if (mode == "Translate") {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("English", "Hindi", "Nepali").forEach { l ->
                            FilterChip(selected = targetLang == l, onClick = { targetLang = l }, label = { Text(l) })
                        }
                    }
                }
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    label = {
                        Text(
                            when (mode) {
                                "Translate" -> "Text to translate to $targetLang"
                                "Summarize" -> "Paste text to summarize"
                                "Write" -> "What would you like me to draft?"
                                else -> "Ask a study question or topic"
                            }
                        )
                    },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        val instruction = when (mode) {
                            "Translate" -> "Translate the following naturally into $targetLang:\n$prompt"
                            "Summarize" -> "Summarize the following clearly in bullet points:\n$prompt"
                            "Write" -> "Write a polite, polished draft for:\n$prompt"
                            else -> "Explain this clearly as a supportive study tutor with examples:\n$prompt"
                        }
                        viewModel.runAiUtility(instruction)
                    },
                    enabled = !loading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("run_ai_utility_button")
                ) {
                    if (loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Run $mode")
                    }
                }
            }
        }

        if (output.isNotBlank()) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Result", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        Row {
                            IconButton(onClick = { clipboard.setText(AnnotatedString(output)) }) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy result", tint = CoolSilver)
                            }
                            IconButton(onClick = { viewModel.speakText(output) }) {
                                Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = "Read aloud", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                    MarkdownText(markdown = output)
                }
            }
        }
    }
}

@Composable
private fun NotesAndRemindersTab(
    viewModel: VirgoViewModel,
    onRequestMicPermissionAndDictate: ((String) -> Unit) -> Unit
) {
    val notesState by viewModel.notes.collectAsStateWithLifecycle()
    val remindersState by viewModel.reminders.collectAsStateWithLifecycle()

    var noteTitle by remember { mutableStateOf("") }
    var noteBody by remember { mutableStateOf("") }
    var noteSource by remember { mutableStateOf("text") }
    var remTitle by remember { mutableStateOf("") }
    var remTime by remember { mutableStateOf("") }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Voice-to-Text Note", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(value = noteTitle, onValueChange = { noteTitle = it }, label = { Text("Note title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(value = noteBody, onValueChange = { noteBody = it }, label = { Text("Write or dictate note…") }, minLines = 2, maxLines = 5, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        onRequestMicPermissionAndDictate { spoken ->
                            noteSource = "voice"
                            noteBody = if (noteBody.isBlank()) spoken else "$noteBody $spoken"
                        }
                    }) {
                        Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Dictate")
                    }
                    Button(
                        onClick = {
                            if (noteTitle.isNotBlank() || noteBody.isNotBlank()) {
                                viewModel.saveNote(null, noteTitle, noteBody, noteSource)
                                noteTitle = ""; noteBody = ""; noteSource = "text"
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Save Note") }
                }
            }
        }

        val notes = (notesState as? StreamState.Success)?.data.orEmpty()
        items(notes, key = { "note_${it.id}" }) { note ->
            GlassCard(cornerRadius = 16.dp, modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(note.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    IconButton(onClick = { viewModel.speakText("${note.title}. ${note.body}") }) {
                        Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = "Read note aloud", tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(onClick = { viewModel.deleteNote(note.id) }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete note", tint = CoolSilver)
                    }
                }
                if (note.body.isNotBlank()) {
                    Text(note.body, style = MaterialTheme.typography.bodyMedium, color = CoolSilver)
                }
            }
        }

        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Quick Reminder", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = remTitle, onValueChange = { remTitle = it }, label = { Text("Remind me to…") }, singleLine = true, modifier = Modifier.weight(1.4f))
                    OutlinedTextField(value = remTime, onValueChange = { remTime = it }, label = { Text("When") }, singleLine = true, modifier = Modifier.weight(0.9f))
                }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        if (remTitle.isNotBlank()) {
                            viewModel.addReminder(remTitle, remTime)
                            remTitle = ""; remTime = ""
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Add Reminder") }
            }
        }

        val reminders = (remindersState as? StreamState.Success)?.data.orEmpty()
        items(reminders, key = { "rem_${it.id}" }) { rem ->
            GlassCard(cornerRadius = 16.dp, modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = rem.completed, onCheckedChange = { viewModel.toggleReminder(rem.id, it) })
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            rem.title,
                            style = MaterialTheme.typography.titleMedium,
                            textDecoration = if (rem.completed) TextDecoration.LineThrough else TextDecoration.None
                        )
                        if (rem.dueTimeText.isNotBlank()) {
                            Text(rem.dueTimeText, style = MaterialTheme.typography.labelSmall, color = CoolSilver)
                        }
                    }
                    IconButton(onClick = { viewModel.deleteReminder(rem.id) }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete reminder", tint = CoolSilver)
                    }
                }
            }
        }
    }
}

@Composable
private fun CalculatorUnitsQrTab(viewModel: VirgoViewModel) {
    var expr by remember { mutableStateOf("") }
    var calcResult by remember { mutableStateOf("") }
    var calcErr by remember { mutableStateOf<String?>(null) }

    var unitCategory by remember { mutableStateOf(MathAndUnitUtils.UnitCategory.LENGTH) }
    var fromUnit by remember { mutableStateOf("km") }
    var toUnit by remember { mutableStateOf("mi") }
    var unitInput by remember { mutableStateOf("10") }

    val converted = remember(unitInput, unitCategory, fromUnit, toUnit) {
        val v = unitInput.toDoubleOrNull() ?: 0.0
        MathAndUnitUtils.convert(v, unitCategory, fromUnit, toUnit)
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Calculate, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Calculator", style = MaterialTheme.typography.titleLarge)
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = expr,
                    onValueChange = { expr = it },
                    label = { Text("e.g. (125 * 4) + sqrt(81)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        MathAndUnitUtils.evaluateExpression(expr)
                            .onSuccess { calcResult = it; calcErr = null }
                            .onFailure { calcErr = it.message; calcResult = "" }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Calculate") }
                if (calcResult.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text("= $calcResult", style = MaterialTheme.typography.headlineMedium, color = EmeraldOnline)
                }
                if (calcErr != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(calcErr.orEmpty(), color = ErrorCoral, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Unit Converter", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MathAndUnitUtils.UnitCategory.entries.take(4).forEach { cat ->
                        FilterChip(
                            selected = unitCategory == cat,
                            onClick = {
                                unitCategory = cat
                                fromUnit = cat.units.first()
                                toUnit = cat.units.getOrElse(1) { cat.units.first() }
                            },
                            label = { Text(cat.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = unitInput,
                    onValueChange = { unitInput = it },
                    label = { Text("Value") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    unitCategory.units.take(4).forEach { u ->
                        FilterChip(selected = fromUnit == u, onClick = { fromUnit = u }, label = { Text("From $u") })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    unitCategory.units.take(4).forEach { u ->
                        FilterChip(selected = toUnit == u, onClick = { toUnit = u }, label = { Text("To $u") })
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "$unitInput $fromUnit = $converted $toUnit",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("QR Code Scanner", style = MaterialTheme.typography.titleLarge)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Launches your device's built-in Xiaomi/MIUI Scanner or Camera QR reader (zero extra camera permission required).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = CoolSilver
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { viewModel.openQrScanner() },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Open QR Scanner") }
            }
        }
    }
}
