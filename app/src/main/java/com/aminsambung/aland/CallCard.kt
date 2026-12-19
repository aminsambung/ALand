package com.aminsambung.aland

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.telecom.TelecomManager
import android.text.TextUtils
import android.util.TypedValue
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import android.widget.LinearLayout
import android.widget.TextView

/** Banner panggilan masuk: avatar, nama, tombol tolak (merah) dan Jawab (hijau). Geser ke atas untuk menyembunyikan. */
class CallCard(private val ctx: Context, private val wm: WindowManager) {
    private var view: LinearLayout? = null

    private fun dp(v: Int) = ctx.dp(v)

    private fun label(sp: Float, color: Int, bold: Boolean) = TextView(ctx).apply {
        setTextColor(color); setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun statusBarH(): Int {
        val id = ctx.resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) ctx.resources.getDimensionPixelSize(id) else dp(24)
    }

    fun show(info: CallInfo, onHide: () -> Unit) {
        dismissNow()
        val dark = 0xFF000000.toInt()
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = GradientDrawable().apply {
                setColor(dark); cornerRadius = dp(36).toFloat(); setStroke(dp(1), 0x33FFFFFF)
            }
        }
        val av = label(18f, Color.WHITE, true).apply {
            text = info.name.take(1).uppercase(); gravity = Gravity.CENTER
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xFFFF8A65.toInt()) }
        }
        root.addView(av, LinearLayout.LayoutParams(dp(44), dp(44)))

        val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        col.addView(label(12f, 0xFFB0B0B0.toInt(), false).apply { text = "Panggilan masuk" })
        col.addView(label(17f, Color.WHITE, true).apply {
            text = info.name; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
        })
        root.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(12) })

        val decline = label(20f, Color.WHITE, true).apply {
            text = "✕"; gravity = Gravity.CENTER
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xFFFF3B30.toInt()) }
            setOnClickListener { declineCall(info); dismiss() }
        }
        root.addView(decline, LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginStart = dp(8) })

        val answer = label(15f, Color.WHITE, true).apply {
            text = "Jawab"; gravity = Gravity.CENTER
            setPadding(dp(20), 0, dp(20), 0)
            background = GradientDrawable().apply { setColor(0xFF30D158.toInt()); cornerRadius = dp(24).toFloat() }
            setOnClickListener { answerCall(info); dismiss() }
        }
        root.addView(answer, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(48)).apply { marginStart = dp(8) })

        val gd = GestureDetector(ctx, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
                if (vy < -400f) { dismiss(); onHide(); return true }
                return false
            }
        })
        root.setOnTouchListener { _, ev -> gd.onTouchEvent(ev) }

        val screenW = ctx.resources.displayMetrics.widthPixels
        val p = WindowManager.LayoutParams(
            minOf(screenW - dp(24), dp(420)), WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = statusBarH() + dp(2) }
        try { wm.addView(root, p) } catch (e: Exception) { return }
        view = root
        root.translationY = -dp(90).toFloat(); root.alpha = 0f
        root.animate().translationY(0f).alpha(1f).setDuration(320)
            .setInterpolator(OvershootInterpolator(1.0f)).start()
    }

    private fun hasAnswerPerm() = Build.VERSION.SDK_INT >= 26 &&
        ctx.checkSelfPermission(Manifest.permission.ANSWER_PHONE_CALLS) == PackageManager.PERMISSION_GRANTED

    private fun answerCall(info: CallInfo) {
        var done = false
        if (hasAnswerPerm()) {
            try {
                (ctx.getSystemService(Context.TELECOM_SERVICE) as TelecomManager).acceptRingingCall()
                done = true
            } catch (_: Exception) {}
        }
        if (!done) try { info.answer?.send() } catch (_: Exception) {}
    }

    private fun declineCall(info: CallInfo) {
        var done = false
        if (hasAnswerPerm() && Build.VERSION.SDK_INT >= 28) {
            try {
                (ctx.getSystemService(Context.TELECOM_SERVICE) as TelecomManager).endCall()
                done = true
            } catch (_: Exception) {}
        }
        if (!done) try { info.decline?.send() } catch (_: Exception) {}
    }

    fun dismiss() {
        val v = view ?: return
        view = null
        v.animate().translationY(-dp(70).toFloat()).alpha(0f).setDuration(200)
            .withEndAction { try { wm.removeView(v) } catch (_: Exception) {} }.start()
    }

    private fun dismissNow() {
        val v = view ?: return
        view = null
        v.animate().cancel()
        try { wm.removeView(v) } catch (_: Exception) {}
    }

    fun destroy() { dismissNow() }
}
