package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val preferredLanguage: String = "auto",
    val personalityTone: String = "warm",
    val memoryEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatSession(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "New Conversation",
    val lastMessagePreview: String = "",
    val messageCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val sessionId: String = "",
    val role: String = "user",
    val content: String = "",
    val inputSource: String = "text",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AssistantMemory(
    @DocumentId val id: String = "",
    val userId: String = "",
    val category: String = "preference",
    val key: String = "",
    val value: String = "",
    val approved: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AutomationRoutine(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val description: String = "",
    val triggerType: String = "manual",
    val triggerValue: String = "",
    val actions: List<String> = emptyList(),
    val requiredPermissions: List<String> = emptyList(),
    val enabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AssistantNote(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val body: String = "",
    val source: String = "text",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AssistantReminder(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val dueTimeText: String = "",
    val completed: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VoiceCommandLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val transcript: String = "",
    val intent: String = "",
    val actionResult: String = "",
    val succeeded: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null
)

enum class OrbState(val label: String) {
    IDLE("Ready"),
    LISTENING("Listening"),
    THINKING("Thinking"),
    SPEAKING("Speaking"),
    ERROR("Attention")
}

enum class AssistantLanguage(val code: String, val displayName: String, val localeTag: String) {
    AUTO("auto", "Auto (EN / HI / NE)", "en-US"),
    ENGLISH("en", "English", "en-US"),
    HINDI("hi", "हिन्दी (Hindi)", "hi-IN"),
    NEPALI("ne", "नेपाली (Nepali)", "ne-NP");

    companion object {
        fun fromCode(code: String): AssistantLanguage =
            entries.firstOrNull { it.code == code } ?: AUTO
    }
}

enum class PersonalityTone(val key: String, val displayName: String, val description: String) {
    WARM("warm", "Warm & Gentle", "Polite, caring, supportive, sweet voice"),
    CONCISE("concise", "Crisp & Focused", "Direct, brief, calm responses"),
    PLAYFUL("playful", "Cheerful", "Lighthearted, encouraging, friendly"),
    FORMAL("formal", "Respectful Formal", "Ultra-polite professional phrasing");

    companion object {
        fun fromKey(key: String): PersonalityTone =
            entries.firstOrNull { it.key == key } ?: WARM
    }
}

data class VirgoPreferences(
    val preferredLanguage: String = "auto",
    val personalityTone: String = "warm",
    val speechRate: Float = 0.98f,
    val speechPitch: Float = 1.12f,
    val selectedVoiceName: String = "",
    val wakeWordEnabled: Boolean = false,
    val backgroundListeningEnabled: Boolean = false,
    val memoryEnabled: Boolean = true,
    val themeAccent: String = "cyan_violet",
    val weatherCity: String = "Kathmandu"
)

data class AppEntry(
    val label: String,
    val packageName: String
)

data class WeatherSnapshot(
    val city: String,
    val temperatureC: Double,
    val condition: String,
    val humidityPercent: Int,
    val windKmh: Double,
    val isDay: Boolean
)

data class DeviceTelemetry(
    val batteryPercent: Int = 0,
    val charging: Boolean = false,
    val batteryTempC: Float = 0f,
    val storageUsedGb: Float = 0f,
    val storageTotalGb: Float = 0f,
    val flashlightAvailable: Boolean = false,
    val flashlightOn: Boolean = false,
    val deviceModel: String = "",
    val androidVersion: String = ""
)

data class IncomingNotification(
    val key: String,
    val packageName: String,
    val appLabel: String,
    val sender: String,
    val message: String,
    val timestampMs: Long,
    val canDirectReply: Boolean
)

data class SocialDraft(
    val captions: List<String> = emptyList(),
    val description: String = "",
    val hashtags: List<String> = emptyList()
)

data class SmartReplyResult(
    val replies: List<String> = emptyList(),
    val translation: String = ""
)

sealed interface StreamState<out T> {
    data object Loading : StreamState<Nothing>
    data class Success<T>(val data: T) : StreamState<T>
    data class Error(val message: String) : StreamState<Nothing>
}

data class PermissionStatusSnapshot(
    val recordAudioGranted: Boolean = false,
    val postNotificationsGranted: Boolean = false,
    val notificationListenerEnabled: Boolean = false,
    val deviceAdminEnabled: Boolean = false
)
