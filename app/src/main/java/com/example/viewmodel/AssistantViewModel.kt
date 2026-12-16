package com.example.viewmodel

import android.app.Application
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ActionType
import com.example.data.AssistantActionCommand
import com.example.data.AssistantConfig
import com.example.data.AssistantStatus
import com.example.data.MemoryRule
import com.example.data.PendingActionConfirmation
import com.example.data.PermissionSnapshot
import com.example.data.PermissionType
import com.example.data.RawLogEntry
import com.example.data.SettingsRepository
import com.example.data.TranscriptAuthor
import com.example.data.TranscriptEntry
import com.example.engine.DeviceActionExecutor
import com.example.engine.GeminiBrainRepository
import com.example.engine.VoiceEngine
import com.example.service.AccessibilityBridge
import com.example.service.DiagnosticLogBus
import com.example.service.NilaForegroundService
import com.example.service.NilaOverlayService
import com.example.service.NotificationBridge
import com.example.util.PermissionHelper
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.content
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "AssistantViewModel"

class AssistantViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val settingsRepository = SettingsRepository(appContext)
    private val geminiBrain = GeminiBrainRepository()
    private val actionExecutor = DeviceActionExecutor(appContext)

    private val _config = MutableStateFlow(AssistantConfig())
    val config: StateFlow<AssistantConfig> = _config.asStateFlow()

    private val _status = MutableStateFlow(AssistantStatus.IDLE)
    val status: StateFlow<AssistantStatus> = _status.asStateFlow()

    private val _livePartialSpeech = MutableStateFlow("")
    val livePartialSpeech: StateFlow<String> = _livePartialSpeech.asStateFlow()

    private val _audioLevel = MutableStateFlow(0f)
    val audioLevel: StateFlow<Float> = _audioLevel.asStateFlow()

    private val _isMicMuted = MutableStateFlow(false)
    val isMicMuted: StateFlow<Boolean> = _isMicMuted.asStateFlow()

    private val _transcript = MutableStateFlow<List<TranscriptEntry>>(
        listOf(
            TranscriptEntry(
                author = TranscriptAuthor.ASSISTANT,
                text = "নমস্কার! আমি নীলা। মাইক্রোফোন বাটনে ট্যাপ করে বাংলায় বা ইংরেজিতে আপনার নির্দেশ দিন।"
            )
        )
    )
    val transcript: StateFlow<List<TranscriptEntry>> = _transcript.asStateFlow()

    private val _pendingConfirmation = MutableStateFlow<PendingActionConfirmation?>(null)
    val pendingConfirmation: StateFlow<PendingActionConfirmation?> = _pendingConfirmation.asStateFlow()

    private val _permissions = MutableStateFlow(PermissionHelper.captureSnapshot(appContext))
    val permissions: StateFlow<PermissionSnapshot> = _permissions.asStateFlow()

    val rawLogs: StateFlow<List<RawLogEntry>> = DiagnosticLogBus.logs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val isAccessibilityConnected: StateFlow<Boolean> = AccessibilityBridge.isConnected
    val isNotificationConnected: StateFlow<Boolean> = NotificationBridge.isConnected

    private val conversationHistory = mutableListOf<Content>()
    private var continuousMode = false

    private val voiceEngine = VoiceEngine(
        context = appContext,
        onPartialSpeech = { partial ->
            _livePartialSpeech.value = partial
        },
        onFinalSpeech = { spokenText ->
            _livePartialSpeech.value = ""
            handleSpokenInput(spokenText)
        },
        onRmsChanged = { level ->
            _audioLevel.value = level
        },
        onListeningEnded = { errorCode ->
            _livePartialSpeech.value = ""
            handleListeningEnded(errorCode)
        },
        onSpeakingStateChanged = { speaking ->
            if (speaking) {
                _status.value = AssistantStatus.SPEAKING
            } else if (_status.value == AssistantStatus.SPEAKING) {
                if (continuousMode && !_isMicMuted.value && _permissions.value.microphoneGranted) {
                    _status.value = if (_config.value.wakeWordEnabled) {
                        AssistantStatus.WAKE_STANDBY
                    } else {
                        AssistantStatus.LISTENING
                    }
                    viewModelScope.launch {
                        delay(300L)
                        if (continuousMode && !_isMicMuted.value) {
                            startRecognitionCycle()
                        }
                    }
                } else {
                    _status.value = AssistantStatus.IDLE
                }
            }
        }
    )

    init {
        viewModelScope.launch {
            settingsRepository.configFlow.collectLatest { loaded ->
                _config.value = loaded
                voiceEngine.configure(
                    voiceOption = loaded.voiceOption,
                    language = loaded.voiceLanguage,
                    noiseMode = loaded.noiseCancellation
                )
            }
        }

        viewModelScope.launch {
            settingsRepository.optionalDocumentUriFlow.collectLatest { uri ->
                _permissions.value = PermissionHelper.captureSnapshot(appContext, uri)
            }
        }

        viewModelScope.launch {
            NotificationBridge.incomingMessages.collect { incoming ->
                handleIncomingMessageNotification(incoming)
            }
        }
    }

    fun refreshPermissions() {
        val currentDoc = _permissions.value.optionalDocumentUri
        _permissions.value = PermissionHelper.captureSnapshot(appContext, currentDoc)
    }

    fun setOptionalDocumentUri(uri: String?) {
        viewModelScope.launch {
            settingsRepository.saveOptionalDocumentUri(uri)
            refreshPermissions()
            if (!uri.isNullOrBlank()) {
                DiagnosticLogBus.log("Permissions", "Selected document via SAF: $uri")
            }
        }
    }

    fun saveSettings(updated: AssistantConfig) {
        viewModelScope.launch {
            settingsRepository.saveConfig(updated)
            _config.value = updated
            voiceEngine.configure(updated.voiceOption, updated.voiceLanguage, updated.noiseCancellation)

            if (updated.geminiApiKey.isNotBlank()) {
                geminiBrain.connectLiveStreamIfKeyPresent(
                    config = updated,
                    onLiveTextDelta = { /* handled in live stream if active */ },
                    onLiveAudioPcm = { pcm -> voiceEngine.playPcm24kAudio(pcm) }
                )
            } else {
                geminiBrain.disconnectLiveStream()
            }

            if (updated.wakeWordEnabled || updated.autoStartOnBoot) {
                NilaForegroundService.start(appContext, updated.assistantName)
            } else {
                NilaForegroundService.stop(appContext)
            }

            if (updated.floatingBubbleEnabled && _permissions.value.overlayGranted) {
                NilaOverlayService.startIfAllowed(appContext)
            } else {
                NilaOverlayService.stop(appContext)
            }

            DiagnosticLogBus.log("Settings", "Saved configuration for '${updated.assistantName}'")
        }
    }

    fun toggleListeningSession() {
        refreshPermissions()
        if (_status.value == AssistantStatus.LISTENING ||
            _status.value == AssistantStatus.WAKE_STANDBY ||
            _status.value == AssistantStatus.SPEAKING ||
            _status.value == AssistantStatus.PROCESSING
        ) {
            stopSession()
        } else {
            startListeningSession()
        }
    }

    fun startListeningSession() {
        refreshPermissions()
        if (!_permissions.value.microphoneGranted) {
            appendEntry(
                TranscriptEntry(
                    author = TranscriptAuthor.ACTION,
                    text = "ভয়েস শোনার জন্য মাইক্রোফোন (Microphone) পারমিশন চালু করা প্রয়োজন।",
                    actionBadge = "MIC PERMISSION",
                    isActionSuccess = false,
                    permissionActionTarget = PermissionType.MICROPHONE
                )
            )
            _status.value = AssistantStatus.ERROR
            return
        }

        continuousMode = true
        _isMicMuted.value = false
        _status.value = AssistantStatus.LISTENING
        if (_config.value.geminiApiKey.isNotBlank()) {
            geminiBrain.connectLiveStreamIfKeyPresent(
                config = _config.value,
                onLiveTextDelta = {},
                onLiveAudioPcm = { pcm -> voiceEngine.playPcm24kAudio(pcm) }
            )
        }
        startRecognitionCycle()
    }

    fun stopSession() {
        continuousMode = false
        _livePartialSpeech.value = ""
        voiceEngine.cancelListening()
        voiceEngine.stopSpeaking()
        geminiBrain.disconnectLiveStream()
        _status.value = AssistantStatus.IDLE
        DiagnosticLogBus.log("Session", "Stopped voice session")
    }

    fun toggleMuteMic() {
        val nextMuted = !_isMicMuted.value
        _isMicMuted.value = nextMuted
        if (nextMuted) {
            voiceEngine.cancelListening()
            _livePartialSpeech.value = ""
            if (_status.value == AssistantStatus.LISTENING || _status.value == AssistantStatus.WAKE_STANDBY) {
                _status.value = AssistantStatus.IDLE
            }
            DiagnosticLogBus.log("Session", "Microphone muted")
        } else {
            startListeningSession()
        }
    }

    fun clearTranscript() {
        conversationHistory.clear()
        _pendingConfirmation.value = null
        _transcript.value = listOf(
            TranscriptEntry(
                author = TranscriptAuthor.ASSISTANT,
                text = "চ্যাট পরিষ্কার করা হয়েছে। আমি ${_config.value.assistantName}, নতুন নির্দেশের জন্য প্রস্তুত।"
            )
        )
        DiagnosticLogBus.log("Session", "Cleared transcript & history")
    }

    fun clearRawLogs() {
        DiagnosticLogBus.clear()
    }

    fun submitTextCommand(text: String) {
        val trimmed = text.trim()
        if (trimmed.isBlank()) return
        processUserQuery(trimmed)
    }

    private fun startRecognitionCycle() {
        val cfg = _config.value
        if (_isMicMuted.value) return
        _status.value = if (cfg.wakeWordEnabled && continuousMode && _status.value == AssistantStatus.WAKE_STANDBY) {
            AssistantStatus.WAKE_STANDBY
        } else {
            AssistantStatus.LISTENING
        }
        voiceEngine.startListening(cfg.voiceLanguage, cfg.noiseCancellation)
    }

    private fun handleListeningEnded(errorCode: Int?) {
        if (!continuousMode || _isMicMuted.value) {
            if (_status.value == AssistantStatus.LISTENING || _status.value == AssistantStatus.WAKE_STANDBY) {
                _status.value = AssistantStatus.IDLE
            }
            return
        }
        // Automatically resume standby listening on normal timeout/no-match errors
        if (errorCode == SpeechRecognizer.ERROR_NO_MATCH ||
            errorCode == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
        ) {
            viewModelScope.launch {
                delay(250L)
                if (continuousMode && !_isMicMuted.value && _status.value != AssistantStatus.PROCESSING) {
                    startRecognitionCycle()
                }
            }
        } else if (errorCode != null) {
            DiagnosticLogBus.log("VoiceEngine", "SpeechRecognizer error code=$errorCode", isError = true)
            _status.value = AssistantStatus.IDLE
            continuousMode = false
        }
    }

    private fun handleSpokenInput(spokenText: String) {
        // Check if waiting for confirmation of a sensitive action
        val pending = _pendingConfirmation.value
        if (pending != null) {
            val lower = spokenText.lowercase()
            val isConfirm = listOf("হ্যাঁ", "পাঠাও", "কল করো", "ঠিক আছে", "yes", "send", "ok", "confirm")
                .any { lower.contains(it) }
            val isCancel = listOf("না", "থাক", "বাতিল", "no", "cancel", "stop")
                .any { lower.contains(it) }
            if (isConfirm) {
                appendEntry(TranscriptEntry(author = TranscriptAuthor.USER, text = spokenText))
                confirmPendingAction()
                return
            } else if (isCancel) {
                appendEntry(TranscriptEntry(author = TranscriptAuthor.USER, text = spokenText))
                dismissPendingAction()
                return
            }
        }

        // Handle wake-word gating only if currently in WAKE_STANDBY
        val cfg = _config.value
        if (_status.value == AssistantStatus.WAKE_STANDBY && cfg.wakeWordEnabled) {
            val wakeResult = stripWakePhraseIfPresent(spokenText, cfg.assistantName)
            if (!wakeResult.matched) {
                DiagnosticLogBus.log("WakeWord", "Ignored background speech without wake phrase: '$spokenText'")
                viewModelScope.launch {
                    delay(200L)
                    if (continuousMode && !_isMicMuted.value) startRecognitionCycle()
                }
                return
            }
            if (wakeResult.command.isBlank()) {
                val ack = "হ্যাঁ, বলুন। আমি শুনছি।"
                appendEntry(TranscriptEntry(author = TranscriptAuthor.ASSISTANT, text = ack))
                voiceEngine.speak(ack)
                return
            }
            processUserQuery(wakeResult.command)
            return
        }

        processUserQuery(spokenText)
    }

    private data class WakeMatch(val matched: Boolean, val command: String)

    private fun stripWakePhraseIfPresent(spoken: String, assistantName: String): WakeMatch {
        val lower = spoken.trim().lowercase()
        val nameLower = assistantName.trim().lowercase()
        val candidates = buildList {
            add("hey $nameLower")
            add("hi $nameLower")
            add("ok $nameLower")
            add(nameLower)
            if (nameLower == "nila") {
                add("নীলা")
                add("এই নীলা")
                add("হেই নীলা")
            }
        }
        val hit = candidates.firstOrNull { lower.contains(it) } ?: return WakeMatch(false, spoken)
        val idx = lower.indexOf(hit)
        val remainder = spoken.removeRange(idx, (idx + hit.length).coerceAtMost(spoken.length))
            .trim(',', ' ', '.', '!')
        return WakeMatch(true, remainder)
    }

    private fun processUserQuery(userText: String) {
        appendEntry(TranscriptEntry(author = TranscriptAuthor.USER, text = userText))
        _status.value = AssistantStatus.PROCESSING

        viewModelScope.launch {
            try {
                val cfg = _config.value
                val result = geminiBrain.processCommand(
                    userText = userText,
                    history = conversationHistory.toList(),
                    config = cfg
                )

                conversationHistory.add(content("user") { text(userText) })
                conversationHistory.add(content("model") { text(result.replyText) })
                if (conversationHistory.size > 16) {
                    repeat(2) { conversationHistory.removeAt(0) }
                }

                if (cfg.showRawConnectionLog) {
                    appendEntry(
                        TranscriptEntry(
                            author = TranscriptAuthor.SYSTEM_LOG,
                            text = "[${result.sourceEngine}] Action=${result.command.actionType} Target='${result.command.target}'"
                        )
                    )
                }

                handleAssistantCommand(result.replyText, result.command, cfg)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Gemini command timed out", e)
                val msg = "সার্ভার থেকে উত্তর পেতে সময় বেশি লাগছে। অনুগ্রহ করে আবার চেষ্টা করুন।"
                appendEntry(TranscriptEntry(author = TranscriptAuthor.ASSISTANT, text = msg))
                _status.value = AssistantStatus.ERROR
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini processing error", e)
                DiagnosticLogBus.log("GeminiError", e.localizedMessage ?: "Unknown error", isError = true)
                val msg = "ত্রুটি হয়েছে: ${e.localizedMessage ?: "ইন্টারনেট বা এপিআই সংযোগ পরীক্ষা করুন।"}"
                appendEntry(TranscriptEntry(author = TranscriptAuthor.ASSISTANT, text = msg))
                _status.value = AssistantStatus.ERROR
            }
        }
    }

    private fun handleAssistantCommand(
        replyText: String,
        command: AssistantActionCommand,
        cfg: AssistantConfig
    ) {
        val isSensitive = command.actionType == ActionType.MAKE_CALL ||
            command.actionType == ActionType.SEND_MESSAGE_REPLY

        if (isSensitive && !cfg.autoSendReplies && command.target.isNotBlank()) {
            val prompt = command.confirmationPrompt.ifBlank {
                if (command.actionType == ActionType.MAKE_CALL) {
                    "${command.target}-কে কল করব কি?"
                } else {
                    "মেসেজটি পাঠাবো কি: ${command.textInput}?"
                }
            }
            _pendingConfirmation.value = PendingActionConfirmation(
                title = if (command.actionType == ActionType.MAKE_CALL) "কল কনফার্মেশন" else "মেসেজ কনফার্মেশন",
                previewText = prompt,
                actionType = command.actionType,
                target = command.target,
                messageBody = command.textInput
            )
            appendEntry(TranscriptEntry(author = TranscriptAuthor.ASSISTANT, text = prompt))
            voiceEngine.speak(prompt)
            return
        }

        appendEntry(TranscriptEntry(author = TranscriptAuthor.ASSISTANT, text = replyText))

        if (command.actionType != ActionType.NONE) {
            val report = actionExecutor.execute(command, cfg)
            if (report.statusMessage.isNotBlank()) {
                appendEntry(
                    TranscriptEntry(
                        author = TranscriptAuthor.ACTION,
                        text = report.statusMessage,
                        actionBadge = report.badgeLabel,
                        isActionSuccess = report.success,
                        permissionActionTarget = report.missingPermission
                    )
                )
            }
            // Speak the action failure if missing permission, otherwise speak assistant's reply
            val spoken = if (!report.success && report.missingPermission != null) {
                report.statusMessage
            } else {
                replyText
            }
            voiceEngine.speak(spoken)
        } else {
            voiceEngine.speak(replyText)
        }
    }

    fun confirmPendingAction() {
        val pending = _pendingConfirmation.value ?: return
        _pendingConfirmation.value = null

        when {
            pending.notificationKey != null -> {
                val sent = NotificationBridge.sendReply(pending.notificationKey, pending.messageBody)
                val msg = if (sent) {
                    "${pending.target}-কে উত্তর পাঠানো হয়েছে: \"${pending.messageBody}\""
                } else {
                    "নোটিফিকেশন রিপ্লাই পাঠানো যায়নি (Notification Access পরীক্ষা করুন)।"
                }
                appendEntry(
                    TranscriptEntry(
                        author = TranscriptAuthor.ACTION,
                        text = msg,
                        actionBadge = if (sent) "REPLY SENT" else "REPLY FAILED",
                        isActionSuccess = sent,
                        permissionActionTarget = if (!sent) PermissionType.NOTIFICATION_ACCESS else null
                    )
                )
                voiceEngine.speak(msg)
            }
            pending.actionType == ActionType.MAKE_CALL -> {
                val report = actionExecutor.placePhoneCall(pending.target)
                appendEntry(
                    TranscriptEntry(
                        author = TranscriptAuthor.ACTION,
                        text = report.statusMessage,
                        actionBadge = report.badgeLabel,
                        isActionSuccess = report.success,
                        permissionActionTarget = report.missingPermission
                    )
                )
                voiceEngine.speak(report.statusMessage)
            }
            else -> {
                val report = actionExecutor.execute(
                    AssistantActionCommand(
                        actionType = pending.actionType,
                        target = pending.target,
                        textInput = pending.messageBody,
                        pressSend = true
                    ),
                    _config.value
                )
                appendEntry(
                    TranscriptEntry(
                        author = TranscriptAuthor.ACTION,
                        text = report.statusMessage,
                        actionBadge = report.badgeLabel,
                        isActionSuccess = report.success,
                        permissionActionTarget = report.missingPermission
                    )
                )
                voiceEngine.speak(report.statusMessage)
            }
        }
    }

    fun dismissPendingAction() {
        _pendingConfirmation.value = null
        val msg = "বাতিল করা হয়েছে।"
        appendEntry(TranscriptEntry(author = TranscriptAuthor.ASSISTANT, text = msg))
        voiceEngine.speak(msg)
    }

    private fun handleIncomingMessageNotification(incoming: com.example.service.IncomingMessageNotification) {
        val cfg = _config.value
        if (!cfg.smartAutoReplyEnabled) return
        if (incoming.isGroupChat && !cfg.groupChatReplyEnabled) {
            DiagnosticLogBus.log("SmartReply", "Skipped group message from ${incoming.senderName}")
            return
        }

        viewModelScope.launch {
            try {
                val draft = geminiBrain.draftSmartReply(cfg, incoming)
                if (cfg.autoSendReplies && incoming.hasReplyAction) {
                    val sent = NotificationBridge.sendReply(incoming.key, draft)
                    appendEntry(
                        TranscriptEntry(
                            author = TranscriptAuthor.ACTION,
                            text = if (sent) {
                                "${incoming.senderName} (${incoming.appLabel})-কে অটো-রিপ্লাই পাঠানো হয়েছে: \"$draft\""
                            } else {
                                "${incoming.senderName}-এর মেসেজে অটো-রিপ্লাই পাঠানো যায়নি।"
                            },
                            actionBadge = if (sent) "AUTO-REPLY SENT" else "REPLY ERROR",
                            isActionSuccess = sent
                        )
                    )
                } else {
                    val promptText = "${incoming.senderName} (${incoming.appLabel}): \"${incoming.messageText}\"\nপ্রস্তাবিত উত্তর: \"$draft\""
                    _pendingConfirmation.value = PendingActionConfirmation(
                        title = "স্মার্ট রিপ্লাই • ${incoming.senderName}",
                        previewText = promptText,
                        actionType = ActionType.SEND_MESSAGE_REPLY,
                        target = incoming.senderName,
                        messageBody = draft,
                        notificationKey = incoming.key
                    )
                    appendEntry(
                        TranscriptEntry(
                            author = TranscriptAuthor.ACTION,
                            text = promptText,
                            actionBadge = "SMART REPLY DRAFT",
                            isActionSuccess = true
                        )
                    )
                    voiceEngine.speak("${incoming.senderName} লিখেছে: ${incoming.messageText}। আমি কি উত্তর পাঠাবো: $draft?")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                DiagnosticLogBus.log("SmartReply", "Smart reply generation failed: ${e.message}", isError = true)
            }
        }
    }

    private fun appendEntry(entry: TranscriptEntry) {
        _transcript.value = (_transcript.value + entry).takeLast(80)
    }

    override fun onCleared() {
        voiceEngine.destroy()
        geminiBrain.disconnectLiveStream()
        super.onCleared()
    }
}
