package com.subhan.sarah.services

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import com.subhan.sarah.SarahApp
import com.subhan.sarah.core.Perms
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Draws a draggable mini Sarah orb above other apps. Tap = talk / stop (same as the main orb). */
class OverlayService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var windowManager: WindowManager? = null
    private var orb: OrbView? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        goForeground()
        if (!Perms.overlay(this)) {
            stopSelf()
            return
        }
        addOrb()
        val engine = SarahApp.instance.engine
        scope.launch { engine.state.collect { orb?.state = it } }
        scope.launch { engine.amplitude.collect { orb?.amplitude = it } }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        goForeground()
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        orb?.let { runCatching { windowManager?.removeView(it) } }
        orb = null
        super.onDestroy()
    }

    private fun goForeground() {
        Foreground.start(
            this, 1002, Foreground.notification(this, "Floating Sarah orb is on"),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE, 34
        )
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun addOrb() {
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        windowManager = wm
        val density = resources.displayMetrics.density
        val size = (72 * density).toInt()

        val params = WindowManager.LayoutParams(
            size, size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (16 * density).toInt()
            y = (240 * density).toInt()
        }

        val view = OrbView(this)
        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var moved = false
        val slop = 10 * density

        view.setOnTouchListener { v, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.rawX
                    downY = ev.rawY
                    startX = params.x
                    startY = params.y
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = ev.rawX - downX
                    val dy = ev.rawY - downY
                    if (abs(dx) > slop || abs(dy) > slop) moved = true
                    if (moved) {
                        params.x = startX + dx.toInt()
                        params.y = startY + dy.toInt()
                        wm.updateViewLayout(v, params)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        v.performClick()
                        SarahApp.instance.engine.orbTap()
                    }
                    true
                }
                else -> false
            }
        }
        wm.addView(view, params)
        orb = view
    }
}
