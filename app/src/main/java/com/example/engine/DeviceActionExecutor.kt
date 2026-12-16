package com.example.engine

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.CallLog
import android.provider.ContactsContract
import android.provider.Settings
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import com.example.data.ActionType
import com.example.data.AssistantActionCommand
import com.example.data.AssistantConfig
import com.example.data.PermissionType
import com.example.service.AccessibilityBridge
import com.example.service.DiagnosticLogBus
import com.example.util.PermissionHelper

data class DeviceExecutionReport(
    val success: Boolean,
    val statusMessage: String,
    val badgeLabel: String,
    val missingPermission: PermissionType? = null
)

class DeviceActionExecutor(private val context: Context) {

    private var torchEnabled = false

    private val bengaliAppAliases = mapOf(
        "ইউটিউব" to "youtube",
        "ইউটিউব মিউজিক" to "youtube music",
        "হোয়াটসঅ্যাপ" to "whatsapp",
        "হোয়াটসঅ্যাপ" to "whatsapp",
        "ফেসবুক" to "facebook",
        "মেসেঞ্জার" to "messenger",
        "ইনস্টাগ্রাম" to "instagram",
        "টেলিগ্রাম" to "telegram",
        "গুগল" to "google",
        "ক্রোম" to "chrome",
        "ক্যামেরা" to "camera",
        "গ্যালারি" to "gallery",
        "ফটো" to "photos",
        "সেটিংস" to "settings",
        "স্পটিফাই" to "spotify",
        "ম্যাপ" to "maps",
        "গুগল ম্যাপ" to "maps",
        "ক্যালকুলেটর" to "calculator",
        "ঘড়ি" to "clock",
        "অ্যালার্ম" to "clock",
        "মেসেজ" to "messages",
        "ফোন" to "phone",
        "জিমেইল" to "gmail"
    )

    fun execute(command: AssistantActionCommand, config: AssistantConfig): DeviceExecutionReport {
        DiagnosticLogBus.log("ActionExecutor", "Executing ${command.actionType} target='${command.target}'")
        return when (command.actionType) {
            ActionType.NONE -> DeviceExecutionReport(true, "", "")
            ActionType.OPEN_APP -> openApp(command.target, config)
            ActionType.CLICK_NODE -> requireAccessibility { service ->
                val res = service.clickNodeByText(command.target)
                DeviceExecutionReport(res.success, res.message, "CLICK • ${command.target.take(18)}")
            }
            ActionType.TYPE_TEXT -> requireAccessibility { service ->
                val res = service.typeText(command.target.ifBlank { null }, command.textInput, command.pressSend)
                DeviceExecutionReport(
                    res.success,
                    res.message,
                    if (command.pressSend) "SENT TEXT" else "TYPED TEXT"
                )
            }
            ActionType.SCROLL -> requireAccessibility { service ->
                val dir = command.direction.ifBlank { command.target.ifBlank { "down" } }
                val res = service.scrollScreen(dir)
                DeviceExecutionReport(res.success, res.message, "SCROLL • ${dir.uppercase()}")
            }
            ActionType.GLOBAL_ACTION -> requireAccessibility { service ->
                val res = service.performGlobalCommand(command.target)
                DeviceExecutionReport(res.success, res.message, "NAV • ${command.target.uppercase()}")
            }
            ActionType.READ_SCREEN -> requireAccessibility { service ->
                val summary = service.readVisibleScreenSummary(24)
                DeviceExecutionReport(true, summary, "SCREEN READ")
            }
            ActionType.MAKE_CALL -> placePhoneCall(command.target)
            ActionType.READ_CALL_LOG -> readRecentCallLogs()
            ActionType.MEDIA_CONTROL -> controlMedia(command.target)
            ActionType.TOGGLE_FLASHLIGHT -> toggleFlashlight(command.target)
            ActionType.OPEN_SETTINGS_PANEL -> openSystemPanel(command.target)
            ActionType.SEND_MESSAGE_REPLY -> {
                // Handled by confirmation or notification listener; fallback to accessibility type + send
                requireAccessibility { service ->
                    val res = service.typeText(null, command.textInput, true)
                    DeviceExecutionReport(res.success, res.message, "MESSAGE")
                }
            }
        }
    }

    private fun requireAccessibility(
        block: (com.example.service.NilaAccessibilityService) -> DeviceExecutionReport
    ): DeviceExecutionReport {
        val service = AccessibilityBridge.serviceOrNull()
        if (service == null) {
            return DeviceExecutionReport(
                success = false,
                statusMessage = "এই কাজটি করার জন্য Accessibility Service চালু করা প্রয়োজন। নিচের বাটন থেকে সেটিংস খুলুন।",
                badgeLabel = "ACCESSIBILITY REQUIRED",
                missingPermission = PermissionType.ACCESSIBILITY
            )
        }
        return block(service)
    }

    private fun openApp(rawTarget: String, config: AssistantConfig): DeviceExecutionReport {
        if (rawTarget.isBlank()) {
            return DeviceExecutionReport(false, "কোন অ্যাপ খুলতে হবে তা স্পষ্ট নয়।", "OPEN APP")
        }

        // 1. Check user custom memories/rules for explicit app overrides
        var resolvedTarget = resolveCustomAppAlias(rawTarget, config)
        val norm = resolvedTarget.trim().lowercase()
        bengaliAppAliases.entries.firstOrNull { norm.contains(it.key) }?.let {
            resolvedTarget = it.value
        }

        val pm = context.packageManager
        val launchIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(launchIntent, 0)

        val query = resolvedTarget.trim().lowercase()
        val matched = apps.firstOrNull { ri ->
            val label = ri.loadLabel(pm).toString().lowercase()
            label == query
        } ?: apps.firstOrNull { ri ->
            val label = ri.loadLabel(pm).toString().lowercase()
            val pkg = ri.activityInfo.packageName.lowercase()
            label.contains(query) || query.contains(label) || pkg.contains(query.replace(" ", ""))
        }

        if (matched != null) {
            val pkg = matched.activityInfo.packageName
            val appName = matched.loadLabel(pm).toString()
            val intent = pm.getLaunchIntentForPackage(pkg)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (intent != null) {
                context.startActivity(intent)
                DiagnosticLogBus.log("ActionExecutor", "Launched $appName ($pkg)")
                return DeviceExecutionReport(true, "$appName চালু করা হয়েছে।", "OPENED • $appName")
            }
        }

        // Common system shortcuts fallback
        if (query.contains("setting") || query.contains("সেটিং")) {
            context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return DeviceExecutionReport(true, "ফোনের Settings খোলা হয়েছে।", "OPENED • Settings")
        }

        return DeviceExecutionReport(
            success = false,
            statusMessage = "'$resolvedTarget' অ্যাপটি ডিভাইসে পাওয়া যায়নি।",
            badgeLabel = "APP NOT FOUND"
        )
    }

    private fun resolveCustomAppAlias(rawTarget: String, config: AssistantConfig): String {
        val targetLower = rawTarget.trim().lowercase()
        for (rule in config.memories) {
            val ruleLower = rule.text.lowercase()
            if (ruleLower.contains(targetLower)) {
                // Look for patterns like "open X instead of Y" or "যখন Y বলব তখন X খুলবে" or "-> X"
                val arrowSplit = rule.text.split("->", "=>", "instead open", "খুলবে", "open ")
                if (arrowSplit.size >= 2) {
                    val candidate = arrowSplit.last().trim().trim('.', '"', '\'')
                    if (candidate.isNotBlank() && !candidate.lowercase().equals(targetLower)) {
                        DiagnosticLogBus.log("ActionExecutor", "Applied memory rule alias: '$rawTarget' -> '$candidate'")
                        return candidate
                    }
                }
            }
        }
        return rawTarget
    }

    fun placePhoneCall(target: String): DeviceExecutionReport {
        val cleanedDigits = target.filter { it.isDigit() || it == '+' }
        val phoneNumber = if (cleanedDigits.length >= 3) {
            cleanedDigits
        } else {
            lookupContactNumber(target)
        }

        if (phoneNumber.isNullOrBlank()) {
            return DeviceExecutionReport(
                success = false,
                statusMessage = "'$target' নম্বর বা কন্ট্যাক্ট খুঁজে পাওয়া যায়নি।",
                badgeLabel = "CONTACT NOT FOUND",
                missingPermission = if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
                    PermissionType.PHONE
                } else null
            )
        }

        val hasCallPerm = ContextCompat.checkSelfPermission(
            context, Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED

        return if (hasCallPerm) {
            val callIntent = Intent(Intent.ACTION_CALL, Uri.parse("tel:$phoneNumber")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(callIntent)
            DiagnosticLogBus.log("ActionExecutor", "Placed call to $phoneNumber")
            DeviceExecutionReport(true, "$target ($phoneNumber)-এ কল করা হচ্ছে।", "CALLING • $target")
        } else {
            val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phoneNumber")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(dialIntent)
            DeviceExecutionReport(
                false,
                "সরাসরি কল করার জন্য Phone permission প্রয়োজন, তাই ডায়ালার খোলা হয়েছে।",
                "PHONE PERMISSION",
                PermissionType.PHONE
            )
        }
    }

    private fun lookupContactNumber(nameQuery: String): String? {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return null
        }
        val queryLower = nameQuery.trim().lowercase()
        val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) {
                val name = cursor.getString(0)?.lowercase().orEmpty()
                val num = cursor.getString(1)?.trim().orEmpty()
                if (name.contains(queryLower) || queryLower.contains(name)) {
                    return num
                }
            }
        }
        return null
    }

    private fun readRecentCallLogs(): DeviceExecutionReport {
        val hasLogPerm = ContextCompat.checkSelfPermission(
            context, Manifest.permission.READ_CALL_LOG
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasLogPerm) {
            return DeviceExecutionReport(
                false,
                "কল লগ দেখার জন্য Phone / Call Log permission চালু করুন।",
                "CALL LOG PERMISSION",
                PermissionType.PHONE
            )
        }

        val entries = mutableListOf<String>()
        val projection = arrayOf(
            CallLog.Calls.CACHED_NAME,
            CallLog.Calls.NUMBER,
            CallLog.Calls.TYPE
        )
        context.contentResolver.query(
            CallLog.Calls.CONTENT_URI,
            projection,
            null,
            null,
            "${CallLog.Calls.DATE} DESC"
        )?.use { cursor ->
            while (cursor.moveToNext() && entries.size < 5) {
                val name = cursor.getString(0)?.takeIf { it.isNotBlank() } ?: cursor.getString(1).orEmpty()
                val typeLabel = when (cursor.getInt(2)) {
                    CallLog.Calls.INCOMING_TYPE -> "ইনকামিং"
                    CallLog.Calls.OUTGOING_TYPE -> "আউটগোয়িং"
                    CallLog.Calls.MISSED_TYPE -> "মিসড কল"
                    else -> "কল"
                }
                entries.add("$name ($typeLabel)")
            }
        }
        return if (entries.isEmpty()) {
            DeviceExecutionReport(true, "সাম্প্রতিক কোনো কল লগ পাওয়া যায়নি।", "CALL LOG")
        } else {
            DeviceExecutionReport(true, "সর্বশেষ কলগুলো: " + entries.joinToString(", "), "CALL LOG")
        }
    }

    private fun controlMedia(command: String): DeviceExecutionReport {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val norm = command.trim().lowercase()
        val keyCode = when {
            norm.contains("next") || norm.contains("পরের") -> KeyEvent.KEYCODE_MEDIA_NEXT
            norm.contains("prev") || norm.contains("আগের") -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            norm.contains("pause") || norm.contains("থামাও") || norm.contains("stop") -> KeyEvent.KEYCODE_MEDIA_PAUSE
            else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        }

        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))

        // If accessibility is connected, also try tapping Play/Pause if requested on screen
        AccessibilityBridge.serviceOrNull()?.let { service ->
            if (norm.contains("play") || norm.contains("চালাও")) {
                service.clickNodeByText("Play")
            }
        }
        DiagnosticLogBus.log("ActionExecutor", "Dispatched media key $keyCode")
        return DeviceExecutionReport(true, "মিডিয়া কন্ট্রোল কার্যকর করা হয়েছে।", "MEDIA • ${command.uppercase()}")
    }

    private fun toggleFlashlight(target: String): DeviceExecutionReport {
        return try {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return DeviceExecutionReport(false, "ডিভাইসে ফ্ল্যাশলাইট পাওয়া যায়নি।", "TORCH")

            val norm = target.lowercase()
            torchEnabled = when {
                norm.contains("on") || norm.contains("চালু") || norm.contains("জ্বালাও") -> true
                norm.contains("off") || norm.contains("বন্ধ") || norm.contains("নিভাও") -> false
                else -> !torchEnabled
            }
            cm.setTorchMode(cameraId, torchEnabled)
            DeviceExecutionReport(
                true,
                if (torchEnabled) "ফ্ল্যাশলাইট চালু করা হয়েছে।" else "ফ্ল্যাশলাইট বন্ধ করা হয়েছে।",
                if (torchEnabled) "TORCH • ON" else "TORCH • OFF"
            )
        } catch (e: Exception) {
            DeviceExecutionReport(false, "ফ্ল্যাশলাইট পরিবর্তন করা যায়নি: ${e.localizedMessage}", "TORCH")
        }
    }

    private fun openSystemPanel(target: String): DeviceExecutionReport {
        val norm = target.lowercase()
        val intent = when {
            norm.contains("wifi") || norm.contains("ওয়াইফাই") || norm.contains("ওয়াইফাই") -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    Intent(Settings.Panel.ACTION_WIFI)
                } else {
                    Intent(Settings.ACTION_WIFI_SETTINGS)
                }
            }
            norm.contains("bluetooth") || norm.contains("ব্লুটুথ") -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
            norm.contains("volume") || norm.contains("সাউন্ড") -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    Intent(Settings.Panel.ACTION_VOLUME)
                } else {
                    Intent(Settings.ACTION_SOUND_SETTINGS)
                }
            }
            norm.contains("accessibility") -> {
                PermissionHelper.openAccessibilitySettings(context)
                return DeviceExecutionReport(true, "Accessibility সেটিংস খোলা হয়েছে।", "SETTINGS")
            }
            else -> Intent(Settings.ACTION_SETTINGS)
        }.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return DeviceExecutionReport(true, "সিস্টেম প্যানেল খোলা হয়েছে।", "PANEL • ${target.uppercase()}")
    }
}
