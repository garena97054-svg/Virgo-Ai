package com.example.data.service

import android.util.Log
import com.example.data.model.AssistantLanguage
import com.example.data.model.AssistantMemory
import com.example.data.model.ChatMessage
import com.example.data.model.PersonalityTone
import com.example.data.model.SmartReplyResult
import com.example.data.model.SocialDraft
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "GeminiAiService"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
)

class GeminiAiService {

    private val smartReplySchema = Schema.obj(
        properties = mapOf(
            "replies" to Schema.array(
                items = Schema.string(),
                description = "Three polite, natural suggested replies matching the requested language."
            ),
            "translation" to Schema.string(
                description = "Accurate translation of the incoming message into the target language."
            )
        )
    )

    private val socialDraftSchema = Schema.obj(
        properties = mapOf(
            "captions" to Schema.array(
                items = Schema.string(),
                description = "Three engaging caption options tailored to the target platform."
            ),
            "description" to Schema.string(
                description = "A concise, friendly video description."
            ),
            "hashtags" to Schema.array(
                items = Schema.string(),
                description = "Up to 10 relevant hashtags starting with #."
            )
        )
    )

    private fun buildTextModel(modelName: String, level: ThinkingLevel, systemPrompt: String): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content { text(systemPrompt) }
        )

    private fun buildStructuredModel(
        modelName: String,
        level: ThinkingLevel,
        schema: Schema
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = schema
            maxOutputTokens = 4096
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        }
    )

    private val primaryReplyModel by lazy {
        buildStructuredModel(PRIMARY_MODEL, ThinkingLevel.LOW, smartReplySchema)
    }

    private val fallbackReplyModel by lazy {
        buildStructuredModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, smartReplySchema)
    }

    private val primarySocialModel by lazy {
        buildStructuredModel(PRIMARY_MODEL, ThinkingLevel.LOW, socialDraftSchema)
    }

    private val fallbackSocialModel by lazy {
        buildStructuredModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, socialDraftSchema)
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private fun buildSystemPrompt(
        languageCode: String,
        toneKey: String,
        memories: List<AssistantMemory>,
        memoryEnabled: Boolean
    ): String {
        val tone = PersonalityTone.fromKey(toneKey)
        val lang = AssistantLanguage.fromCode(languageCode)
        val memoryBlock = if (memoryEnabled && memories.any { it.approved }) {
            val lines = memories.filter { it.approved }.take(20)
                .joinToString("\n") { "- ${it.key}: ${it.value}" }
            "\nUser-approved memories to respect naturally (never creepily repeat them):\n$lines\n"
        } else {
            ""
        }
        val langRule = when (lang) {
            AssistantLanguage.HINDI -> "Respond naturally in polite Hindi (Devanagari script) unless the user clearly writes in another language."
            AssistantLanguage.NEPALI -> "Respond naturally in polite Nepali (Devanagari script) unless the user clearly writes in another language."
            AssistantLanguage.ENGLISH -> "Respond in warm, clear English unless the user explicitly asks for another language."
            AssistantLanguage.AUTO -> "Detect the user's language (English, Hindi, or Nepali — including Romanized Hindi/Nepali) and reply naturally in the matching language and script."
        }
        return """
            You are VIRGO AI ("Your World, Your Voice, Your Assistant."), a personal Android AI assistant.
            Personality: ${tone.displayName} — polite, caring, supportive, gentle, respectful, and warm.
            Never pretend to be a real human; if asked, gently clarify that you are an AI assistant.
            Language guidance: $langRule
            Keep answers helpful, well-structured, and easy to read aloud or scan on a phone screen.
            Use light Markdown formatting (bold, bullets, code blocks when helpful).
            $memoryBlock
        """.trimIndent()
    }

    suspend fun sendChatStream(
        history: List<ChatMessage>,
        userMessage: String,
        languageCode: String,
        toneKey: String,
        memories: List<AssistantMemory>,
        memoryEnabled: Boolean,
        onChunk: (String) -> Unit
    ): String {
        val sysPrompt = buildSystemPrompt(languageCode, toneKey, memories, memoryEnabled)
        val primary = buildTextModel(PRIMARY_MODEL, ThinkingLevel.LOW, sysPrompt)
        val fallback = buildTextModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, sysPrompt)
        val chatHistory: List<Content> = history.takeLast(20).map { msg ->
            content(role = if (msg.role == "model") "model" else "user") {
                text(msg.content)
            }
        }
        return runWithFallback(primary, fallback) { model ->
            val chat = model.startChat(history = chatHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(userMessage).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onChunk(buffer.toString())
                }
            }
            buffer.toString()
        }
    }

    suspend fun generateQuickUtilityStream(
        instruction: String,
        languageCode: String,
        toneKey: String,
        onChunk: (String) -> Unit
    ): String {
        val sysPrompt = buildSystemPrompt(languageCode, toneKey, emptyList(), false)
        val primary = buildTextModel(PRIMARY_MODEL, ThinkingLevel.LOW, sysPrompt)
        val fallback = buildTextModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, sysPrompt)
        return runWithFallback(primary, fallback) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(instruction).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onChunk(buffer.toString())
                }
            }
            buffer.toString()
        }
    }

    suspend fun generateSmartReplies(
        appName: String,
        sender: String,
        incomingMessage: String,
        targetLanguageLabel: String,
        toneLabel: String
    ): SmartReplyResult {
        val prompt = """
            Incoming notification from "$sender" on $appName:
            "$incomingMessage"

            1. Translate the message accurately into $targetLanguageLabel.
            2. Generate 3 short, polite, natural reply options in $targetLanguageLabel with a "$toneLabel" tone.
            Return JSON matching the schema.
        """.trimIndent()
        val raw = runWithFallback(primaryReplyModel, fallbackReplyModel) { model ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { buf.append(it.text.orEmpty()) }
            buf.toString()
        }
        if (raw.isBlank()) throw IllegalStateException("Empty smart reply response.")
        val json = JSONObject(raw)
        val repliesArr = json.optJSONArray("replies")
        val replies = buildList {
            if (repliesArr != null) {
                for (i in 0 until repliesArr.length()) {
                    val s = repliesArr.optString(i).trim()
                    if (s.isNotEmpty()) add(s)
                }
            }
        }
        return SmartReplyResult(
            replies = replies,
            translation = json.optString("translation").trim()
        )
    }

    suspend fun generateSocialDraft(
        videoTopic: String,
        platform: String,
        languageLabel: String
    ): SocialDraft {
        val prompt = """
            Create social media upload metadata for a $platform video in $languageLabel.
            Video topic / notes: "$videoTopic"

            Provide:
            - 3 engaging, authentic caption options
            - 1 concise video description ready to paste
            - 8 relevant hashtags starting with #
            Return JSON matching the schema.
        """.trimIndent()
        val raw = runWithFallback(primarySocialModel, fallbackSocialModel) { model ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { buf.append(it.text.orEmpty()) }
            buf.toString()
        }
        if (raw.isBlank()) throw IllegalStateException("Empty social draft response.")
        val json = JSONObject(raw)
        val capsArr = json.optJSONArray("captions")
        val tagsArr = json.optJSONArray("hashtags")
        val captions = buildList {
            if (capsArr != null) {
                for (i in 0 until capsArr.length()) {
                    val s = capsArr.optString(i).trim()
                    if (s.isNotEmpty()) add(s)
                }
            }
        }
        val hashtags = buildList {
            if (tagsArr != null) {
                for (i in 0 until tagsArr.length()) {
                    val s = tagsArr.optString(i).trim()
                    if (s.isNotEmpty()) add(if (s.startsWith("#")) s else "#$s")
                }
            }
        }
        return SocialDraft(
            captions = captions,
            description = json.optString("description").trim(),
            hashtags = hashtags
        )
    }
}
