package com.subhan.sarah.core

import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle
import com.subhan.sarah.services.SarahAccessibilityService
import kotlinx.coroutines.delay
import java.util.concurrent.ConcurrentHashMap

data class IncomingMessage(
    val key: String,
    val packageName: String,
    val appLabel: String,
    val sender: String,
    val text: String,
    val time: Long = System.currentTimeMillis()
)

/** Everything needed to answer a notification: inline-reply action and/or the "open chat" intent. */
class ReplyHandle(
    val replyIntent: PendingIntent?,
    val remoteInputs: Array<RemoteInput>?,
    val contentIntent: PendingIntent?
)

/** Shared state between the NotificationListenerService and Sarah's brain. */
object NotificationHub {

    @Volatile
    var pending: IncomingMessage? = null
        private set

    private val handles = ConcurrentHashMap<String, ReplyHandle>()

    fun register(message: IncomingMessage, handle: ReplyHandle) {
        handles[message.key] = handle
        pending = message
        if (handles.size > 40) {
            handles.keys.take(handles.size - 40).forEach { handles.remove(it) }
        }
    }

    fun clearPending() {
        pending = null
    }

    /**
     * Sends [text] as a reply to the pending message. First tries the notification's inline-reply
     * action (silent, no UI). If that is unavailable/expired, opens the chat and types + sends via
     * the Accessibility Service.
     */
    suspend fun sendReply(context: Context, text: String): Result<String> {
        val msg = pending ?: return Result.failure(IllegalStateException("There is no pending message to reply to."))
        val handle = handles[msg.key]

        if (handle?.replyIntent != null && !handle.remoteInputs.isNullOrEmpty()) {
            try {
                val inputs = handle.remoteInputs
                val bundle = Bundle()
                inputs.forEach { bundle.putCharSequence(it.resultKey, text) }
                val intent = Intent()
                RemoteInput.addResultsToIntent(inputs, intent, bundle)
                handle.replyIntent.send(context, 0, intent)
                pending = null
                return Result.success("Reply sent to ${msg.sender} on ${msg.appLabel}.")
            } catch (e: PendingIntent.CanceledException) {
                // fall through to accessibility fallback
            } catch (e: Exception) {
                // fall through
            }
        }

        val svc = SarahAccessibilityService.instance
        val open = handle?.contentIntent
        if (svc != null && open != null) {
            try {
                open.send()
                delay(2200)
                if (svc.typeAndSend(text)) {
                    pending = null
                    return Result.success("Reply sent to ${msg.sender} on ${msg.appLabel}.")
                }
            } catch (e: Exception) {
                return Result.failure(e)
            }
        }
        return Result.failure(
            IllegalStateException("Couldn't send the reply: the notification expired and Accessibility automation is unavailable.")
        )
    }
}
