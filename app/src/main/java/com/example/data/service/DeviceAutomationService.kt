package com.example.data.service

import android.app.admin.DevicePolicyManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.StatFs
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.view.KeyEvent
import com.example.data.model.AppEntry
import com.example.data.model.DeviceTelemetry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class CommandExecution(
    val handled: Boolean,
    val intent: String,
    val message: String,
    val succeeded: Boolean = true
)

class DeviceAutomationService(context: Context) {

    private val appContext = context.applicationContext
    private val cameraManager = appContext.getSystemService(CameraManager::class.java)
    private var torchCameraId: String? = null

    private val _flashlightOn = MutableStateFlow(false)
    val flashlightOn: StateFlow<Boolean> = _flashlightOn.asStateFlow()

    private val _flashlightAvailable = MutableStateFlow(false)
    val flashlightAvailable: StateFlow<Boolean> = _flashlightAvailable.asStateFlow()

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId == torchCameraId) {
                _flashlightOn.value = enabled
            }
        }
    }

    init {
        try {
            val mgr = cameraManager
            if (mgr != null) {
                torchCameraId = mgr.cameraIdList.firstOrNull { id ->
                    val chars = mgr.getCameraCharacteristics(id)
                    chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                        chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
                } ?: mgr.cameraIdList.firstOrNull { id ->
                    mgr.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                }
                _flashlightAvailable.value = torchCameraId != null
                mgr.registerTorchCallback(torchCallback, Handler(Looper.getMainLooper()))
            }
        } catch (_: Exception) {
            _flashlightAvailable.value = false
        }
    }

    fun release() {
        try { cameraManager?.unregisterTorchCallback(torchCallback) } catch (_: Exception) {}
    }

    fun setFlashlight(enabled: Boolean): Result<String> {
        val id = torchCameraId
            ?: return Result.failure(IllegalStateException("Flashlight hardware is unavailable on this device."))
        return try {
            cameraManager?.setTorchMode(id, enabled)
            _flashlightOn.value = enabled
            Result.success(if (enabled) "Flashlight turned ON." else "Flashlight turned OFF.")
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Could not control flashlight: ${e.localizedMessage ?: "busy"}"))
        }
    }

    fun getInstalledApps(): List<AppEntry> {
        val pm = appContext.packageManager
        val intent = Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) }
        return try {
            pm.queryIntentActivities(intent, 0)
                .map { ri ->
                    AppEntry(
                        label = ri.loadLabel(pm).toString(),
                        packageName = ri.activityInfo.packageName
                    )
                }
                .distinctBy { it.packageName }
                .sortedBy { it.label.lowercase() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun launchPackage(packageName: String, displayName: String = packageName): Result<String> {
        val launchIntent = appContext.packageManager.getLaunchIntentForPackage(packageName)
            ?: return Result.failure(IllegalStateException("$displayName is not installed on this device."))
        return try {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            appContext.startActivity(launchIntent)
            Result.success("Opening $displayName.")
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Unable to launch $displayName."))
        }
    }

    fun launchAppByKeyword(keyword: String): Result<String> {
        val q = keyword.trim().lowercase()
        val known = mapOf(
            "youtube" to listOf("com.google.android.youtube"),
            "whatsapp" to listOf("com.whatsapp", "com.whatsapp.w4b"),
            "instagram" to listOf("com.instagram.android"),
            "free fire" to listOf("com.dts.freefiremax", "com.dts.freefireth"),
            "freefire" to listOf("com.dts.freefiremax", "com.dts.freefireth"),
            "telegram" to listOf("org.telegram.messenger"),
            "spotify" to listOf("com.spotify.music"),
            "chrome" to listOf("com.android.chrome")
        )
        known.entries.firstOrNull { q.contains(it.key) }?.let { entry ->
            for (pkg in entry.value) {
                if (appContext.packageManager.getLaunchIntentForPackage(pkg) != null) {
                    return launchPackage(pkg, entry.key.replaceFirstChar { it.uppercase() })
                }
            }
            if (entry.key == "youtube") {
                return openUrl("https://www.youtube.com", "YouTube")
            }
            return Result.failure(IllegalStateException("${entry.key.replaceFirstChar { it.uppercase() }} is not installed on this device."))
        }
        return when {
            "camera" in q -> launchAction(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), "Camera")
            "gallery" in q || "photo" in q -> launchAction(
                Intent(Intent.ACTION_VIEW).apply { type = "image/*" },
                "Gallery"
            )
            "browser" in q -> openUrl("https://www.google.com", "Browser")
            "setting" in q -> launchAction(Intent(Settings.ACTION_SETTINGS), "Settings")
            else -> {
                val match = getInstalledApps().firstOrNull { it.label.lowercase().contains(q) }
                if (match != null) launchPackage(match.packageName, match.label)
                else Result.failure(IllegalStateException("I couldn't find an app matching \"$keyword\"."))
            }
        }
    }

    fun openGameTurbo(): Result<String> {
        val candidates = listOf(
            Intent().setClassName("com.miui.securitycenter", "com.miui.gamebooster.ui.WelcomActivity"),
            Intent().setClassName("com.miui.securitycenter", "com.miui.gamebooster.ui.GameBoxActivity"),
            Intent("miui.intent.action.GAMEBOOSTER_MAIN")
        )
        for (intent in candidates) {
            try {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                appContext.startActivity(intent)
                return Result.success("Opening MIUI Game Turbo.")
            } catch (_: Exception) {
                continue
            }
        }
        return Result.failure(
            IllegalStateException("Game Turbo interface isn't exposed on this ROM. Try opening Security → Game Turbo on Redmi Note 11 Pro+ 5G.")
        )
    }

    fun lockScreen(): Result<String> {
        val dpm = appContext.getSystemService(DevicePolicyManager::class.java)
        val admin = ComponentName(appContext, VirgoDeviceAdminReceiver::class.java)
        if (dpm == null || !dpm.isAdminActive(admin)) {
            return Result.failure(
                IllegalStateException("Enable VIRGO AI Screen Lock in Settings → Permissions to lock your screen safely.")
            )
        }
        return try {
            dpm.lockNow()
            Result.success("Screen locked.")
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Could not lock screen: ${e.localizedMessage ?: "restricted"}"))
        }
    }

    fun requestDeviceAdminIntent(): Intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
        putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, ComponentName(appContext, VirgoDeviceAdminReceiver::class.java))
        putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Allows VIRGO AI to lock the screen only when you ask.")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun openSystemSetting(action: String, label: String): Result<String> =
        launchAction(Intent(action), label)

    fun openNotificationListenerSettings(): Result<String> =
        launchAction(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS), "Notification Access")

    fun openBatteryOptimizationSettings(): Result<String> =
        launchAction(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS), "Battery Optimization")

    fun openQrScanner(): Result<String> {
        val miuiScanner = Intent().setClassName("com.xiaomi.scanner", "com.xiaomi.scanner.app.ScanActivity")
        val attempts = listOf(
            miuiScanner,
            Intent("com.google.zxing.client.android.SCAN"),
            Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
        )
        for ((index, intent) in attempts.withIndex()) {
            try {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                appContext.startActivity(intent)
                return Result.success(
                    if (index == 2) "Opened Camera (use Google Lens / built-in QR icon to scan)."
                    else "Opened QR Scanner."
                )
            } catch (_: Exception) {
                continue
            }
        }
        return Result.failure(IllegalStateException("No camera or QR scanner app found on this device."))
    }

    fun setAlarm(hour: Int, minute: Int, message: String = "VIRGO Alarm"): Result<String> {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour.coerceIn(0, 23))
            putExtra(AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
            putExtra(AlarmClock.EXTRA_MESSAGE, message)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
        }
        return launchAction(intent, "Clock alarm")
    }

    fun sendMediaKey(keyCode: Int, label: String): Result<String> {
        return try {
            val audio = appContext.getSystemService(AudioManager::class.java)
                ?: return Result.failure(IllegalStateException("Audio service unavailable."))
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
            Result.success("Media: $label")
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Could not send media control."))
        }
    }

    fun shareVideoToApp(videoUri: Uri, captionText: String, targetPackage: String? = null): Result<String> {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "video/*"
            putExtra(Intent.EXTRA_STREAM, videoUri)
            putExtra(Intent.EXTRA_TEXT, captionText)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (!targetPackage.isNullOrBlank()) {
                setPackage(targetPackage)
            }
        }
        val chooser = if (targetPackage.isNullOrBlank()) {
            Intent.createChooser(intent, "Share video with VIRGO AI").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            intent.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        }
        return try {
            appContext.startActivity(chooser)
            Result.success("Opened share sheet. Review your video and caption before posting.")
        } catch (_: ActivityNotFoundException) {
            if (!targetPackage.isNullOrBlank()) {
                shareVideoToApp(videoUri, captionText, null)
            } else {
                Result.failure(IllegalStateException("No compatible app found to share this video."))
            }
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Unable to share video: ${e.localizedMessage ?: "error"}"))
        }
    }

    fun getTelemetry(): DeviceTelemetry {
        val batteryIntent = appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val pct = if (level >= 0 && scale > 0) (level * 100 / scale) else 0
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL

        val stat = StatFs(Environment.getDataDirectory().path)
        val totalGb = stat.totalBytes.toFloat() / (1024f * 1024f * 1024f)
        val freeGb = stat.availableBytes.toFloat() / (1024f * 1024f * 1024f)
        return DeviceTelemetry(
            batteryPercent = pct,
            charging = charging,
            batteryTempC = tempTenths / 10f,
            storageUsedGb = (totalGb - freeGb).coerceAtLeast(0f),
            storageTotalGb = totalGb,
            flashlightAvailable = _flashlightAvailable.value,
            flashlightOn = _flashlightOn.value,
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
            androidVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
        )
    }

    fun executeActionId(actionId: String): Result<String> = when (actionId) {
        "FLASHLIGHT_ON" -> setFlashlight(true)
        "FLASHLIGHT_OFF" -> setFlashlight(false)
        "OPEN_YOUTUBE" -> launchAppByKeyword("youtube")
        "OPEN_WHATSAPP" -> launchAppByKeyword("whatsapp")
        "OPEN_INSTAGRAM" -> launchAppByKeyword("instagram")
        "OPEN_FREE_FIRE" -> launchAppByKeyword("free fire")
        "OPEN_CAMERA" -> launchAppByKeyword("camera")
        "OPEN_GALLERY" -> launchAppByKeyword("gallery")
        "OPEN_SETTINGS" -> launchAppByKeyword("settings")
        "OPEN_GAME_BOOSTER" -> openGameTurbo()
        "OPEN_WIFI" -> openSystemSetting(Settings.ACTION_WIFI_SETTINGS, "Wi-Fi settings")
        "OPEN_BLUETOOTH" -> openSystemSetting(Settings.ACTION_BLUETOOTH_SETTINGS, "Bluetooth settings")
        "OPEN_DISPLAY" -> openSystemSetting(Settings.ACTION_DISPLAY_SETTINGS, "Display settings")
        "OPEN_BATTERY" -> openBatteryOptimizationSettings()
        "LOCK_SCREEN" -> lockScreen()
        else -> Result.failure(IllegalArgumentException("Unknown action: $actionId"))
    }

    /**
     * Parses local/offline voice commands in English, Hindi, and Nepali before invoking Gemini.
     */
    fun tryHandleOfflineCommand(rawText: String): CommandExecution {
        val text = rawText.trim().lowercase()
            .removePrefix("hey virgo")
            .removePrefix("hi virgo")
            .removePrefix("ok virgo")
            .removePrefix("virgo")
            .trim(',', ' ', '.', '!')

        if (text.isEmpty()) return CommandExecution(false, "", "")

        // Flashlight ON / OFF
        if (("flashlight" in text || "torch" in text || "टॉर्च" in text || "लाइट" in text) &&
            ("on" in text || "start" in text || "turn on" in text || "जलाओ" in text || "बाल" in text || "खोल" in text)
        ) {
            val res = setFlashlight(true)
            return CommandExecution(true, "FLASHLIGHT_ON", res.getOrElse { it.message.orEmpty() }, res.isSuccess)
        }
        if (("flashlight" in text || "torch" in text || "टॉर्च" in text || "लाइट" in text) &&
            ("off" in text || "stop" in text || "turn off" in text || "बंद" in text || "निभा" in text)
        ) {
            val res = setFlashlight(false)
            return CommandExecution(true, "FLASHLIGHT_OFF", res.getOrElse { it.message.orEmpty() }, res.isSuccess)
        }

        // Time / Date
        if ("what time" in text || "tell me the time" in text || "current time" in text ||
            "कितने बजे" in text || "समय" in text || "कति बज्यो" in text
        ) {
            val time = SimpleDateFormat("h:mm a, EEEE MMM d", Locale.getDefault()).format(Date())
            return CommandExecution(true, "TELL_TIME", "It's $time right now.", true)
        }

        // Lock screen
        if ("lock my screen" in text || "lock screen" in text || "lock phone" in text || "स्क्रीन लॉक" in text) {
            val res = lockScreen()
            return CommandExecution(true, "LOCK_SCREEN", res.getOrElse { it.message.orEmpty() }, res.isSuccess)
        }

        // Battery info
        if ("battery" in text || "बैटरी" in text || "ब्याट्री" in text) {
            val info = getTelemetry()
            val state = if (info.charging) "charging" else "not charging"
            return CommandExecution(
                true,
                "BATTERY_INFO",
                "Your battery is at ${info.batteryPercent}% ($state, ${String.format(Locale.US, "%.1f", info.batteryTempC)}°C).",
                true
            )
        }

        // Game Turbo
        if ("game turbo" in text || "game booster" in text) {
            val res = openGameTurbo()
            return CommandExecution(true, "OPEN_GAME_BOOSTER", res.getOrElse { it.message.orEmpty() }, res.isSuccess)
        }

        // Settings shortcuts
        when {
            "wifi" in text || "wi-fi" in text -> {
                val res = openSystemSetting(Settings.ACTION_WIFI_SETTINGS, "Wi-Fi settings")
                return CommandExecution(true, "OPEN_WIFI", res.getOrElse { it.message.orEmpty() }, res.isSuccess)
            }
            "bluetooth" in text -> {
                val res = openSystemSetting(Settings.ACTION_BLUETOOTH_SETTINGS, "Bluetooth settings")
                return CommandExecution(true, "OPEN_BLUETOOTH", res.getOrElse { it.message.orEmpty() }, res.isSuccess)
            }
            "location settings" in text -> {
                val res = openSystemSetting(Settings.ACTION_LOCATION_SOURCE_SETTINGS, "Location settings")
                return CommandExecution(true, "OPEN_LOCATION", res.getOrElse { it.message.orEmpty() }, res.isSuccess)
            }
            "volume settings" in text || "sound settings" in text -> {
                val res = openSystemSetting(Settings.ACTION_SOUND_SETTINGS, "Sound & volume settings")
                return CommandExecution(true, "OPEN_VOLUME", res.getOrElse { it.message.orEmpty() }, res.isSuccess)
            }
            "notification settings" in text -> {
                val res = openSystemSetting(Settings.ACTION_APP_NOTIFICATION_SETTINGS, "Notification settings")
                return CommandExecution(true, "OPEN_NOTIFICATIONS", res.getOrElse { it.message.orEmpty() }, res.isSuccess)
            }
            "display settings" in text || "screen timeout" in text -> {
                val res = openSystemSetting(Settings.ACTION_DISPLAY_SETTINGS, "Display settings")
                return CommandExecution(true, "OPEN_DISPLAY", res.getOrElse { it.message.orEmpty() }, res.isSuccess)
            }
        }

        // Alarm
        if ("set an alarm" in text || "set alarm" in text || "अलार्म" in text) {
            val match = Regex("(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?").find(text)
            var hour = match?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 7
            val minute = match?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 0
            val ampm = match?.groupValues?.getOrNull(3).orEmpty()
            if (ampm == "pm" && hour in 1..11) hour += 12
            if (ampm == "am" && hour == 12) hour = 0
            val res = setAlarm(hour, minute)
            return CommandExecution(true, "SET_ALARM", res.getOrElse { it.message.orEmpty() }, res.isSuccess)
        }

        // Music controls
        if ("pause music" in text || "play music" in text || "resume music" in text) {
            val res = sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, "Play/Pause")
            return CommandExecution(true, "MEDIA_PLAY_PAUSE", res.getOrElse { it.message.orEmpty() }, res.isSuccess)
        }
        if ("next song" in text || "next track" in text) {
            val res = sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT, "Next track")
            return CommandExecution(true, "MEDIA_NEXT", res.getOrElse { it.message.orEmpty() }, res.isSuccess)
        }
        if ("previous song" in text || "previous track" in text) {
            val res = sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS, "Previous track")
            return CommandExecution(true, "MEDIA_PREV", res.getOrElse { it.message.orEmpty() }, res.isSuccess)
        }

        // Open apps
        if (text.startsWith("open ") || text.startsWith("launch ") || text.contains("खोलो") || text.contains("खोल")) {
            val target = text.removePrefix("open ").removePrefix("launch ").replace("खोलो", "").replace("खोल", "").trim()
            if (target.isNotEmpty()) {
                val res = launchAppByKeyword(target)
                return CommandExecution(true, "OPEN_APP", res.getOrElse { it.message.orEmpty() }, res.isSuccess)
            }
        }

        // Read notifications shortcut
        if ("read my notifications" in text || "check notifications" in text) {
            val active = VirgoNotificationListener.notifications.value
            val summary = if (active.isEmpty()) {
                if (PermissionManager.isNotificationListenerEnabled(appContext)) {
                    "You have no new message notifications right now."
                } else {
                    "Enable Notification Access in Settings so I can read supported messages with your permission."
                }
            } else {
                val top = active.take(3).joinToString(" ") { "${it.appLabel} from ${it.sender}: ${it.message}." }
                "You have ${active.size} notification(s). $top"
            }
            return CommandExecution(true, "READ_NOTIFICATIONS", summary, true)
        }

        return CommandExecution(false, "", "")
    }

    private fun openUrl(url: String, label: String): Result<String> =
        launchAction(Intent(Intent.ACTION_VIEW, Uri.parse(url)), label)

    private fun launchAction(intent: Intent, label: String): Result<String> = try {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        appContext.startActivity(intent)
        Result.success("Opening $label.")
    } catch (_: Exception) {
        Result.failure(IllegalStateException("$label isn't available on this device."))
    }
}
