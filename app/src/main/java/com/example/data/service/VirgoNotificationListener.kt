package com.example.data.service

import android.app.Notification
import android.app.RemoteInput
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.data.model.IncomingNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private data class ReplyHandle(
    val action: Notification.Action,
    val remoteInput: RemoteInput
)

class VirgoNotificationListener : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return
        if (pkg !in MESSAGING_PACKAGES) return

        val extras = sbn.notification?.extras ?: return
        val sender = (extras.getCharSequence(Notification.EXTRA_TITLE)
            ?: extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE))?.toString()?.trim().orEmpty()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString()?.trim().orEmpty()

        if (text.isEmpty() || text.equals("Checking for new messages", ignoreCase = true)) return

        val replyHandle = findReplyHandle(sbn.notification)
        if (replyHandle != null) {
            replyHandles[sbn.key] = replyHandle
        }

        val appLabel = resolveAppLabel(pkg)
        val item = IncomingNotification(
            key = sbn.key,
            packageName = pkg,
            appLabel = appLabel,
            sender = sender.ifBlank { appLabel },
            message = text.take(800),
            timestampMs = sbn.postTime,
            canDirectReply = replyHandle != null
        )
        val updated = (_notifications.value.filterNot { it.key == sbn.key } + item)
            .sortedByDescending { it.timestampMs }
            .take(25)
        _notifications.value = updated
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null) return
        replyHandles.remove(sbn.key)
        _notifications.value = _notifications.value.filterNot { it.key == sbn.key }
    }

    private fun resolveAppLabel(pkg: String): String = try {
        val info = packageManager.getApplicationInfo(pkg, PackageManager.GET_META_DATA)
        packageManager.getApplicationLabel(info).toString()
    } catch (_: Exception) {
        KNOWN_LABELS[pkg] ?: pkg
    }

    private fun findReplyHandle(notification: Notification): ReplyHandle? {
        val actions = notification.actions ?: return null
        for (action in actions) {
            val inputs = action.remoteInputs ?: continue
            val input = inputs.firstOrNull { it.allowFreeFormInput } ?: continue
            return ReplyHandle(action, input)
        }
        return null
    }

    companion object {
        private val MESSAGING_PACKAGES = setOf(
            "com.whatsapp",
            "com.whatsapp.w4b",
            "com.instagram.android",
            "org.telegram.messenger",
            "com.facebook.orca",
            "com.google.android.apps.messaging",
            "com.android.mms",
            "com.viber.voip",
            "com.discord"
        )

        private val KNOWN_LABELS = mapOf(
            "com.whatsapp" to "WhatsApp",
            "com.whatsapp.w4b" to "WhatsApp Business",
            "com.instagram.android" to "Instagram",
            "org.telegram.messenger" to "Telegram",
            "com.facebook.orca" to "Messenger",
            "com.google.android.apps.messaging" to "Messages",
            "com.android.mms" to "SMS",
            "com.viber.voip" to "Viber",
            "com.discord" to "Discord"
        )

        private val _notifications = MutableStateFlow<List<IncomingNotification>>(emptyList())
        val notifications: StateFlow<List<IncomingNotification>> = _notifications.asStateFlow()

        private val replyHandles = mutableMapOf<String, ReplyHandle>()

        fun sendConfirmedReply(context: android.content.Context, notificationKey: String, replyText: String): Result<String> {
            val handle = replyHandles[notificationKey]
                ?: return Result.failure(IllegalStateException("This notification no longer supports direct reply."))
            return try {
                val intent = Intent()
                val bundle = Bundle().apply {
                    putCharSequence(handle.remoteInput.resultKey, replyText)
                }
                RemoteInput.addResultsToIntent(arrayOf(handle.remoteInput), intent, bundle)
                handle.action.actionIntent.send(context, 0, intent)
                Result.success("Reply sent after your confirmation.")
            } catch (e: Exception) {
                Result.failure(IllegalStateException(e.localizedMessage ?: "Could not send direct reply."))
            }
        }

        fun dismiss(key: String) {
            replyHandles.remove(key)
            _notifications.value = _notifications.value.filterNot { it.key == key }
        }
    }
}
