package com.example.data.service

import android.Manifest
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.example.data.model.PermissionStatusSnapshot

object PermissionManager {

    fun isRecordAudioGranted(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    fun isPostNotificationsGranted(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

    fun isNotificationListenerEnabled(context: Context): Boolean {
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners"
        ) ?: return false
        val flat = ComponentName(context, VirgoNotificationListener::class.java).flattenToString()
        return enabled.split(":").any { it.equals(flat, ignoreCase = true) }
    }

    fun isDeviceAdminEnabled(context: Context): Boolean {
        val dpm = context.getSystemService(DevicePolicyManager::class.java) ?: return false
        val admin = ComponentName(context, VirgoDeviceAdminReceiver::class.java)
        return dpm.isAdminActive(admin)
    }

    fun snapshot(context: Context): PermissionStatusSnapshot = PermissionStatusSnapshot(
        recordAudioGranted = isRecordAudioGranted(context),
        postNotificationsGranted = isPostNotificationsGranted(context),
        notificationListenerEnabled = isNotificationListenerEnabled(context),
        deviceAdminEnabled = isDeviceAdminEnabled(context)
    )
}
