package com.aminsambung.aland

import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Outline
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.text.InputType
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.util.TypedValue
import android.view.GestureDetector
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs

/**
 * Kartu notifikasi kaca ala OneUI 10:
 * - kartu putih tembus pandang + tepi bercahaya, turun dari atas dengan animasi membal
 * - avatar (huruf / ikon besar) + badge ikon aplikasi
 * - tombol "Reply" melebar jadi kolom balas + tombol kirim, lalu berubah jadi centang
 * - tanpa aksi balas: tampil sebagai kapsul
 * - geser ke atas untuk menutup, ketuk untuk membuka notifikasi
 */
class NotifCard(
    private val ctx: Context,
    private val wm: WindowManager,
    private val handler: Handler
) {
    private var view: LinearLayout? = null
    private var lp: WindowManager.LayoutParams? = null
    private var data: NotifData? = null
    private var replyMode = false
    private var sent = false
    private val dismissRun = Runnable { dismiss() }
    private val palette = intArrayOf(
        0xFFB9A7FF.toInt(), 0xFF8FD9B6.toInt(), 0xFFFFB98A.toInt(),
        0xFF8DB8FF.toInt(), 0xFFFF9EB0.toInt()
    )
    private val oval = object : ViewOutlineProvider() {
        override fun getOutline(v: View, o: Outline) { o.setOval(0, 0, v.width, v.height) }
    }

    private fun dp(v: Int) = ctx.dp(v)
    private fun imm() = ctx.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager

    private fun tv(sp: Float, color: Int, bold: Boolean = false) = TextView(ctx).apply {
        setTextColor(color); setTextSize(TypedValue.COMPLEX_UNIT_SP, sp * Prefs.int(ctx, "textScale", 100) / 100f)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun pillBg(fill: Int, stroke: Int, r: Float) = GradientDrawable().apply {
        setColor(fill); cornerRadius = r; setStroke(dp(1), stroke)
    }

    private fun circle(color: Int) = GradientDrawable().apply {
        shape = GradientDrawable.OVAL; setColor(color)
    }

    private fun statusBarH(): Int {
        val id = ctx.resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) ctx.resources.getDimensionPixelSize(id) else dp(24)
    }

    private fun avatar(d: NotifData): View {
        val box = FrameLayout(ctx)
        val size = dp(44)
        val big: View = if (d.icon != null) {
            ImageView(ctx).apply {
                setImageDrawable(d.icon); scaleType = ImageView.ScaleType.CENTER_CROP
                outlineProvider = oval; clipToOutline = true
            }
        } else {
            tv(18f, Color.WHITE, true).apply {
                text = d.title.take(1).uppercase(); gravity = Gravity.CENTER
                background = circle(palette[abs(d.title.hashCode()) % palette.size])
            }
        }
        box.addView(big, FrameLayout.LayoutParams(size, size, Gravity.TOP or Gravity.START))
        val badge = ImageView(ctx).apply {
            try { setImageDrawable(ctx.packageManager.getApplicationIcon(d.pkg)) } catch (_: Exception) {}
            setPadding(dp(2), dp(2), dp(2), dp(2))
            background = circle(Color.WHITE)
            outlineProvider = oval; clipToOutline = true
        }
        box.addView(badge, FrameLayout.LayoutParams(dp(20), dp(20), Gravity.BOTTOM or Gravity.END))
        return box
    }

    fun show(d: NotifData) {
        removeNow()
        data = d; replyMode = false; sent = false
        val hasReply = d.reply != null || d.demo
        val screenW = ctx.resources.displayMetrics.widthPixels
        val w = minOf(screenW - dp(24), dp(420))
        val radius = dp(if (hasReply) 32 else 36).toFloat()
        val dark = 0xFF1C1C1E.toInt()
        val gray = 0xFF6B6B70.toInt()
        val wrap = LinearLayout.LayoutParams.WRAP_CONTENT
        val match = LinearLayout.LayoutParams.MATCH_PARENT

        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0xCCFFFFFF.toInt(), 0x99FFFFFF.toInt())
            ).apply { cornerRadius = radius; setStroke(dp(2), 0xE6FFFFFF.toInt()) }
        }

        val header = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        header.addView(avatar(d), LinearLayout.LayoutParams(dp(48), dp(48)))
        val texts = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        val sb = SpannableStringBuilder(d.title)
        sb.setSpan(StyleSpan(Typeface.BOLD), 0, d.title.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        val st = sb.length
        sb.append("  now")
        sb.setSpan(ForegroundColorSpan(gray), st, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        sb.setSpan(RelativeSizeSpan(0.8f), st, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        texts.addView(tv(15f, dark).apply { text = sb; maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
        if (d.text.isNotBlank()) {
            texts.addView(tv(14f, dark).apply {
                text = d.text; maxLines = if (hasReply) Prefs.int(ctx, "cardLines", 2) else 1; ellipsize = TextUtils.TruncateAt.END
            })
        }
        header.addView(texts, LinearLayout.LayoutParams(0, wrap, 1f).apply { marginStart = dp(12) })
        card.addView(header, LinearLayout.LayoutParams(match, wrap))

        if (hasReply) {
            val actions = FrameLayout(ctx)
            val replyBtn = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
                setPadding(dp(22), 0, dp(22), 0)
                background = pillBg(0x66FFFFFF, 0xB3FFFFFF.toInt(), dp(22).toFloat())
                addView(tv(15f, dark, true).apply { text = "↩  Reply" })
            }
            val edit = EditText(ctx).apply {
                hint = "Reply..."; setHintTextColor(0xFF8E8E93.toInt()); setTextColor(dark)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f * Prefs.int(ctx, "textScale", 100) / 100f)
                setSingleLine(true)
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                imeOptions = EditorInfo.IME_ACTION_SEND
                background = pillBg(0x80FFFFFF.toInt(), 0xB3FFFFFF.toInt(), dp(22).toFloat())
                setPadding(dp(16), 0, dp(16), 0)
            }
            val sendBtn = tv(20f, 0xFF5B4BDB.toInt(), true).apply {
                text = "→"; gravity = Gravity.CENTER
                background = circle(0x80FFFFFF.toInt())
            }
            val replyRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL or Gravity.END
                visibility = View.GONE
            }
            replyRow.addView(edit, LinearLayout.LayoutParams(0, dp(44), 1f))
            replyRow.addView(sendBtn, LinearLayout.LayoutParams(dp(44), dp(44)).apply { marginStart = dp(8) })
            val btnRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
            btnRow.addView(replyBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(44)))
            if (d.markRead != null || d.demo) {
                val markBtn = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
                    setPadding(dp(16), 0, dp(16), 0)
                    background = pillBg(0x66FFFFFF, 0xB3FFFFFF.toInt(), dp(22).toFloat())
                    addView(tv(13f, dark, true).apply { text = "Tandai dibaca" })
                    setOnClickListener {
                        try { d.markRead?.actionIntent?.send() } catch (_: Exception) {}
                        dismiss()
                    }
                }
                btnRow.addView(markBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(44)).apply { marginStart = dp(8) })
            }
            actions.addView(btnRow, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, dp(44)))
            actions.addView(replyRow, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, dp(44)))
            card.addView(actions, LinearLayout.LayoutParams(match, dp(44)).apply { topMargin = dp(10) })

            replyBtn.setOnClickListener { enterReply(btnRow, replyRow, edit) }
            sendBtn.setOnClickListener { sendReply(edit, sendBtn) }
            edit.setOnEditorActionListener { _, id, _ ->
                if (id == EditorInfo.IME_ACTION_SEND) { sendReply(edit, sendBtn); true } else false
            }
        }

        val gd = GestureDetector(ctx, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true
            override fun onSingleTapUp(e: MotionEvent): Boolean { openApp(); return true }
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
                if (vy < -400f) { dismiss(); return true }
                return false
            }
        })
        card.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_OUTSIDE -> { if (replyMode && !sent) dismiss(); true }
                MotionEvent.ACTION_DOWN -> { handler.removeCallbacks(dismissRun); gd.onTouchEvent(ev) }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val r = gd.onTouchEvent(ev)
                    if (!replyMode && view != null) handler.postDelayed(dismissRun, 2500)
                    r
                }
                else -> gd.onTouchEvent(ev)
            }
        }

        val p = WindowManager.LayoutParams(
            w, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = statusBarH() + dp(2)
            if (Build.VERSION.SDK_INT >= 31 && Prefs.bool(ctx, "cardBlur", false)) {
                flags = flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
                blurBehindRadius = dp(30)
            }
        }
        try { wm.addView(card, p) } catch (e: Exception) { return }
        view = card; lp = p

        card.translationY = -dp(90).toFloat(); card.alpha = 0f; card.scaleX = 0.92f
        card.animate().translationY(0f).alpha(1f).scaleX(1f)
            .setDuration(320).setInterpolator(OvershootInterpolator(1.0f)).start()
        if (Prefs.bool(ctx, "haptic", true)) card.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        handler.postDelayed(dismissRun, Prefs.int(ctx, "cardSec", 5) * 1000L)
    }

    private fun enterReply(replyBtn: View, replyRow: View, edit: EditText) {
        if (replyMode) return
        val v = view ?: return
        val p = lp ?: return
        replyMode = true
        handler.removeCallbacks(dismissRun)
        p.flags = (p.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()) or
            WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
        p.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING or
            WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
        try { wm.updateViewLayout(v, p) } catch (_: Exception) {}

        replyRow.visibility = View.VISIBLE
        replyRow.alpha = 0f
        replyRow.post {
            replyRow.pivotX = replyRow.width / 2f
            replyRow.scaleX = 0.35f
            replyRow.animate().alpha(1f).scaleX(1f).setDuration(280)
                .setInterpolator(OvershootInterpolator(0.6f)).start()
        }
        replyBtn.animate().alpha(0f).scaleX(0.5f).setDuration(150)
            .withEndAction { replyBtn.visibility = View.INVISIBLE }.start()
        edit.requestFocus()
        handler.postDelayed({ try { imm().showSoftInput(edit, 0) } catch (_: Exception) {} }, 250)
    }

    private fun sendReply(edit: EditText, sendBtn: TextView) {
        val t = edit.text.toString().trim()
        if (t.isEmpty() || sent) return
        sent = true
        val a = data?.reply
        if (a != null) {
            try {
                val ris = a.remoteInputs
                val i = Intent()
                val b = Bundle()
                for (ri in ris) b.putCharSequence(ri.resultKey, t)
                RemoteInput.addResultsToIntent(ris, i, b)
                a.actionIntent.send(ctx, 0, i)
            } catch (_: Exception) {}
        }
        try { imm().hideSoftInputFromWindow(edit.windowToken, 0) } catch (_: Exception) {}
        edit.pivotX = edit.width.toFloat()
        edit.animate().alpha(0f).scaleX(0.1f).setDuration(220)
            .withEndAction { edit.visibility = View.GONE }.start()
        sendBtn.text = "✓"
        sendBtn.animate().scaleX(1.2f).scaleY(1.2f).setDuration(120).withEndAction {
            sendBtn.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
        }.start()
        handler.postDelayed({ dismiss() }, 1000)
    }

    private fun openApp() {
        try { data?.contentIntent?.send() } catch (_: Exception) {}
        dismiss()
    }

    fun dismiss() {
        val v = view ?: return
        handler.removeCallbacks(dismissRun)
        try { imm().hideSoftInputFromWindow(v.windowToken, 0) } catch (_: Exception) {}
        view = null; lp = null
        v.animate().translationY(-dp(70).toFloat()).alpha(0f).scaleX(0.95f).setDuration(220)
            .withEndAction { try { wm.removeView(v) } catch (_: Exception) {} }.start()
    }

    private fun removeNow() {
        handler.removeCallbacks(dismissRun)
        val v = view ?: return
        view = null; lp = null
        v.animate().cancel()
        try { wm.removeView(v) } catch (_: Exception) {}
    }

    fun destroy() { removeNow() }
}
