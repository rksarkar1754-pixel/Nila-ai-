package com.example.service

import android.app.Notification
import android.app.RemoteInput
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.util.concurrent.ConcurrentHashMap

class NilaNotificationListenerService : NotificationListenerService() {

    private data class CachedReplyAction(
        val action: Notification.Action,
        val remoteInputs: Array<RemoteInput>
    )

    private val replyCache = ConcurrentHashMap<String, CachedReplyAction>()

    private val messagingPackages = setOf(
        "com.whatsapp",
        "com.whatsapp.w4b",
        "com.facebook.orca",
        "org.telegram.messenger",
        "com.instagram.android",
        "com.google.android.apps.messaging",
        "com.android.mms",
        "com.viber.voip",
        "com.discord"
    )

    override fun onListenerConnected() {
        super.onListenerConnected()
        NotificationBridge.attach(this)
    }

    override fun onListenerDisconnected() {
        NotificationBridge.detach()
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null || sbn.packageName == packageName) return
        val notification = sbn.notification ?: return

        val actions = notification.actions.orEmpty()
        val replyAction = actions.firstOrNull { action ->
            action.remoteInputs?.isNotEmpty() == true
        }

        val isMessagingApp = sbn.packageName in messagingPackages ||
            notification.category == Notification.CATEGORY_MESSAGE ||
            replyAction != null

        if (!isMessagingApp) return

        val extras = notification.extras ?: Bundle.EMPTY
        val sender = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim()
            ?: extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()

        if (sender.isBlank() || text.isBlank()) return

        // Ignore summary notifications that don't have actionable reply
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0 && replyAction == null) return

        val convTitle = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()?.trim()
        val isGroup = extras.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, false) ||
            (!convTitle.isNullOrBlank() && convTitle != sender)

        if (replyAction != null && replyAction.remoteInputs != null) {
            replyCache[sbn.key] = CachedReplyAction(replyAction, replyAction.remoteInputs)
        }

        val appLabel = try {
            val ai = packageManager.getApplicationInfo(sbn.packageName, 0)
            packageManager.getApplicationLabel(ai).toString()
        } catch (_: Exception) {
            sbn.packageName
        }

        DiagnosticLogBus.log(
            "NotificationListener",
            "Message from $sender via $appLabel (group=$isGroup, replyable=${replyAction != null})"
        )

        NotificationBridge.emitIncomingMessage(
            IncomingMessageNotification(
                key = sbn.key,
                packageName = sbn.packageName,
                appLabel = appLabel,
                senderName = sender,
                messageText = text,
                isGroupChat = isGroup,
                conversationTitle = convTitle,
                hasReplyAction = replyAction != null
            )
        )
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        sbn?.key?.let { replyCache.remove(it) }
    }

    fun sendRemoteInputReply(notificationKey: String, replyText: String): Boolean {
        val cached = replyCache[notificationKey] ?: return false
        return try {
            val intent = Intent()
            val bundle = Bundle()
            for (remoteInput in cached.remoteInputs) {
                bundle.putCharSequence(remoteInput.resultKey, replyText)
            }
            RemoteInput.addResultsToIntent(cached.remoteInputs, intent, bundle)
            cached.action.actionIntent.send(this, 0, intent)
            DiagnosticLogBus.log("NotificationListener", "Sent RemoteInput reply: $replyText")
            true
        } catch (e: Exception) {
            DiagnosticLogBus.log("NotificationListener", "RemoteInput send failed: ${e.message}", isError = true)
            false
        }
    }
}
