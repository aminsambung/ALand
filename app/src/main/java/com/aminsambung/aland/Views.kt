package com.aminsambung.aland

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import kotlin.math.sin

/** Equalizer 5 batang, digambar ulang tiap frame (60 fps) selama [active]. */
class EqView(ctx: Context) : View(ctx) {
    var color: Int = Color.WHITE
    var active: Boolean = false
        set(v) {
            val was = field
            field = v
            if (v && !was) postInvalidateOnAnimation() else if (!v) invalidate()
        }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val phases = floatArrayOf(0f, 1.3f, 2.1f, 0.7f, 1.8f)

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        if (isVisible && active) postInvalidateOnAnimation()
    }

    override fun onDraw(c: Canvas) {
        val n = phases.size
        val w = width.toFloat()
        val h = height.toFloat()
        val bw = w / (n * 2f - 1f)
        paint.color = color
        paint.strokeWidth = bw
        val t = SystemClock.uptimeMillis() / 1000f
        for (i in 0 until n) {
            val amp = if (active) 0.25f + 0.75f * (0.5f + 0.5f * sin(t * (5f + i * 1.7f) + phases[i])) else 0.2f
            val bh = h * amp
            val x = bw / 2f + i * bw * 2f
            c.drawLine(x, (h - bh) / 2f, x, (h + bh) / 2f, paint)
        }
        if (active) postInvalidateOnAnimation()
    }
}

/** Seek bar bulat untuk musik. */
class SeekView(ctx: Context) : View(ctx) {
    private var p = 0f
    var progress: Float
        get() = p
        set(v) { if (!dragging) { p = v.coerceIn(0f, 1f); invalidate() } }
    var dragging = false
        private set
    var onSeek: ((Float) -> Unit)? = null
    var fillColor = Color.WHITE
    var trackColor = 0x44FFFFFF
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    override fun onDraw(c: Canvas) {
        val h = height.toFloat()
        val w = width.toFloat()
        val th = context.dp(4).toFloat()
        val cy = h / 2f
        paint.color = trackColor
        rect.set(0f, cy - th / 2f, w, cy + th / 2f)
        c.drawRoundRect(rect, th / 2f, th / 2f, paint)
        paint.color = fillColor
        rect.set(0f, cy - th / 2f, w * p, cy + th / 2f)
        c.drawRoundRect(rect, th / 2f, th / 2f, paint)
        if (dragging) c.drawCircle(w * p, cy, context.dp(6).toFloat(), paint)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                dragging = true
                p = (e.x / width).coerceIn(0f, 1f)
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> { p = (e.x / width).coerceIn(0f, 1f); invalidate() }
            MotionEvent.ACTION_UP -> { dragging = false; onSeek?.invoke(p); invalidate() }
            MotionEvent.ACTION_CANCEL -> { dragging = false; invalidate() }
        }
        return true
    }
}

/** Dial tidur: cincin progres + teks di tengah. */
class SleepView(ctx: Context) : View(ctx) {
    private var fraction = 0f
    private var big = ""
    private var small = ""
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND
    }
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val rect = RectF()

    fun set(f: Float, b: String, s: String) {
        fraction = f.coerceIn(0f, 1f); big = b; small = s; invalidate()
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val sw = context.dp(7).toFloat()
        rect.set(sw, sw, w - sw, height - sw)
        ring.strokeWidth = sw
        ring.color = 0x33FFFFFF
        c.drawArc(rect, 0f, 360f, false, ring)
        ring.color = 0xFF9D8CFF.toInt()
        c.drawArc(rect, -90f, 360f * fraction, false, ring)
        txt.color = 0xFFFFFFFF.toInt()
        txt.textSize = context.dp(17).toFloat()
        txt.isFakeBoldText = true
        c.drawText(big, w / 2f, height / 2f + context.dp(2), txt)
        txt.color = 0xFFB0B0B0.toInt()
        txt.isFakeBoldText = false
        txt.textSize = context.dp(10).toFloat()
        c.drawText(small, w / 2f, height / 2f + context.dp(16), txt)
    }
}
