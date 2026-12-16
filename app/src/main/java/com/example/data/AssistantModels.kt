package com.example.data

import java.util.UUID

enum class VoiceOption(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val ttsPitch: Float,
    val ttsRate: Float
) {
    KORE("Kore", "Kore", "Warm & Natural", 1.04f, 0.98f),
    AOEDE("Aoede", "Aoede", "Bright & Expressive", 1.12f, 1.02f),
    ZEPHYR("Zephyr", "Zephyr", "Calm & Clear", 0.98f, 0.94f),
    PUCK("Puck", "Puck", "Crisp & Energetic", 1.08f, 1.08f),
    CHARON("Charon", "Charon", "Deep & Steady", 0.88f, 0.95f);

    companion object {
        fun fromId(id: String): VoiceOption =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: KORE
    }
}

enum class VoiceLanguage(
    val id: String,
    val displayName: String,
    val speechLocaleTag: String,
    val ttsLanguageTag: String
) {
    BENGALI("bn-BD", "Bengali (বাংলা)", "bn-BD", "bn-BD"),
    AUTO("auto", "Auto (বাংলা + English)", "bn-BD", "bn-BD"),
    ENGLISH("en-US", "English", "en-US", "en-US");

    companion object {
        fun fromId(id: String): VoiceLanguage =
            entries.firstOrNull { it.id == id } ?: BENGALI
    }
}

enum class NoiseCancellationMode(
    val id: String,
    val displayName: String,
    val description: String,
    val rmsGate: Float
) {
    OFF("off", "Off", "Raw mic capture", 0f),
    NORMAL("normal", "Normal", "Balanced voice focus", 0.08f),
    STRONG("strong", "Strong", "Aggressive crowd & wind filter", 0.22f);

    companion object {
        fun fromId(id: String): NoiseCancellationMode =
            entries.firstOrNull { it.id == id } ?: NORMAL
    }
}

data class MemoryRule(
    val id: String = UUID.randomUUID().toString(),
    val text: String
)

data class AssistantConfig(
    val assistantName: String = "Nila",
    val voiceOption: VoiceOption = VoiceOption.KORE,
    val voiceLanguage: VoiceLanguage = VoiceLanguage.BENGALI,
    val noiseCancellation: NoiseCancellationMode = NoiseCancellationMode.NORMAL,
    val geminiApiKey: String = "",
    val memories: List<MemoryRule> = listOf(
        MemoryRule("default-1", "সবসময় স্বাভাবিক, ভদ্র এবং সংক্ষিপ্ত বাংলায় উত্তর দেবে।"),
        MemoryRule("default-2", "অ্যাপের নাম বা টেকনিক্যাল শব্দ প্রয়োজনে ইংরেজিতে বুঝে কাজ করবে।")
    ),
    val smartAutoReplyEnabled: Boolean = true,
    val groupChatReplyEnabled: Boolean = false,
    val autoSendReplies: Boolean = false,
    val wakeWordEnabled: Boolean = true,
    val autoStartOnBoot: Boolean = false,
    val floatingBubbleEnabled: Boolean = false,
    val showRawConnectionLog: Boolean = false
)

enum class AssistantStatus(val labelBn: String, val labelEn: String) {
    IDLE("প্রস্তুত", "Standby"),
    LISTENING("শুনছি... এখন কথা বলুন", "Listening... speak now"),
    WAKE_STANDBY("ওয়েক-ওয়ার্ডের অপেক্ষায়", "Waiting for wake phrase"),
    PROCESSING("চিন্তা করছি...", "Processing..."),
    SPEAKING("বলছি...", "Speaking..."),
    ERROR("সংযোগ ত্রুটি", "Attention needed")
}

enum class TranscriptAuthor {
    USER,
    ASSISTANT,
    ACTION,
    SYSTEM_LOG
}

data class TranscriptEntry(
    val id: String = UUID.randomUUID().toString(),
    val author: TranscriptAuthor,
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    val actionBadge: String? = null,
    val isActionSuccess: Boolean? = null,
    val permissionActionTarget: PermissionType? = null
)

enum class ActionType {
    NONE,
    OPEN_APP,
    CLICK_NODE,
    TYPE_TEXT,
    SCROLL,
    GLOBAL_ACTION,
    MAKE_CALL,
    READ_CALL_LOG,
    SEND_MESSAGE_REPLY,
    MEDIA_CONTROL,
    READ_SCREEN,
    TOGGLE_FLASHLIGHT,
    OPEN_SETTINGS_PANEL
}

data class AssistantActionCommand(
    val actionType: ActionType = ActionType.NONE,
    val target: String = "",
    val textInput: String = "",
    val direction: String = "",
    val pressSend: Boolean = false,
    val requiresConfirmation: Boolean = false,
    val confirmationPrompt: String = ""
)

data class AssistantTurnResult(
    val replyText: String,
    val command: AssistantActionCommand,
    val sourceEngine: String
)

data class PendingActionConfirmation(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val previewText: String,
    val actionType: ActionType,
    val target: String = "",
    val messageBody: String = "",
    val notificationKey: String? = null
)

enum class PermissionType {
    MICROPHONE,
    ACCESSIBILITY,
    PHONE,
    NOTIFICATION_ACCESS,
    BATTERY_OPTIMIZATION,
    OVERLAY,
    POST_NOTIFICATIONS,
    OPTIONAL_FILE_PICKER
}

data class PermissionSnapshot(
    val microphoneGranted: Boolean = false,
    val accessibilityEnabled: Boolean = false,
    val phoneGranted: Boolean = false,
    val callLogGranted: Boolean = false,
    val contactsGranted: Boolean = false,
    val notificationListenerEnabled: Boolean = false,
    val batteryOptimizationIgnored: Boolean = false,
    val overlayGranted: Boolean = false,
    val postNotificationsGranted: Boolean = true,
    val optionalDocumentUri: String? = null
)

data class RawLogEntry(
    val id: String = UUID.randomUUID().toString(),
    val timestamp: Long = System.currentTimeMillis(),
    val tag: String,
    val message: String,
    val isError: Boolean = false
)
