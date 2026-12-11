package com.subhan.sarah.services

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.speech.SpeechRecognizer
import com.subhan.sarah.SarahApp
import com.subhan.sarah.core.Perms
import com.subhan.sarah.core.SarahState
import com.subhan.sarah.core.WakeWord
import com.subhan.sarah.data.AppSettings
import com.subhan.sarah.voice.SpeechInput
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Foreground (microphone) service that keeps Sarah listening for the wake word ("Hey Sarah" by default).
 * While the engine is busy (listening / thinking / speaking) or hands-free mode is on, the wake
 * recognizer is paused so the microphone is never used by two recognizers at once.
 */
class WakeWordService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var speech: SpeechInput
    private var restartJob: Job? = null

    private var wakeListening = false
    private var lastState = SarahState.Idle
    private var lastSettings: AppSettings? = null
    private var lastNotificationText = ""

    private val listener = object : SpeechInput.Listener {
        override fun onFinal(text: String) {
            val s = lastSettings ?: return
            val remainder = WakeWord.find(text, s.wakeWord)
            if (remainder != null) {
                wakeListening = false
                speech.stop()
                SarahApp.instance.engine.onWakeTriggered(remainder)
                // Safety net: if the engine ends up Idle again without a state change, resume listening.
                scope.launch {
                    delay(2000)
                    evaluate()
                }
            } else {
                restart(250)
            }
        }

        override fun onError(code: Int) {
            when (code) {
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> wakeListening = false
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> restart(1500)
                else -> restart(400)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        speech = SpeechInput(this)
        goForeground("Listening for your wake word")
        val app = SarahApp.instance
        scope.launch {
            combine(app.engine.state, app.settings.flow) { st, s -> st to s }.collect { (st, s) ->
                lastState = st
                lastSettings = s
                updateNotification(s)
                evaluate()
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Must re-post startForeground for every startForegroundService() call.
        goForeground(lastNotificationText.ifBlank { "Listening for your wake word" })
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        restartJob?.cancel()
        speech.stop()
        scope.cancel()
        super.onDestroy()
    }

    // ---- Wake loop -----------------------------------------------------------------------

    private fun evaluate() {
        val s = lastSettings ?: return
        val shouldListen = s.wakeWordEnabled && !s.handsFree && lastState == SarahState.Idle && Perms.mic(this)
        if (shouldListen && !wakeListening) {
            wakeListening = true
            speech.start(s.speechLang, listener)
        } else if (!shouldListen && wakeListening) {
            wakeListening = false
            restartJob?.cancel()
            speech.stop()
        }
    }

    private fun restart(delayMs: Long) {
        if (!wakeListening) return
        speech.stop()
        restartJob?.cancel()
        restartJob = scope.launch {
            delay(delayMs)
            val s = lastSettings
            if (wakeListening && s != null) speech.start(s.speechLang, listener)
        }
    }

    // ---- Notification ---------------------------------------------------------------------

    private fun goForeground(text: String) {
        lastNotificationText = text
        Foreground.start(
            this, 1001, Foreground.notification(this, text),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE, 30
        )
    }

    private fun updateNotification(s: AppSettings) {
        val text = when {
            s.handsFree -> "Hands-free mode is on"
            s.wakeWordEnabled -> "Listening for \"${s.wakeWord}\""
            else -> "Ready"
        }
        if (text == lastNotificationText) return
        lastNotificationText = text
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(1001, Foreground.notification(this, text))
    }
}
