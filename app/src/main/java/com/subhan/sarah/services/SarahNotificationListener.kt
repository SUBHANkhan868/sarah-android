package com.subhan.sarah.services

import android.app.Notification
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.subhan.sarah.SarahApp
import com.subhan.sarah.core.IncomingMessage
import com.subhan.sarah.core.NotificationHub
import com.subhan.sarah.core.ReplyHandle

/**
 * Watches incoming notifications in real time. WhatsApp (and other chat apps) messages are handed to
 * Sarah's engine, which announces them and asks Subhan before replying.
 */
class SarahNotificationListener : NotificationListenerService() {

    private val recent = LinkedHashMap<String, Long>()
    private val main = Handler(Looper.getMainLooper())

    private val watchedPackages = setOf(
        "com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger", "org.thoughtcrime.securesms",
        "com.facebook.orca", "com.google.android.apps.messaging", "com.samsung.android.messaging"
    )

    private val noise = Regex("^(\\d+ (new )?messages?.*|checking for new messages.*|whatsapp web.*|backup in progress.*)$", RegexOption.IGNORE_CASE)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        try {
            handle(sbn)
        } catch (_: Throwable) {
            // Never crash the listener because of a malformed third-party notification.
        }
    }

    @Suppress("DEPRECATION")
    private fun handle(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        val n = sbn.notification ?: return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        if (n.flags and Notification.FLAG_ONGOING_EVENT != 0) return
        val isChat = sbn.packageName in watchedPackages || n.category == Notification.CATEGORY_MESSAGE
        if (!isChat) return

        val extras = n.extras ?: return
        var sender = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        var text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()

        // MessagingStyle notifications carry the freshest message in EXTRA_MESSAGES.
        val msgs = extras.getParcelableArray(Notification.EXTRA_MESSAGES)
        val last = msgs?.lastOrNull() as? Bundle
        if (last != null) {
            last.getCharSequence("text")?.toString()?.takeIf { it.isNotBlank() }?.let { text = it }
            last.getCharSequence("sender")?.toString()?.takeIf { it.isNotBlank() && sender.isBlank() }?.let { sender = it }
        }

        if (text.isBlank() || sender.isBlank()) return
        if (sender.equals("WhatsApp", true) || noise.matches(text.trim())) return

        // De-duplicate (apps re-post the same notification when updating)
        val dedupe = "${sbn.key}|$text"
        val now = System.currentTimeMillis()
        synchronized(recent) {
            recent.entries.removeAll { now - it.value > 15_000 }
            if (recent.containsKey(dedupe)) return
            recent[dedupe] = now
        }

        val label = try {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName, 0)).toString()
        } catch (e: Exception) {
            sbn.packageName
        }

        val actions = n.actions.orEmpty()
        val replyAction = actions.firstOrNull { a ->
            !a.remoteInputs.isNullOrEmpty() && a.title?.toString()?.contains("reply", true) == true
        } ?: actions.firstOrNull { a -> !a.remoteInputs.isNullOrEmpty() }

        val message = IncomingMessage(
            key = sbn.key,
            packageName = sbn.packageName,
            appLabel = label,
            sender = sender,
            text = text
        )
        NotificationHub.register(
            message,
            ReplyHandle(
                replyIntent = replyAction?.actionIntent,
                remoteInputs = replyAction?.remoteInputs,
                contentIntent = n.contentIntent
            )
        )
        main.post { SarahApp.instance.engine.onIncomingMessage(message) }
    }
}
