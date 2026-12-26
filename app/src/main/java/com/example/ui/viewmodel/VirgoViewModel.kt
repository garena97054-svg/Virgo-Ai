package com.example.ui.viewmodel

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AppEntry
import com.example.data.model.AssistantLanguage
import com.example.data.model.AssistantMemory
import com.example.data.model.AssistantNote
import com.example.data.model.AssistantReminder
import com.example.data.model.AutomationRoutine
import com.example.data.model.ChatMessage
import com.example.data.model.ChatSession
import com.example.data.model.DeviceTelemetry
import com.example.data.model.IncomingNotification
import com.example.data.model.OrbState
import com.example.data.model.PermissionStatusSnapshot
import com.example.data.model.PersonalityTone
import com.example.data.model.SmartReplyResult
import com.example.data.model.SocialDraft
import com.example.data.model.StreamState
import com.example.data.model.VirgoPreferences
import com.example.data.model.VoiceCommandLog
import com.example.data.model.WeatherSnapshot
import com.example.data.repository.SettingsRepository
import com.example.data.repository.VirgoRepository
import com.example.data.service.DeviceAutomationService
import com.example.data.service.GeminiAiService
import com.example.data.service.PermissionManager
import com.example.data.service.VirgoNotificationListener
import com.example.data.service.VirgoWakeWordService
import com.example.data.service.VoiceOption
import com.example.data.service.VoiceService
import com.example.data.service.WeatherService
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "VirgoViewModel"
private const val STOP_TIMEOUT_MS = 5000L

@OptIn(ExperimentalCoroutinesApi::class)
class VirgoViewModel(
    private val appContext: Context,
    private val repository: VirgoRepository,
    private val settingsRepository: SettingsRepository,
    private val aiService: GeminiAiService,
    private val voiceService: VoiceService,
    val automationService: DeviceAutomationService,
    private val weatherService: WeatherService,
    val currentUserId: String,
    val userDisplayName: String
) : ViewModel() {

    private val _toastMessage = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastMessage: SharedFlow<String> = _toastMessage.asSharedFlow()

    val preferences: StateFlow<VirgoPreferences> = settingsRepository.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), VirgoPreferences())

    private fun <T> Flow<List<T>>.toStreamState(label: String): StateFlow<StreamState<List<T>>> =
        map<List<T>, StreamState<List<T>>> { StreamState.Success(it) }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                val root = fsError ?: error
                Log.w(TAG, "Error observing $label", root)
                emit(StreamState.Error(root.message ?: "Failed to load $label"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), StreamState.Loading)

    val chatSessions: StateFlow<StreamState<List<ChatSession>>> =
        repository.observeChatSessions(currentUserId).toStreamState("chat sessions")

    private val _activeSessionId = MutableStateFlow<String?>(null)
    val activeSessionId: StateFlow<String?> = _activeSessionId.asStateFlow()

    val activeMessages: StateFlow<StreamState<List<ChatMessage>>> = _activeSessionId
        .flatMapLatest { sid ->
            if (sid.isNullOrBlank()) flowOf(emptyList())
            else repository.observeMessages(currentUserId, sid)
        }
        .toStreamState("messages")

    val memories: StateFlow<StreamState<List<AssistantMemory>>> =
        repository.observeMemories(currentUserId).toStreamState("memories")

    val routines: StateFlow<StreamState<List<AutomationRoutine>>> =
        repository.observeRoutines(currentUserId).toStreamState("routines")

    val notes: StateFlow<StreamState<List<AssistantNote>>> =
        repository.observeNotes(currentUserId).toStreamState("notes")

    val reminders: StateFlow<StreamState<List<AssistantReminder>>> =
        repository.observeReminders(currentUserId).toStreamState("reminders")

    val voiceCommands: StateFlow<StreamState<List<VoiceCommandLog>>> =
        repository.observeVoiceCommands(currentUserId).toStreamState("voice commands")

    // AI streaming state
    private val _isThinking = MutableStateFlow(false)
    val isThinking: StateFlow<Boolean> = _isThinking.asStateFlow()

    private val _streamingReply = MutableStateFlow("")
    val streamingReply: StateFlow<String> = _streamingReply.asStateFlow()

    private val _lastAssistantMessage = MutableStateFlow(
        "Hello ${userDisplayName.substringBefore(' ').ifBlank { "there" }}, I'm VIRGO AI. How can I help you today?"
    )
    val lastAssistantMessage: StateFlow<String> = _lastAssistantMessage.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    // Voice & Orb
    val isListening: StateFlow<Boolean> = voiceService.isListening
    val isSpeaking: StateFlow<Boolean> = voiceService.isSpeaking
    val rmsLevel: StateFlow<Float> = voiceService.rmsLevel
    val partialTranscript: StateFlow<String> = voiceService.partialTranscript
    val availableVoices: StateFlow<List<VoiceOption>> = voiceService.availableVoices
    val wakeWordRunning: StateFlow<Boolean> = VirgoWakeWordService.running

    val orbState: StateFlow<OrbState> = combine(
        isListening, isThinking, isSpeaking, _lastError
    ) { listening, thinking, speaking, error ->
        when {
            listening -> OrbState.LISTENING
            thinking -> OrbState.THINKING
            speaking -> OrbState.SPEAKING
            error != null -> OrbState.ERROR
            else -> OrbState.IDLE
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), OrbState.IDLE)

    // Device & environment
    private val _telemetry = MutableStateFlow(automationService.getTelemetry())
    val telemetry: StateFlow<DeviceTelemetry> = _telemetry.asStateFlow()

    private val _permissions = MutableStateFlow(PermissionManager.snapshot(appContext))
    val permissions: StateFlow<PermissionStatusSnapshot> = _permissions.asStateFlow()

    private val _weather = MutableStateFlow<WeatherSnapshot?>(null)
    val weather: StateFlow<WeatherSnapshot?> = _weather.asStateFlow()

    private val _weatherError = MutableStateFlow<String?>(null)
    val weatherError: StateFlow<String?> = _weatherError.asStateFlow()

    private val _installedApps = MutableStateFlow<List<AppEntry>>(emptyList())
    val installedApps: StateFlow<List<AppEntry>> = _installedApps.asStateFlow()

    val incomingNotifications: StateFlow<List<IncomingNotification>> = VirgoNotificationListener.notifications

    // Smart Message Reply State
    private val _smartReplyLoading = MutableStateFlow(false)
    val smartReplyLoading: StateFlow<Boolean> = _smartReplyLoading.asStateFlow()

    private val _smartReplyResult = MutableStateFlow<SmartReplyResult?>(null)
    val smartReplyResult: StateFlow<SmartReplyResult?> = _smartReplyResult.asStateFlow()

    // Social Assistant State
    private val _socialLoading = MutableStateFlow(false)
    val socialLoading: StateFlow<Boolean> = _socialLoading.asStateFlow()

    private val _socialDraft = MutableStateFlow<SocialDraft?>(null)
    val socialDraft: StateFlow<SocialDraft?> = _socialDraft.asStateFlow()

    // Toolkit AI output state
    private val _utilityLoading = MutableStateFlow(false)
    val utilityLoading: StateFlow<Boolean> = _utilityLoading.asStateFlow()

    private val _utilityOutput = MutableStateFlow("")
    val utilityOutput: StateFlow<String> = _utilityOutput.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(
                uid = currentUserId,
                displayName = userDisplayName,
                preferredLanguage = preferences.value.preferredLanguage,
                personalityTone = preferences.value.personalityTone,
                memoryEnabled = preferences.value.memoryEnabled
            )
            refreshDeviceStatus()
            loadInstalledApps()
            refreshWeather(preferences.value.weatherCity)
        }
        viewModelScope.launch {
            automationService.flashlightOn.collect { on ->
                _telemetry.value = _telemetry.value.copy(flashlightOn = on)
            }
        }
        viewModelScope.launch {
            chatSessions.collect { state ->
                if (state is StreamState.Success && _activeSessionId.value == null && state.data.isNotEmpty()) {
                    _activeSessionId.value = state.data.first().id
                }
            }
        }
    }

    private fun emitToast(msg: String) {
        _toastMessage.tryEmit(msg)
    }

    fun refreshDeviceStatus() {
        _telemetry.value = automationService.getTelemetry()
        _permissions.value = PermissionManager.snapshot(appContext)
    }

    fun loadInstalledApps() {
        viewModelScope.launch {
            _installedApps.value = automationService.getInstalledApps()
        }
    }

    fun refreshWeather(city: String = preferences.value.weatherCity) {
        viewModelScope.launch {
            _weatherError.value = null
            weatherService.fetchWeather(city)
                .onSuccess { _weather.value = it }
                .onFailure { _weatherError.value = it.localizedMessage ?: "Weather unavailable" }
        }
    }

    // region Voice & Commands
    fun startVoiceCapture(onTranscriptRouted: (String) -> Unit = {}) {
        _lastError.value = null
        val prefs = preferences.value
        voiceService.startListening(
            languageCode = prefs.preferredLanguage,
            onResult = { spoken ->
                onTranscriptRouted(spoken)
                handleUserPrompt(spoken, inputSource = "voice", speakReply = true)
            },
            onError = { err ->
                _lastError.value = err
                emitToast(err)
            }
        )
    }

    fun dictateIntoCallback(onResult: (String) -> Unit) {
        voiceService.startListening(
            languageCode = preferences.value.preferredLanguage,
            onResult = onResult,
            onError = { emitToast(it) }
        )
    }

    fun stopVoice() {
        voiceService.stopListening()
        voiceService.stopSpeaking()
    }

    fun speakText(text: String) {
        val prefs = preferences.value
        voiceService.speak(
            text = text,
            languageCode = prefs.preferredLanguage,
            rate = prefs.speechRate,
            pitch = prefs.speechPitch,
            preferredVoiceName = prefs.selectedVoiceName
        )
    }

    fun handleUserPrompt(
        rawText: String,
        inputSource: String = "text",
        speakReply: Boolean = false
    ) {
        val prompt = rawText.trim()
        if (prompt.isEmpty()) return
        _lastError.value = null

        // 1. Try local offline device automation commands first
        val cmd = automationService.tryHandleOfflineCommand(prompt)
        if (cmd.handled) {
            _lastAssistantMessage.value = cmd.message
            refreshDeviceStatus()
            if (speakReply) speakText(cmd.message)
            emitToast(cmd.message)
            viewModelScope.launch {
                repository.logVoiceCommand(currentUserId, prompt, cmd.intent, cmd.message, cmd.succeeded)
            }
            return
        }

        // 2. Otherwise route to Gemini AI with streaming + memory context
        viewModelScope.launch {
            if (inputSource == "voice") {
                repository.logVoiceCommand(currentUserId, prompt, "AI_QUERY", "Sent to Gemini AI", true)
            }
            sendChatMessage(prompt, inputSource, speakReply)
        }
    }
    // endregion

    // region Chat Management
    fun selectSession(sessionId: String) {
        _activeSessionId.value = sessionId
    }

    fun createNewSession() {
        viewModelScope.launch {
            repository.createChatSession(currentUserId, "New Conversation")
                .onSuccess { newId ->
                    _activeSessionId.value = newId
                    emitToast("Started a new conversation.")
                }
                .onFailure { emitToast(it.localizedMessage ?: "Couldn't create session.") }
        }
    }

    fun deleteSession(sessionId: String) {
        viewModelScope.launch {
            repository.deleteChatSession(currentUserId, sessionId)
                .onSuccess {
                    if (_activeSessionId.value == sessionId) {
                        _activeSessionId.value = null
                    }
                    emitToast("Conversation deleted.")
                }
                .onFailure { emitToast(it.localizedMessage ?: "Delete failed.") }
        }
    }

    fun clearActiveSession() {
        val sid = _activeSessionId.value ?: return
        viewModelScope.launch {
            repository.clearSessionMessages(currentUserId, sid)
                .onSuccess { emitToast("Conversation cleared.") }
                .onFailure { emitToast(it.localizedMessage ?: "Could not clear chat.") }
        }
    }

    fun editMessage(messageId: String, newContent: String) {
        val sid = _activeSessionId.value ?: return
        viewModelScope.launch {
            repository.editChatMessage(currentUserId, sid, messageId, newContent)
                .onSuccess { emitToast("Message updated.") }
                .onFailure { emitToast(it.localizedMessage ?: "Update failed.") }
        }
    }

    fun regenerateLastReply() {
        val msgs = (activeMessages.value as? StreamState.Success)?.data.orEmpty()
        val lastUser = msgs.lastOrNull { it.role == "user" } ?: run {
            emitToast("Send a message first to regenerate a reply.")
            return
        }
        sendChatMessage(lastUser.content, inputSource = "text", speakReply = false)
    }

    fun sendChatMessage(
        text: String,
        inputSource: String = "text",
        speakReply: Boolean = false
    ) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            _lastError.value = null
            _isThinking.value = true
            _streamingReply.value = ""
            try {
                val sid = _activeSessionId.value ?: run {
                    val created = repository.createChatSession(currentUserId, clean.take(44))
                    created.getOrThrow().also { _activeSessionId.value = it }
                }
                val currentMsgs = (activeMessages.value as? StreamState.Success)?.data.orEmpty()
                val sessions = (chatSessions.value as? StreamState.Success)?.data.orEmpty()
                val count = sessions.firstOrNull { it.id == sid }?.messageCount ?: currentMsgs.size.toLong()

                repository.addChatMessage(
                    uid = currentUserId,
                    sessionId = sid,
                    role = "user",
                    content = clean,
                    inputSource = inputSource,
                    currentCount = count,
                    updateTitleIfFirst = currentMsgs.isEmpty()
                )

                val memList = (memories.value as? StreamState.Success)?.data.orEmpty()
                val prefs = preferences.value
                val fullReply = aiService.sendChatStream(
                    history = currentMsgs,
                    userMessage = clean,
                    languageCode = prefs.preferredLanguage,
                    toneKey = prefs.personalityTone,
                    memories = memList,
                    memoryEnabled = prefs.memoryEnabled,
                    onChunk = { partial ->
                        _streamingReply.value = partial
                    }
                )
                if (fullReply.isBlank()) {
                    throw IllegalStateException("VIRGO received an empty response from Gemini.")
                }
                repository.addChatMessage(
                    uid = currentUserId,
                    sessionId = sid,
                    role = "model",
                    content = fullReply,
                    inputSource = "text",
                    currentCount = count + 1L
                )
                _lastAssistantMessage.value = fullReply.take(260)
                if (speakReply) speakText(fullReply)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI chat timed out", e)
                val msg = "Response timed out. Please check your connection and try again."
                _lastError.value = msg
                emitToast(msg)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI chat failed", e)
                val msg = e.localizedMessage ?: "Couldn't reach Gemini AI right now."
                _lastError.value = msg
                emitToast(msg)
            } finally {
                _isThinking.value = false
                _streamingReply.value = ""
            }
        }
    }
    // endregion

    // region Device Quick Actions
    fun runQuickAction(actionId: String) {
        val result = automationService.executeActionId(actionId)
        refreshDeviceStatus()
        result
            .onSuccess { msg ->
                _lastAssistantMessage.value = msg
                emitToast(msg)
                viewModelScope.launch {
                    repository.logVoiceCommand(currentUserId, actionId, actionId, msg, true)
                }
            }
            .onFailure { err ->
                val msg = err.localizedMessage ?: "Action failed."
                _lastError.value = msg
                emitToast(msg)
                viewModelScope.launch {
                    repository.logVoiceCommand(currentUserId, actionId, actionId, msg, false)
                }
            }
    }

    fun launchInstalledApp(app: AppEntry) {
        automationService.launchPackage(app.packageName, app.label)
            .onSuccess { emitToast(it) }
            .onFailure { emitToast(it.localizedMessage ?: "Could not launch app.") }
    }

    fun openAlarmShortcut(hour: Int = 7, minute: Int = 0) {
        automationService.setAlarm(hour, minute)
            .onSuccess { emitToast(it) }
            .onFailure { emitToast(it.localizedMessage ?: "Alarm app unavailable.") }
    }

    fun openQrScanner() {
        automationService.openQrScanner()
            .onSuccess { emitToast(it) }
            .onFailure { emitToast(it.localizedMessage ?: "No scanner found.") }
    }

    fun sendMediaControl(keyCode: Int, label: String) {
        automationService.sendMediaKey(keyCode, label)
            .onSuccess { emitToast(it) }
            .onFailure { emitToast(it.localizedMessage ?: "Media control unavailable.") }
    }
    // endregion

    // region Message Assistant & Social Media Assistant
    fun generateSmartReplies(
        appName: String,
        sender: String,
        message: String,
        targetLanguageLabel: String
    ) {
        if (message.isBlank()) {
            emitToast("Enter or select a message first.")
            return
        }
        viewModelScope.launch {
            _smartReplyLoading.value = true
            _smartReplyResult.value = null
            try {
                val tone = PersonalityTone.fromKey(preferences.value.personalityTone).displayName
                val result = aiService.generateSmartReplies(
                    appName, sender.ifBlank { "Sender" }, message, targetLanguageLabel, tone
                )
                _smartReplyResult.value = result
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Smart reply failed", e)
                emitToast(e.localizedMessage ?: "Could not generate replies.")
            } finally {
                _smartReplyLoading.value = false
            }
        }
    }

    fun sendConfirmedNotificationReply(notificationKey: String, replyText: String) {
        VirgoNotificationListener.sendConfirmedReply(appContext, notificationKey, replyText)
            .onSuccess { emitToast(it) }
            .onFailure { emitToast(it.localizedMessage ?: "Could not send reply.") }
    }

    fun dismissNotification(key: String) {
        VirgoNotificationListener.dismiss(key)
    }

    fun generateSocialDraft(videoTopic: String, platform: String, languageLabel: String) {
        if (videoTopic.isBlank()) {
            emitToast("Describe your video topic first.")
            return
        }
        viewModelScope.launch {
            _socialLoading.value = true
            _socialDraft.value = null
            try {
                val result = aiService.generateSocialDraft(videoTopic, platform, languageLabel)
                _socialDraft.value = result
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Social draft failed", e)
                emitToast(e.localizedMessage ?: "Could not generate captions.")
            } finally {
                _socialLoading.value = false
            }
        }
    }

    fun shareVideo(uri: Uri, captionText: String, platform: String) {
        val pkg = when (platform) {
            "YouTube" -> "com.google.android.youtube"
            "Instagram" -> "com.instagram.android"
            else -> null
        }
        automationService.shareVideoToApp(uri, captionText, pkg)
            .onSuccess { emitToast(it) }
            .onFailure { emitToast(it.localizedMessage ?: "Could not open share sheet.") }
    }
    // endregion

    // region AI Toolkit (Translator, Writer, Summarizer, Study Helper)
    fun runAiUtility(instruction: String) {
        if (instruction.isBlank()) {
            emitToast("Please enter text first.")
            return
        }
        viewModelScope.launch {
            _utilityLoading.value = true
            _utilityOutput.value = ""
            try {
                val prefs = preferences.value
                aiService.generateQuickUtilityStream(
                    instruction = instruction,
                    languageCode = prefs.preferredLanguage,
                    toneKey = prefs.personalityTone,
                    onChunk = { _utilityOutput.value = it }
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI utility failed", e)
                emitToast(e.localizedMessage ?: "AI request failed.")
            } finally {
                _utilityLoading.value = false
            }
        }
    }
    // endregion

    // region Memories, Routines, Notes, Reminders
    fun saveMemory(id: String?, category: String, key: String, value: String, approved: Boolean = true) {
        viewModelScope.launch {
            repository.upsertMemory(currentUserId, id, category, key, value, approved)
                .onSuccess { emitToast("Memory saved.") }
                .onFailure { emitToast(it.localizedMessage ?: "Could not save memory.") }
        }
    }

    fun deleteMemory(id: String) {
        viewModelScope.launch {
            repository.deleteMemory(currentUserId, id)
                .onSuccess { emitToast("Memory deleted.") }
                .onFailure { emitToast(it.localizedMessage ?: "Could not delete memory.") }
        }
    }

    fun saveRoutine(
        id: String?,
        name: String,
        description: String,
        triggerType: String,
        triggerValue: String,
        actions: List<String>,
        requiredPermissions: List<String>,
        enabled: Boolean = true
    ) {
        viewModelScope.launch {
            repository.saveRoutine(currentUserId, id, name, description, triggerType, triggerValue, actions, requiredPermissions, enabled)
                .onSuccess { emitToast("Routine saved.") }
                .onFailure { emitToast(it.localizedMessage ?: "Could not save routine.") }
        }
    }

    fun toggleRoutine(id: String, enabled: Boolean) {
        viewModelScope.launch {
            repository.toggleRoutine(currentUserId, id, enabled)
                .onFailure { emitToast(it.localizedMessage ?: "Could not update routine.") }
        }
    }

    fun runRoutine(routine: AutomationRoutine) {
        if (routine.actions.isEmpty()) {
            emitToast("${routine.name} has no device actions configured.")
            return
        }
        val outcomes = routine.actions.map { act ->
            automationService.executeActionId(act).fold(
                onSuccess = { it },
                onFailure = { it.localizedMessage ?: "Skipped $act" }
            )
        }
        refreshDeviceStatus()
        emitToast("${routine.name}: ${outcomes.joinToString(" • ")}")
    }

    fun deleteRoutine(id: String) {
        viewModelScope.launch {
            repository.deleteRoutine(currentUserId, id)
                .onSuccess { emitToast("Routine removed.") }
        }
    }

    fun saveNote(id: String?, title: String, body: String, source: String = "text") {
        viewModelScope.launch {
            repository.saveNote(currentUserId, id, title, body, source)
                .onSuccess { emitToast("Note saved.") }
                .onFailure { emitToast(it.localizedMessage ?: "Could not save note.") }
        }
    }

    fun deleteNote(id: String) {
        viewModelScope.launch {
            repository.deleteNote(currentUserId, id)
                .onSuccess { emitToast("Note deleted.") }
        }
    }

    fun addReminder(title: String, dueTimeText: String) {
        viewModelScope.launch {
            repository.addReminder(currentUserId, title, dueTimeText)
                .onSuccess { emitToast("Reminder added.") }
                .onFailure { emitToast(it.localizedMessage ?: "Could not add reminder.") }
        }
    }

    fun toggleReminder(id: String, completed: Boolean) {
        viewModelScope.launch {
            repository.toggleReminder(currentUserId, id, completed)
        }
    }

    fun deleteReminder(id: String) {
        viewModelScope.launch {
            repository.deleteReminder(currentUserId, id)
        }
    }

    fun deleteVoiceCommand(id: String) {
        viewModelScope.launch {
            repository.deleteVoiceCommand(currentUserId, id)
        }
    }
    // endregion

    // region Settings & Wake Word Service
    fun setLanguage(code: String) {
        viewModelScope.launch {
            settingsRepository.updateLanguage(code)
            val p = preferences.value
            repository.updateUserProfilePreferences(currentUserId, code, p.personalityTone, p.memoryEnabled)
        }
    }

    fun setPersonality(toneKey: String) {
        viewModelScope.launch {
            settingsRepository.updatePersonalityTone(toneKey)
            val p = preferences.value
            repository.updateUserProfilePreferences(currentUserId, p.preferredLanguage, toneKey, p.memoryEnabled)
        }
    }

    fun setSpeechRate(rate: Float) = viewModelScope.launch { settingsRepository.updateSpeechRate(rate) }
    fun setSpeechPitch(pitch: Float) = viewModelScope.launch { settingsRepository.updateSpeechPitch(pitch) }
    fun setSelectedVoice(name: String) = viewModelScope.launch { settingsRepository.updateSelectedVoice(name) }
    fun setThemeAccent(accent: String) = viewModelScope.launch { settingsRepository.updateThemeAccent(accent) }
    fun setMemoryEnabled(enabled: Boolean) = viewModelScope.launch {
        settingsRepository.updateMemoryEnabled(enabled)
        val p = preferences.value
        repository.updateUserProfilePreferences(currentUserId, p.preferredLanguage, p.personalityTone, enabled)
    }
    fun setWeatherCity(city: String) = viewModelScope.launch {
        settingsRepository.updateWeatherCity(city)
        refreshWeather(city)
    }

    fun setWakeWordEnabled(enabled: Boolean) {
        viewModelScope.launch {
            if (enabled && !PermissionManager.isRecordAudioGranted(appContext)) {
                emitToast("Grant Microphone permission before enabling Hey Virgo.")
                return@launch
            }
            settingsRepository.updateWakeWordEnabled(enabled)
            settingsRepository.updateBackgroundListening(enabled)
            try {
                val intent = Intent(appContext, VirgoWakeWordService::class.java)
                if (enabled) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        appContext.startForegroundService(intent)
                    } else {
                        appContext.startService(intent)
                    }
                    emitToast("Wake-word listening started with persistent notification.")
                } else {
                    appContext.stopService(intent)
                    emitToast("Wake-word listening turned off.")
                }
            } catch (e: Exception) {
                emitToast(e.localizedMessage ?: "Could not toggle wake-word service.")
            }
        }
    }

    fun previewVoice() {
        val lang = AssistantLanguage.fromCode(preferences.value.preferredLanguage)
        val sample = when (lang) {
            AssistantLanguage.HINDI -> "नमस्ते, मैं विर्गो एआई हूँ। आज मैं आपकी क्या मदद करूँ?"
            AssistantLanguage.NEPALI -> "नमस्ते, म भिर्गो एआई हुँ। आज म तपाईंलाई कसरी सहयोग गरूँ?"
            else -> "Hello! I'm Virgo AI, your warm and supportive personal assistant. How can I help you today?"
        }
        speakText(sample)
    }
    // endregion

    override fun onCleared() {
        voiceService.release()
        automationService.release()
        super.onCleared()
    }
}
