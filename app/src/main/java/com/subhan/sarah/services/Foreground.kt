package com.subhan.sarah.services

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.subhan.sarah.MainActivity
import com.subhan.sarah.R
import com.subhan.sarah.core.Perms
import com.subhan.sarah.data.AppSettings

object Foreground {
    const val CHANNEL_ID = "sarah_service"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(CHANNEL_ID, "Sarah background service", NotificationManager.IMPORTANCE_LOW)
                ch.description = "Keeps Sarah listening for her wake word and ready to help."
                ch.setShowBadge(false)
                nm.createNotificationChannel(ch)
            }
        }
    }

    fun notification(context: Context, text: String): Notification {
        ensureChannel(context)
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Sarah is active")
            .setContentText(text)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(open)
            .build()
    }

    /** Calls startForeground with the right service type for the running API level. */
    @android.annotation.SuppressLint("NewApi")
    fun start(service: Service, id: Int, notification: Notification, type: Int, minSdkForType: Int) {
        if (Build.VERSION.SDK_INT >= minSdkForType) service.startForeground(id, notification, type)
        else service.startForeground(id, notification)
    }
}

/** Starts/stops Sarah's foreground services according to the current settings. */
object ServiceController {

    fun sync(context: Context, s: AppSettings) {
        val app = context.applicationContext
        val needWake = (s.wakeWordEnabled || s.handsFree) && Perms.mic(app)
        toggle(app, WakeWordService::class.java, needWake)
        toggle(app, OverlayService::class.java, s.floatingOrb && Perms.overlay(app))
    }

    private fun toggle(app: Context, cls: Class<*>, on: Boolean) {
        try {
            val intent = Intent(app, cls)
            if (on) ContextCompat.startForegroundService(app, intent) else app.stopService(intent)
        } catch (t: Throwable) {
            // e.g. ForegroundServiceStartNotAllowedException when the app is in the background.
            android.util.Log.w("Sarah", "Could not toggle ${cls.simpleName}: ${t.message}")
        }
    }
}
