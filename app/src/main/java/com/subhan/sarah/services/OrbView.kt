package com.subhan.sarah.services

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import android.view.animation.LinearInterpolator
import com.subhan.sarah.core.SarahState
import kotlin.math.PI
import kotlin.math.sin

/** Lightweight Canvas version of Sarah's orb for the floating overlay (no Compose needed in a Service). */
class OrbView(context: Context) : View(context) {

    var state: SarahState = SarahState.Idle
        set(value) {
            field = value
            invalidate()
        }

    var amplitude: Float = 0f

    private var t = 0f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val oval = RectF()

    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1800
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            t = it.animatedFraction
            invalidate()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        animator.start()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }

    private fun tint(): Int = when (state) {
        SarahState.Idle -> Color.parseColor("#00E5FF")
        SarahState.Listening -> Color.parseColor("#00FFC6")
        SarahState.Thinking -> Color.parseColor("#8C6CFF")
        SarahState.Speaking -> Color.parseColor("#40C4FF")
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val base = minOf(width, height) / 2f * 0.55f
        val color = tint()
        val wave = sin(t * 2 * PI).toFloat()

        val scale = when (state) {
            SarahState.Idle -> 1f + 0.06f * wave
            SarahState.Listening -> 1f + 0.25f * amplitude
            SarahState.Thinking -> 1f
            SarahState.Speaking -> 1f + 0.08f * sin(t * 4 * PI).toFloat()
        }
        val r = base * scale

        // glow
        paint.shader = RadialGradient(
            cx, cy, base * 1.8f,
            intArrayOf(withAlpha(color, 110), withAlpha(color, 0)), null, Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, base * 1.8f, paint)

        // core
        paint.shader = RadialGradient(
            cx - r * 0.3f, cy - r * 0.3f, r * 1.4f,
            intArrayOf(Color.WHITE, color, Color.parseColor("#0A0E17")), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, r, paint)
        paint.shader = null

        // ring
        ringPaint.color = withAlpha(color, 230)
        ringPaint.strokeWidth = base * 0.12f
        val rr = base * 1.3f
        oval.set(cx - rr, cy - rr, cx + rr, cy + rr)
        when (state) {
            SarahState.Thinking -> canvas.drawArc(oval, t * 360f, 100f, false, ringPaint)
            SarahState.Listening -> {
                ringPaint.color = withAlpha(color, (200 * (1f - t)).toInt())
                canvas.drawCircle(cx, cy, base * (1f + 0.6f * t), ringPaint)
            }
            else -> {
                ringPaint.color = withAlpha(color, 120)
                canvas.drawCircle(cx, cy, rr, ringPaint)
            }
        }
    }

    private fun withAlpha(c: Int, a: Int): Int = Color.argb(a.coerceIn(0, 255), Color.red(c), Color.green(c), Color.blue(c))
}
