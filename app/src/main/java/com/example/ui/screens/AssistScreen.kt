package com.example.ui.screens

import android.net.Uri
import android.provider.Settings
import android.view.KeyEvent
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.IncomingNotification
import com.example.ui.components.GlassCard
import com.example.ui.theme.AmberNotice
import com.example.ui.theme.CoolSilver
import com.example.ui.theme.EmeraldOnline
import com.example.ui.viewmodel.VirgoViewModel

@Composable
fun AssistScreen(viewModel: VirgoViewModel) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Messages", "Social Video", "Apps & Controls")

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
        ) {
            Text(
                text = "Smart Assist",
                style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
            )
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f)
            ) {
                tabs.forEachIndexed { idx, title ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.testTag("assist_tab_$idx")
                    )
                }
            }
            when (selectedTab) {
                0 -> MessageAssistantTab(viewModel)
                1 -> SocialVideoAssistantTab(viewModel)
                else -> AppsAndControlsTab(viewModel)
            }
        }
    }
}

@Composable
private fun MessageAssistantTab(viewModel: VirgoViewModel) {
    val notifications by viewModel.incomingNotifications.collectAsStateWithLifecycle()
    val perms by viewModel.permissions.collectAsStateWithLifecycle()
    val replyLoading by viewModel.smartReplyLoading.collectAsStateWithLifecycle()
    val replyResult by viewModel.smartReplyResult.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current

    var selectedNotif by remember { mutableStateOf<IncomingNotification?>(null) }
    var manualMessage by remember { mutableStateOf("") }
    var targetLang by remember { mutableStateOf("English") }
    var draftReply by remember { mutableStateOf("") }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!perms.notificationListenerEnabled) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Rounded.Notifications, contentDescription = null, tint = AmberNotice)
                        Text("Notification Access Needed", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Grant Notification Access so VIRGO can read supported incoming messages and draft polite replies. Replies are never sent without your confirmation.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = CoolSilver
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = { viewModel.automationService.openNotificationListenerSettings() },
                        modifier = Modifier.testTag("enable_notif_listener_btn")
                    ) {
                        Text("Enable Notification Access")
                    }
                }
            }
        }

        if (notifications.isNotEmpty()) {
            item { Text("Live Notifications", style = MaterialTheme.typography.titleLarge) }
            items(notifications, key = { it.key }) { notif ->
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${notif.appLabel} • ${notif.sender}",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        TextButton(onClick = { viewModel.dismissNotification(notif.key) }) {
                            Text("Hide")
                        }
                    }
                    Text(notif.message, style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            selectedNotif = notif
                            manualMessage = notif.message
                            viewModel.generateSmartReplies(notif.appLabel, notif.sender, notif.message, targetLang)
                        }) {
                            Icon(Icons.AutoMirrored.Rounded.Reply, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Suggest Reply")
                        }
                    }
                }
            }
        }

        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("AI Reply & Translator", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = manualMessage,
                    onValueChange = { manualMessage = it },
                    label = { Text("Paste or select an incoming message") },
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("English", "Hindi", "Nepali").forEach { lang ->
                        FilterChip(
                            selected = targetLang == lang,
                            onClick = { targetLang = lang },
                            label = { Text(lang) }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        viewModel.generateSmartReplies(
                            selectedNotif?.appLabel ?: "Message",
                            selectedNotif?.sender ?: "Friend",
                            manualMessage,
                            targetLang
                        )
                    },
                    enabled = !replyLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("generate_replies_button")
                ) {
                    if (replyLoading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Translate & Draft Polite Replies")
                    }
                }

                if (replyResult != null) {
                    Spacer(Modifier.height(12.dp))
                    Text("Translation ($targetLang)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Text(replyResult!!.translation, style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(10.dp))
                    Text("Tap a reply to review:", style = MaterialTheme.typography.labelLarge, color = CoolSilver)
                    replyResult!!.replies.forEach { option ->
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = { draftReply = option },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(option, modifier = Modifier.weight(1f))
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Use reply", modifier = Modifier.size(16.dp))
                        }
                    }
                }

                if (draftReply.isNotBlank()) {
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = draftReply,
                        onValueChange = { draftReply = it },
                        label = { Text("Review & confirm reply") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { clipboard.setText(AnnotatedString(draftReply)) }) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Copy")
                        }
                        val activeNotif = selectedNotif
                        if (activeNotif != null && activeNotif.canDirectReply) {
                            Button(onClick = {
                                viewModel.sendConfirmedNotificationReply(activeNotif.key, draftReply)
                            }) {
                                Text("Confirm & Send")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SocialVideoAssistantTab(viewModel: VirgoViewModel) {
    var selectedVideoUri by remember { mutableStateOf<Uri?>(null) }
    var videoTopic by remember { mutableStateOf("") }
    var platform by remember { mutableStateOf("YouTube") }
    var language by remember { mutableStateOf("English") }
    var finalCaption by remember { mutableStateOf("") }

    val loading by viewModel.socialLoading.collectAsStateWithLifecycle()
    val draft by viewModel.socialDraft.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current

    // Zero-permission Android Photo Picker for videos
    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) selectedVideoUri = uri
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Select & Preview Video", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Uses the zero-permission Android Photo Picker. VIRGO never bypasses logins or uploads without your confirmation.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = CoolSilver
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pick_video_button")
                ) {
                    Icon(Icons.Rounded.VideoLibrary, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (selectedVideoUri == null) "Choose Video from Gallery" else "Change Selected Video")
                }

                selectedVideoUri?.let { uri ->
                    Spacer(Modifier.height(10.dp))
                    AndroidView(
                        factory = { ctx ->
                            VideoView(ctx).apply {
                                val controller = MediaController(ctx)
                                controller.setAnchorView(this)
                                setMediaController(controller)
                                setVideoURI(uri)
                                seekTo(100)
                            }
                        },
                        update = { view ->
                            view.setVideoURI(uri)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(14.dp))
                    )
                }
            }
        }

        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Generate Captions & Hashtags", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("YouTube", "Instagram", "Other").forEach { p ->
                        FilterChip(selected = platform == p, onClick = { platform = p }, label = { Text(p) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("English", "Hindi", "Nepali").forEach { l ->
                        FilterChip(selected = language == l, onClick = { language = l }, label = { Text(l) })
                    }
                }
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = videoTopic,
                    onValueChange = { videoTopic = it },
                    label = { Text("What is your video about?") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { viewModel.generateSocialDraft(videoTopic, platform, language) },
                    enabled = !loading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("generate_social_btn")
                ) {
                    if (loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Generate Upload Info")
                    }
                }

                draft?.let { d ->
                    Spacer(Modifier.height(12.dp))
                    Text("Caption Ideas", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    d.captions.forEach { cap ->
                        TextButton(onClick = {
                            finalCaption = "$cap\n\n${d.description}\n\n${d.hashtags.joinToString(" ")}"
                        }) {
                            Text(cap, modifier = Modifier.fillMaxWidth())
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("Description", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Text(d.description, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(6.dp))
                    Text("Hashtags", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Text(d.hashtags.joinToString(" "), style = MaterialTheme.typography.bodyMedium, color = EmeraldOnline)

                    Spacer(Modifier.height(10.dp))
                    val uploadPack = finalCaption.ifBlank {
                        "${d.captions.firstOrNull().orEmpty()}\n\n${d.description}\n\n${d.hashtags.joinToString(" ")}"
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { clipboard.setText(AnnotatedString(uploadPack)) }) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Copy Pack")
                        }
                        if (selectedVideoUri != null) {
                            Button(onClick = { viewModel.shareVideo(selectedVideoUri!!, uploadPack, platform) }) {
                                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Share to $platform")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppsAndControlsTab(viewModel: VirgoViewModel) {
    val apps by viewModel.installedApps.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    val filtered = remember(apps, query) {
        if (query.isBlank()) apps else apps.filter { it.label.contains(query, ignoreCase = true) }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("System & Media Controls", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    IconButton(onClick = { viewModel.automationService.openSystemSetting(Settings.ACTION_WIFI_SETTINGS, "Wi-Fi") }) {
                        Icon(Icons.Rounded.Wifi, contentDescription = "Wi-Fi settings")
                    }
                    IconButton(onClick = { viewModel.automationService.openSystemSetting(Settings.ACTION_BLUETOOTH_SETTINGS, "Bluetooth") }) {
                        Icon(Icons.Rounded.Bluetooth, contentDescription = "Bluetooth settings")
                    }
                    IconButton(onClick = { viewModel.automationService.openSystemSetting(Settings.ACTION_LOCATION_SOURCE_SETTINGS, "Location") }) {
                        Icon(Icons.Rounded.LocationOn, contentDescription = "Location settings")
                    }
                    IconButton(onClick = { viewModel.automationService.openSystemSetting(Settings.ACTION_SOUND_SETTINGS, "Sound & Volume") }) {
                        Icon(Icons.Rounded.VolumeUp, contentDescription = "Volume settings")
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    IconButton(onClick = { viewModel.sendMediaControl(KeyEvent.KEYCODE_MEDIA_PREVIOUS, "Previous") }) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous track")
                    }
                    IconButton(onClick = { viewModel.sendMediaControl(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, "Play / Pause") }) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Play music")
                    }
                    IconButton(onClick = { viewModel.sendMediaControl(KeyEvent.KEYCODE_MEDIA_PAUSE, "Pause") }) {
                        Icon(Icons.Rounded.Pause, contentDescription = "Pause music")
                    }
                    IconButton(onClick = { viewModel.sendMediaControl(KeyEvent.KEYCODE_MEDIA_NEXT, "Next") }) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = "Next track")
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                placeholder = { Text("Search installed apps…") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }

        items(filtered.take(40), key = { it.packageName }) { app ->
            GlassCard(cornerRadius = 16.dp, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(app.label, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(app.packageName, style = MaterialTheme.typography.labelSmall, color = CoolSilver, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = { viewModel.launchInstalledApp(app) }) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Launch ${app.label}", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}
