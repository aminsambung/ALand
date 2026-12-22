package com.aminsambung.aland

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.max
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

/** Gambar baterai kecil dengan isi dan petir saat mengisi. */
class BatteryView(ctx: Context) : View(ctx) {
    private var level = 100
    private var charging = false
    private var tint = Color.WHITE
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val bolt = android.graphics.Path()

    fun set(l: Int, c: Boolean, t: Int) { level = l.coerceIn(0, 100); charging = c; tint = t; invalidate() }

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val nub = w * 0.09f
        val body = w - nub
        val sw = max(context.dp(1).toFloat(), 1f)
        // garis tepi
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = sw
        paint.color = (tint and 0x00FFFFFF) or 0xB3000000.toInt()
        rect.set(sw / 2f, sw / 2f, body - sw / 2f, h - sw / 2f)
        cv.drawRoundRect(rect, h * 0.28f, h * 0.28f, paint)
        // isi
        paint.style = Paint.Style.FILL
        paint.color = if (level <= 20 && !charging) 0xFFFF453A.toInt() else 0xFF30D158.toInt()
        val inset = sw * 2f
        val fillW = (body - inset * 2f) * level / 100f
        rect.set(inset, inset, inset + max(fillW, 1f), h - inset)
        cv.drawRoundRect(rect, h * 0.18f, h * 0.18f, paint)
        // kepala baterai
        paint.color = (tint and 0x00FFFFFF) or 0xB3000000.toInt()
        rect.set(body, h * 0.32f, w, h * 0.68f)
        cv.drawRoundRect(rect, nub / 2f, nub / 2f, paint)
        // petir
        if (charging) {
            val cx = body / 2f
            bolt.reset()
            bolt.moveTo(cx + h * 0.10f, h * 0.10f)
            bolt.lineTo(cx - h * 0.22f, h * 0.55f)
            bolt.lineTo(cx - h * 0.02f, h * 0.55f)
            bolt.lineTo(cx - h * 0.10f, h * 0.92f)
            bolt.lineTo(cx + h * 0.24f, h * 0.45f)
            bolt.lineTo(cx + h * 0.03f, h * 0.45f)
            bolt.close()
            paint.color = 0xFFFFFFFF.toInt()
            cv.drawPath(bolt, paint)
        }
    }
}

/** Deret tick ala timer espresso: tick terisi = sisa waktu. */
class TickView(ctx: Context) : View(ctx) {
    private var fraction = 1f
    private var color = Color.WHITE
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }

    fun set(f: Float, c: Int) { fraction = f.coerceIn(0f, 1f); color = c; invalidate() }

    override fun onDraw(cv: Canvas) {
        val n = 40
        val w = width.toFloat()
        val h = height.toFloat()
        val step = w / n
        paint.strokeWidth = step * 0.45f
        val filled = Math.round(fraction * n)
        for (i in 0 until n) {
            val th = if (i % 10 == 0) h else h * 0.65f
            val x = step * (i + 0.5f)
            paint.color = if (i < filled) color else 0x40FFFFFF
            cv.drawLine(x, (h - th) / 2f, x, (h + th) / 2f, paint)
        }
    }
}

/** Grafik batang berwarna (ungu ke pink) untuk 40 sampel terakhir. */
class GraphView(ctx: Context) : View(ctx) {
    private val n = 40
    private val data = FloatArray(n)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    fun push(v: Float) {
        System.arraycopy(data, 1, data, 0, n - 1)
        data[n - 1] = v
        invalidate()
    }

    fun peak(): Float = data.maxOrNull() ?: 0f

    private fun mix(a: Int, b: Int, t: Float): Int {
        val r = (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt()
        val g = (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt()
        val bl = (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt()
        return Color.rgb(r, g, bl)
    }

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val slot = w / n
        val bw = slot * 0.62f
        val top = max(peak(), 1024f)
        val minH = context.dp(3).toFloat()
        for (i in 0 until n) {
            val f = (data[i] / top).coerceIn(0f, 1f)
            val bh = max(minH, h * f)
            paint.color = mix(0xFF7C6CFF.toInt(), 0xFFFF4D9D.toInt(), f)
            val x = slot * i + (slot - bw) / 2f
            rect.set(x, h - bh, x + bw, h)
            cv.drawRoundRect(rect, bw / 2f, bw / 2f, paint)
        }
    }
}

/** Kalender bulan berjalan; hari ini ditandai lingkaran. */
class CalView(ctx: Context) : View(ctx) {
    var textColor = Color.WHITE
    var subColor = 0xFFB0B0B0.toInt()
    var accent = 0xFFFF453A.toInt()
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fmt = SimpleDateFormat("MMMM yyyy", Locale("id", "ID"))
    private val dows = arrayOf("M", "S", "S", "R", "K", "J", "S")

    override fun onDraw(c: Canvas) {
        val now = Calendar.getInstance()
        val today = now.get(Calendar.DAY_OF_MONTH)
        val first = (now.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, 1) }
        val startCol = first.get(Calendar.DAY_OF_WEEK) - 1
        val days = now.getActualMaximum(Calendar.DAY_OF_MONTH)
        val w = width.toFloat()
        val h = height.toFloat()
        val rowsN = (startCol + days + 6) / 7
        val titleH = h * 0.16f
        val rowH = (h - titleH) / (rowsN + 1)
        val cw = w / 7f

        p.textAlign = Paint.Align.LEFT
        p.color = textColor
        p.isFakeBoldText = true
        p.textSize = titleH * 0.7f
        c.drawText(fmt.format(now.time), 0f, titleH * 0.72f, p)

        p.textAlign = Paint.Align.CENTER
        p.isFakeBoldText = false
        p.textSize = rowH * 0.5f
        p.color = subColor
        for (i in 0..6) c.drawText(dows[i], cw * (i + 0.5f), titleH + rowH * 0.7f, p)

        for (d in 1..days) {
            val idx = startCol + d - 1
            val cx = cw * ((idx % 7) + 0.5f)
            val cy = titleH + rowH * ((idx / 7) + 1) + rowH * 0.5f
            if (d == today) {
                p.color = accent
                c.drawCircle(cx, cy, rowH * 0.45f, p)
                p.color = Color.WHITE
            } else p.color = textColor
            c.drawText(d.toString(), cx, cy + p.textSize * 0.35f, p)
        }
    }
}

/** Kapsul air bergelombang untuk pencatat minum. */
class WaterView(ctx: Context) : View(ctx) {
    var fraction = 0f
        set(v) { field = v.coerceIn(0f, 1f); invalidate() }
    var tint = 0xFF3AA0FF.toInt()
    var outline = Color.WHITE
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = android.graphics.Path()
    private val clip = android.graphics.Path()
    private val rect = RectF()

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        if (isVisible) postInvalidateOnAnimation()
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val r = w / 2f
        rect.set(0f, 0f, w, h)
        clip.reset()
        clip.addRoundRect(rect, r, r, android.graphics.Path.Direction.CW)
        c.save()
        c.clipPath(clip)
        val level = h * (1f - fraction)
        val t = SystemClock.uptimeMillis() / 600f
        path.reset()
        path.moveTo(0f, h)
        path.lineTo(0f, level)
        var x = 0f
        while (x <= w) {
            path.lineTo(x, level + sin(x / w * 6.28f + t) * context.dp(2))
            x += 2f
        }
        path.lineTo(w, h)
        path.close()
        paint.style = Paint.Style.FILL
        paint.color = tint
        c.drawPath(path, paint)
        c.restore()
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = context.dp(2).toFloat()
        paint.color = (outline and 0x00FFFFFF) or 0x80000000.toInt()
        rect.set(1f, 1f, w - 1f, h - 1f)
        c.drawRoundRect(rect, r, r, paint)
        postInvalidateOnAnimation()
    }
}
