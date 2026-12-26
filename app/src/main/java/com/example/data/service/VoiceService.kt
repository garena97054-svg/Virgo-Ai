package com.example.data.service

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.example.data.model.AssistantLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

data class VoiceOption(
    val name: String,
    val label: String,
    val localeTag: String
)

class VoiceService(context: Context) {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _rmsLevel = MutableStateFlow(0f)
    val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _availableVoices = MutableStateFlow<List<VoiceOption>>(emptyList())
    val availableVoices: StateFlow<List<VoiceOption>> = _availableVoices.asStateFlow()

    private val _speechAvailable = MutableStateFlow(SpeechRecognizer.isRecognitionAvailable(appContext))
    val speechAvailable: StateFlow<Boolean> = _speechAvailable.asStateFlow()

    init {
        initTts()
    }

    private fun initTts() {
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _isSpeaking.value = true
                    }

                    override fun onDone(utteranceId: String?) {
                        _isSpeaking.value = false
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _isSpeaking.value = false
                    }
                })
                refreshVoices()
                selectBestFemaleVoice("", "en-US")
            }
        }
    }

    private fun refreshVoices() {
        val voices = try {
            tts?.voices?.filter { !it.isNetworkConnectionRequired }
                ?.filter { v ->
                    val lang = v.locale.language.lowercase()
                    lang in setOf("en", "hi", "ne")
                }
                ?.sortedWith(compareBy({ it.locale.language }, { it.name }))
                ?.take(24)
                ?.map { v ->
                    val friendly = "${v.locale.displayLanguage} (${v.locale.country.ifBlank { v.locale.language }}) · ${v.name.substringAfterLast('-')}"
                    VoiceOption(v.name, friendly, v.locale.toLanguageTag())
                }.orEmpty()
        } catch (_: Exception) {
            emptyList()
        }
        _availableVoices.value = voices
    }

    private fun selectBestFemaleVoice(preferredVoiceName: String, localeTag: String) {
        val engine = tts ?: return
        val locale = Locale.forLanguageTag(localeTag)
        val res = engine.setLanguage(locale)
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            engine.setLanguage(Locale.US)
        }
        val voices = try { engine.voices.orEmpty() } catch (_: Exception) { emptySet() }
        val chosen: Voice? = if (preferredVoiceName.isNotBlank()) {
            voices.firstOrNull { it.name == preferredVoiceName }
        } else {
            val lang = locale.language.lowercase()
            voices.filter { it.locale.language.equals(lang, ignoreCase = true) }
                .firstOrNull { v ->
                    val n = v.name.lowercase()
                    "female" in n || "sfg" in n || "iob" in n || "tpc" in n || "hie" in n || "ned" in n
                }
                ?: voices.firstOrNull { it.locale.language.equals(lang, ignoreCase = true) }
        }
        if (chosen != null) {
            try { engine.voice = chosen } catch (_: Exception) {}
        }
    }

    fun speak(
        text: String,
        languageCode: String = "auto",
        rate: Float = 0.98f,
        pitch: Float = 1.12f,
        preferredVoiceName: String = ""
    ) {
        val clean = text
            .replace(Regex("```[\\s\\S]*?```"), " code snippet. ")
            .replace(Regex("[*_#`>~]+"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(1500)
        if (clean.isEmpty() || !ttsReady) return

        val resolvedTag = when {
            languageCode != "auto" -> AssistantLanguage.fromCode(languageCode).localeTag
            clean.any { it in '\u0900'..'\u097F' } -> "hi-IN"
            else -> "en-US"
        }

        mainHandler.post {
            try {
                selectBestFemaleVoice(preferredVoiceName, resolvedTag)
                tts?.setSpeechRate(rate.coerceIn(0.6f, 1.8f))
                tts?.setPitch(pitch.coerceIn(0.7f, 1.6f))
                val utteranceId = UUID.randomUUID().toString()
                tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
            } catch (_: Exception) {
                _isSpeaking.value = false
            }
        }
    }

    fun stopSpeaking() {
        mainHandler.post {
            try { tts?.stop() } catch (_: Exception) {}
            _isSpeaking.value = false
        }
    }

    fun startListening(
        languageCode: String,
        onResult: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        if (!PermissionManager.isRecordAudioGranted(appContext)) {
            onError("Microphone permission is needed for voice input.")
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            _speechAvailable.value = false
            onError("Speech recognition service is unavailable on this device.")
            return
        }
        stopSpeaking()
        mainHandler.post {
            try {
                speechRecognizer?.destroy()
                speechRecognizer = SpeechRecognizer.createSpeechRecognizer(appContext).apply {
                    setRecognitionListener(object : RecognitionListener {
                        override fun onReadyForSpeech(params: Bundle?) {
                            _isListening.value = true
                            _partialTranscript.value = ""
                        }

                        override fun onBeginningOfSpeech() {
                            _isListening.value = true
                        }

                        override fun onRmsChanged(rmsdB: Float) {
                            _rmsLevel.value = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                        }

                        override fun onBufferReceived(buffer: ByteArray?) {}

                        override fun onEndOfSpeech() {
                            _isListening.value = false
                            _rmsLevel.value = 0f
                        }

                        override fun onError(error: Int) {
                            _isListening.value = false
                            _rmsLevel.value = 0f
                            val msg = when (error) {
                                SpeechRecognizer.ERROR_AUDIO -> "Audio recording issue."
                                SpeechRecognizer.ERROR_CLIENT -> "Voice capture stopped."
                                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required."
                                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network needed for speech recognition."
                                SpeechRecognizer.ERROR_NO_MATCH -> "I didn't catch that. Please try speaking again."
                                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Voice service is busy. Try again in a moment."
                                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Listening timed out. Tap the mic to try again."
                                else -> "Voice recognition couldn't complete."
                            }
                            if (error != SpeechRecognizer.ERROR_CLIENT) {
                                onError(msg)
                            }
                        }

                        override fun onResults(results: Bundle?) {
                            _isListening.value = false
                            _rmsLevel.value = 0f
                            val text = results
                                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                ?.firstOrNull()
                                ?.trim()
                                .orEmpty()
                            _partialTranscript.value = ""
                            if (text.isNotEmpty()) onResult(text)
                            else onError("I didn't hear any words. Please try again.")
                        }

                        override fun onPartialResults(partialResults: Bundle?) {
                            val partial = partialResults
                                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                ?.firstOrNull()
                                ?.trim()
                                .orEmpty()
                            if (partial.isNotEmpty()) _partialTranscript.value = partial
                        }

                        override fun onEvent(eventType: Int, params: Bundle?) {}
                    })
                }

                val localeTag = when (AssistantLanguage.fromCode(languageCode)) {
                    AssistantLanguage.HINDI -> "hi-IN"
                    AssistantLanguage.NEPALI -> "ne-NP"
                    else -> Locale.getDefault().toLanguageTag()
                }
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                    putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
                }
                speechRecognizer?.startListening(intent)
            } catch (e: Exception) {
                _isListening.value = false
                onError(e.localizedMessage ?: "Failed to start voice recognition.")
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            try { speechRecognizer?.stopListening() } catch (_: Exception) {}
            _isListening.value = false
            _rmsLevel.value = 0f
        }
    }

    fun release() {
        mainHandler.post {
            try { speechRecognizer?.destroy() } catch (_: Exception) {}
            speechRecognizer = null
            try { tts?.shutdown() } catch (_: Exception) {}
            tts = null
            ttsReady = false
        }
    }
}
