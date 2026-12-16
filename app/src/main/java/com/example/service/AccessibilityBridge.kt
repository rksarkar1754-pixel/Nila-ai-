package com.example.service

import com.example.data.RawLogEntry
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference

object DiagnosticLogBus {
    private val _logs = MutableStateFlow<List<RawLogEntry>>(emptyList())
    val logs: StateFlow<List<RawLogEntry>> = _logs.asStateFlow()

    fun log(tag: String, message: String, isError: Boolean = false) {
        val entry = RawLogEntry(tag = tag, message = message, isError = isError)
        _logs.value = (_logs.value + entry).takeLast(120)
    }

    fun clear() {
        _logs.value = emptyList()
    }
}

object AccessibilityBridge {
    private var serviceRef: WeakReference<NilaAccessibilityService>? = null

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val _activePackage = MutableStateFlow("")
    val activePackage: StateFlow<String> = _activePackage.asStateFlow()

    fun attach(service: NilaAccessibilityService) {
        serviceRef = WeakReference(service)
        _isConnected.value = true
        DiagnosticLogBus.log("Accessibility", "NilaAccessibilityService connected")
    }

    fun detach() {
        serviceRef = null
        _isConnected.value = false
        DiagnosticLogBus.log("Accessibility", "NilaAccessibilityService disconnected")
    }

    fun updateActivePackage(packageName: String) {
        if (packageName.isNotBlank()) {
            _activePackage.value = packageName
        }
    }

    fun serviceOrNull(): NilaAccessibilityService? = serviceRef?.get()
}

data class IncomingMessageNotification(
    val key: String,
    val packageName: String,
    val appLabel: String,
    val senderName: String,
    val messageText: String,
    val isGroupChat: Boolean,
    val conversationTitle: String? = null,
    val hasReplyAction: Boolean = false
)

object NotificationBridge {
    private var listenerRef: WeakReference<NilaNotificationListenerService>? = null

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val _incomingMessages = MutableSharedFlow<IncomingMessageNotification>(extraBufferCapacity = 16)
    val incomingMessages: SharedFlow<IncomingMessageNotification> = _incomingMessages.asSharedFlow()

    fun attach(service: NilaNotificationListenerService) {
        listenerRef = WeakReference(service)
        _isConnected.value = true
        DiagnosticLogBus.log("NotificationListener", "NilaNotificationListenerService connected")
    }

    fun detach() {
        listenerRef = null
        _isConnected.value = false
        DiagnosticLogBus.log("NotificationListener", "NilaNotificationListenerService disconnected")
    }

    fun emitIncomingMessage(message: IncomingMessageNotification) {
        _incomingMessages.tryEmit(message)
    }

    fun sendReply(notificationKey: String, replyText: String): Boolean {
        return listenerRef?.get()?.sendRemoteInputReply(notificationKey, replyText) ?: false
    }
}
