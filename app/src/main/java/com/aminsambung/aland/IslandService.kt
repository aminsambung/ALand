package com.aminsambung.aland

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Outline
import android.graphics.PixelFormat
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.location.Geocoder
import android.location.LocationManager
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.TrafficStats
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.MediaStore
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Choreographer
import android.view.GestureDetector
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private const val GREEN = 0xFF30D158.toInt()
private const val BLUE = 0xFF64D2FF.toInt()
private const val ORANGE = 0xFFFF9F0A.toInt()
private const val PURPLE = 0xFF9D8CFF.toInt()
private const val PINK = 0xFFFF375F.toInt()
private const val DARK = 0xFF1C1C1E.toInt()

private const val PG_MUSIC = 0
private const val PG_TOOLS = 1
private const val PG_TIMER = 2
private const val PG_SLEEP = 3
private const val PG_NET = 4
private const val PG_CAL = 5
private const val PG_WATER = 6
private const val PG_PRAYER = 7

/** Satu "aktivitas" untuk pill utama (left/right) dan bubble kedua (bubble). */
private class Act(
    val tag: String,
    val left: String,
    val right: String,
    val rightColor: Int = Color.WHITE,
    val bubble: String = right,
    val bubbleColor: Int = Color.WHITE,
    val leftColor: Int = Color.WHITE,
    val eq: Boolean = false,
    val cover: Boolean = false,
    val battery: Boolean = false,
    val progress: Int = -1
)

class IslandService : Service() {

    // ---------- views ----------
    private lateinit var wm: WindowManager
    private lateinit var lp: WindowManager.LayoutParams
    private lateinit var lp2: WindowManager.LayoutParams
    private lateinit var root: FrameLayout
    private lateinit var bg: GradientDrawable
    private lateinit var bubble: TextView
    private lateinit var bgBubble: GradientDrawable
    private lateinit var pillRow: LinearLayout
    private lateinit var pillIcon: ImageView
    private lateinit var pillEq: EqView
    private lateinit var pillBat: BatteryView
    private lateinit var progBar: View
    private lateinit var leftTv: TextView
    private lateinit var rightTv: TextView
    private lateinit var panel: FrameLayout
    private lateinit var dotsTv: TextView
    private val pageViews = HashMap<Int, View>()
    private val mainTexts = ArrayList<TextView>()
    private val subTexts = ArrayList<TextView>()
    private val fills = ArrayList<GradientDrawable>()
    private val ctrlBtns = ArrayList<ImageButton>()

    // halaman musik
    private lateinit var coverIv: ImageView
    private lateinit var titleTv: TextView
    private lateinit var artistTv: TextView
    private lateinit var mEq: EqView
    private lateinit var curTv: TextView
    private lateinit var remTv: TextView
    private lateinit var seek: SeekView
    private lateinit var banTv: TextView
    private lateinit var likeTv: TextView
    private lateinit var playBtn: ImageButton
    // halaman tombol
    private lateinit var timeTv: TextView
    private lateinit var dateTv: TextView
    private lateinit var alarmTv: TextView
    private lateinit var batTv: TextView
    private lateinit var minTv: TextView
    private lateinit var torchTv: TextView
    // halaman timer
    private lateinit var tmLabel: TextView
    private lateinit var tmBig: TextView
    private lateinit var tmPlay: TextView
    // halaman tidur
    private lateinit var sleepView: SleepView
    private lateinit var wakeTv: TextView
    private lateinit var wakeTime: TextView
    private lateinit var sleepTv: TextView
    // halaman jaringan & timer gaya baru
    private lateinit var netGraph: GraphView
    private lateinit var netNow: TextView
    private lateinit var netPeak: TextView
    private lateinit var tickView: TickView
    private lateinit var tmClose: TextView
    // halaman baru: kalender, air, shalat; musik yang lebih panjang
    private lateinit var calView: CalView
    private lateinit var waterView: WaterView
    private lateinit var waterNow: TextView
    private lateinit var waterGoalTv: TextView
    private lateinit var prNext: TextView
    private lateinit var prSub: TextView
    private val prName = ArrayList<TextView>()
    private val prTime = ArrayList<TextView>()
    private lateinit var volSeek: SeekView
    private lateinit var volRow: LinearLayout
    private lateinit var musicTop: LinearLayout
    private lateinit var seekRowV: LinearLayout
    private lateinit var ctrlRowV: LinearLayout
    private val allTexts = ArrayList<TextView>()
    private var prDay = 0
    private var prTimes = DoubleArray(6)

    private lateinit var card: NotifCard
    private lateinit var callCard: CallCard
    private lateinit var gd: GestureDetector

    // ---------- state ----------
    private val handler = Handler(Looper.getMainLooper())
    private var anim: ValueAnimator? = null
    private var expanded = false
    private var attached = false
    private var hidden = false
    private var ticks = 0
    private var currentPage = PG_TOOLS
    private var lastTopTag: String? = null

    private var battery = 0
    private var charging = false
    private var lastRx = 0L
    private var speed = 0L

    private var controller: MediaController? = null
    private var playing = false
    private var curTitle: String? = null
    private var curArtist: String? = null
    private var curCover: Bitmap? = null
    private var shownCover: Bitmap? = null
    private var curDuration = 0L
    private var trackKey = ""
    private var liked = false

    private var fpsRunning = false
    private var frames = 0
    private var fps = 0
    private val frameCb = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            frames++
            if (fpsRunning) Choreographer.getInstance().postFrameCallback(this)
        }
    }

    private var wTemp: Int? = null
    private var wIcon = ""
    private var wDesc = ""
    private var wCity = ""
    private var lastWeather = 0L

    private var nextAlarm: Long? = null

    // stopwatch & timer
    private var swRunning = false
    private var swBase = 0L
    private var swAccum = 0L
    private var tmRunning = false
    private var tmEnd = 0L
    private var tmLeft = 0L
    private var timerMode = false
    private var timerPinned = false
    private var timerDoneAt = 0L
    private var torchOn = false
    private var tmTotal = 0L
    private var callStart = 0L
    private var ringerAt = 0L
    private var ringerMode = AudioManager.RINGER_MODE_NORMAL

    // panggilan
    private var callInfo: CallInfo? = null
    private var callHidden = false

    private val fmtTime = SimpleDateFormat("HH:mm", Locale.getDefault())
    private val fmtDate = SimpleDateFormat("EEEE, d MMMM", Locale.getDefault())

    private val collapseRun = Runnable { setExpanded(false) }
    private val tick = object : Runnable {
        override fun run() { update(); handler.postDelayed(this, if (hidden) 5000L else 1000L) }
    }
    private val fastTick = object : Runnable {
        override fun run() {
            if (!expanded) return
            refreshPanel()
            val fast = currentPage == PG_TIMER && (swRunning || tmRunning)
            handler.postDelayed(this, if (fast) 50L else 400L)
        }
    }
    private val batRx = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val l = i.getIntExtra(BatteryManager.EXTRA_LEVEL, 0)
            val s = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            battery = if (s > 0) l * 100 / s else 0
            val st = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            charging = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL
            if (attached) update()
        }
    }

    private val ringRx = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            try {
                ringerMode = getSystemService(AudioManager::class.java).ringerMode
                ringerAt = SystemClock.elapsedRealtime()
                if (attached) update()
            } catch (_: Exception) {}
        }
    }

    private val screenRx = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { if (attached) playOpen() }
    }

    private fun pb(k: String, d: Boolean) = Prefs.bool(this, k, d)
    private fun baseH() = dp(Prefs.int(this, "pillH", 36))
    private fun pillH() = baseH() + dp(Prefs.int(this, "extraU", 0)) + dp(Prefs.int(this, "extraD", 0))
    private fun collW() = min(
        dp(Prefs.int(this, "width", 160) + Prefs.int(this, "extraL", 0) + Prefs.int(this, "extraR", 0)),
        resources.displayMetrics.widthPixels - dp(8)
    )
    private fun collX() = dp(Prefs.int(this, "extraR", 0) - Prefs.int(this, "extraL", 0)) / 2
    private fun topY() = (if (pb("notch", false)) 0 else dp(Prefs.int(this, "top", 8))) - dp(Prefs.int(this, "extraU", 0))
    private fun expW() = min(dp(Prefs.int(this, "expW", 360)), resources.displayMetrics.widthPixels - dp(12))
    private fun pageH(p: Int) = dp(when (p) {
        PG_MUSIC -> Prefs.int(this, "musicH", 230)
        PG_TOOLS -> 246
        PG_TIMER -> if (timerMode) 132 else 98
        PG_NET -> 136
        PG_CAL -> 236
        PG_WATER -> 150
        PG_PRAYER -> 176
        else -> 122
    })
    private fun expH() = pillH() + dp(4) + pageH(currentPage) + dp(16)

    override fun onBind(intent: Intent?): IBinder? = null

    // ---------- lifecycle ----------

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        card = NotifCard(this, wm, handler)
        callCard = CallCard(this, wm)
        startAsForeground()
        buildViews()
        val base = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        lp = WindowManager.LayoutParams(
            dp(160), dp(36), WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            base, PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL }
        lp2 = WindowManager.LayoutParams(
            dp(36), dp(36), WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            base or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE, PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL }
        applyPrefs()
        try {
            wm.addView(root, lp)
            wm.addView(bubble, lp2)
            attached = true
        } catch (e: Exception) { stopSelf(); return }
        registerReceiver(batRx, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        registerReceiver(ringRx, IntentFilter(AudioManager.RINGER_MODE_CHANGED_ACTION))
        registerReceiver(screenRx, IntentFilter(Intent.ACTION_SCREEN_ON))
        handler.postDelayed({ playOpen() }, 500)
        IslandBus.onNotif = { d ->
            if (pb("showNotif", true) && pb("cardNotif", true) && !isLandscape() && inSchedule()) card.show(d)
        }
        IslandBus.onCall = { info -> handleCall(info) }
        IslandBus.call?.let { handleCall(it) }
        handler.post(tick)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (attached) {
            lastWeather = 0L
            applyPrefs()
            update()
            if (intent?.action == "egg") showEgg()
        }
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (attached) { applyPrefs(); update() }
    }

    override fun onDestroy() {
        IslandBus.onNotif = null
        IslandBus.onCall = null
        if (::card.isInitialized) card.destroy()
        if (::callCard.isInitialized) callCard.destroy()
        handler.removeCallbacksAndMessages(null)
        fpsRunning = false
        anim?.cancel()
        try { unregisterReceiver(batRx) } catch (_: Exception) {}
        try { unregisterReceiver(ringRx) } catch (_: Exception) {}
        try { unregisterReceiver(screenRx) } catch (_: Exception) {}
        if (attached) {
            try { wm.removeView(root) } catch (_: Exception) {}
            try { wm.removeView(bubble) } catch (_: Exception) {}
        }
        super.onDestroy()
    }

    private fun startAsForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("aland", "Aland", NotificationManager.IMPORTANCE_MIN))
        val n = Notification.Builder(this, "aland")
            .setSmallIcon(android.R.drawable.ic_menu_info_details)
            .setContentTitle("Aland aktif")
            .setContentText("Dynamic Island sedang berjalan")
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else startForeground(1, n)
    }

    // ---------- view builders ----------

    private fun tvBase(sp: Float, color: Int, bold: Boolean) = TextView(this).apply {
        setTextColor(color); setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        if (bold) setTypeface(typeface, Typeface.BOLD)
        tag = sp
        allTexts += this
    }

    private fun tvMain(sp: Float, bold: Boolean = false): TextView =
        tvBase(sp, Color.WHITE, bold).also { mainTexts += it }

    private fun tvSub(sp: Float): TextView =
        tvBase(sp, 0xFFB0B0B0.toInt(), false).also { subTexts += it }

    private fun fillBg(r: Int): GradientDrawable {
        val d = GradientDrawable()
        d.setColor(0x26FFFFFF)
        d.cornerRadius = dp(r).toFloat()
        fills += d
        return d
    }

    private fun circleBg(color: Int) = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(color) }

    private fun roundOutline(r: Int) = object : ViewOutlineProvider() {
        override fun getOutline(v: View, o: Outline) { o.setRoundRect(0, 0, v.width, v.height, r.toFloat()) }
    }

    private val ovalOutline = object : ViewOutlineProvider() {
        override fun getOutline(v: View, o: Outline) { o.setOval(0, 0, v.width, v.height) }
    }

    private fun ctrlBtn(icon: Int, onClick: () -> Unit): ImageButton {
        val b = ImageButton(this)
        b.setImageResource(icon)
        b.setColorFilter(Color.WHITE)
        b.setBackgroundColor(Color.TRANSPARENT)
        b.setOnClickListener { onClick(); touchExpand() }
        ctrlBtns += b
        return b
    }

    private fun toolBtn(label: String, onClick: () -> Unit): TextView {
        val t = tvMain(13f, true)
        t.text = label
        t.gravity = Gravity.CENTER
        t.background = fillBg(20)
        t.setOnClickListener { onClick(); touchExpand() }
        return t
    }

    private fun buildViews() {
        val match = LinearLayout.LayoutParams.MATCH_PARENT
        val wrap = LinearLayout.LayoutParams.WRAP_CONTENT

        root = FrameLayout(this)
        bg = GradientDrawable().apply { setColor(Color.BLACK); cornerRadius = dp(18).toFloat() }
        root.background = bg

        // --- pill ---
        pillRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), 0, dp(14), 0)
        }
        pillIcon = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            outlineProvider = ovalOutline; clipToOutline = true
            visibility = View.GONE
        }
        pillRow.addView(pillIcon, LinearLayout.LayoutParams(dp(22), dp(22)).apply { marginEnd = dp(8) })
        pillBat = BatteryView(this).apply { visibility = View.GONE }
        pillRow.addView(pillBat, LinearLayout.LayoutParams(dp(24), dp(13)).apply { marginEnd = dp(8) })
        leftTv = tvBase(12f, Color.WHITE, true).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
        pillRow.addView(leftTv, LinearLayout.LayoutParams(0, wrap, 1f))
        pillEq = EqView(this).apply { visibility = View.GONE }
        pillRow.addView(pillEq, LinearLayout.LayoutParams(dp(22), dp(16)).apply { marginEnd = dp(6) })
        rightTv = tvBase(12f, Color.WHITE, true).apply { maxLines = 1; gravity = Gravity.END }
        pillRow.addView(rightTv, LinearLayout.LayoutParams(wrap, wrap))
        root.addView(pillRow, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, dp(36)))
        progBar = View(this).apply {
            background = GradientDrawable().apply { setColor(BLUE); cornerRadius = dp(2).toFloat() }
            visibility = View.GONE
        }
        root.addView(progBar, FrameLayout.LayoutParams(1, dp(3), Gravity.TOP or Gravity.START))

        // --- panel dengan halaman ---
        panel = FrameLayout(this).apply { visibility = View.GONE }
        pageViews[PG_MUSIC] = buildMusicPage()
        pageViews[PG_TOOLS] = buildToolsPage()
        pageViews[PG_TIMER] = buildTimerPage()
        pageViews[PG_SLEEP] = buildSleepPage()
        pageViews[PG_NET] = buildNetPage()
        pageViews[PG_CAL] = buildCalPage()
        pageViews[PG_WATER] = buildWaterPage()
        pageViews[PG_PRAYER] = buildPrayerPage()
        for ((_, v) in pageViews) {
            v.visibility = View.GONE
            panel.addView(v, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        }
        root.addView(panel, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT).apply {
            topMargin = dp(40)
        })
        dotsTv = tvSub(10f).apply { visibility = View.GONE }
        root.addView(dotsTv, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = dp(4) })

        // --- gestur ---
        gd = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true
            override fun onSingleTapUp(e: MotionEvent): Boolean {
                val ci = callInfo
                if (ci != null && ci.incoming && callHidden) {
                    callHidden = false
                    callCard.show(ci) { callHidden = true }
                    return true
                }
                if (!expanded) setExpanded(true) else if (e.y < pillH()) setExpanded(false)
                return true
            }
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
                if (e1 == null) return false
                val dx = e2.x - e1.x
                val dy = e2.y - e1.y
                if (expanded && abs(dx) > abs(dy) && abs(dx) > dp(40)) { pageStep(if (dx < 0) 1 else -1); return true }
                if (expanded && dy < -dp(30)) { setExpanded(false); return true }
                if (!expanded && dy > dp(20)) { setExpanded(true); return true }
                return false
            }
        })
        root.setOnTouchListener { _, ev -> touchExpand(); gd.onTouchEvent(ev) }

        // --- bubble kedua ---
        bgBubble = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.BLACK) }
        bubble = tvBase(11f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER; maxLines = 1; background = bgBubble
            visibility = View.GONE
        }
    }

    private fun buildMusicPage(): View {
        val match = LinearLayout.LayoutParams.MATCH_PARENT
        val wrap = LinearLayout.LayoutParams.WRAP_CONTENT
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(2), dp(18), dp(16))
        }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        coverIv = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            outlineProvider = roundOutline(dp(14)); clipToOutline = true
            setBackgroundColor(0x33FFFFFF)
        }
        top.addView(coverIv, LinearLayout.LayoutParams(dp(54), dp(54)))
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titleTv = tvMain(17f, true).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
        artistTv = tvSub(14f).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
        texts.addView(titleTv)
        texts.addView(artistTv)
        top.addView(texts, LinearLayout.LayoutParams(0, wrap, 1f).apply { marginStart = dp(12); marginEnd = dp(8) })
        mEq = EqView(this)
        top.addView(mEq, LinearLayout.LayoutParams(dp(28), dp(24)))
        col.addView(top, LinearLayout.LayoutParams(match, wrap))
        musicTop = top

        val seekRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        curTv = tvSub(11f)
        remTv = tvSub(11f)
        seek = SeekView(this)
        seek.onSeek = { f ->
            if (curDuration > 0) controller?.transportControls?.seekTo((f * curDuration).toLong())
            touchExpand()
        }
        seekRow.addView(curTv)
        seekRow.addView(seek, LinearLayout.LayoutParams(0, dp(24), 1f).apply { marginStart = dp(8); marginEnd = dp(8) })
        seekRow.addView(remTv)
        col.addView(seekRow, LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(10) })
        seekRowV = seekRow

        banTv = tvMain(22f).apply {
            text = "⊘"; gravity = Gravity.CENTER
            setOnClickListener {
                val ca = findCustom(false)
                if (ca != null) controller?.transportControls?.sendCustomAction(ca, null)
                else controller?.transportControls?.skipToNext()
                touchExpand()
            }
        }
        likeTv = tvMain(22f).apply {
            text = "♡"; gravity = Gravity.CENTER
            setOnClickListener {
                val ca = findCustom(true)
                if (ca != null) controller?.transportControls?.sendCustomAction(ca, null) else liked = !liked
                touchExpand(); refreshMusic()
            }
        }
        val prev = ctrlBtn(android.R.drawable.ic_media_previous) { controller?.transportControls?.skipToPrevious() }
        playBtn = ctrlBtn(android.R.drawable.ic_media_play) {
            val c = controller
            if (c?.playbackState?.state == PlaybackState.STATE_PLAYING) c.transportControls.pause()
            else c?.transportControls?.play()
        }
        val next = ctrlBtn(android.R.drawable.ic_media_next) { controller?.transportControls?.skipToNext() }
        val ctrl = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        for (v in listOf<View>(banTv, prev, playBtn, next, likeTv)) ctrl.addView(v, LinearLayout.LayoutParams(0, dp(44), 1f))
        col.addView(ctrl, LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(6) })
        ctrlRowV = ctrl
        volRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
        }
        volRow.addView(tvSub(14f).apply { text = "🔈" })
        volSeek = SeekView(this)
        volSeek.onSeek = { f ->
            try {
                val am = getSystemService(AudioManager::class.java)
                am.setStreamVolume(AudioManager.STREAM_MUSIC, (f * am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)).toInt(), 0)
            } catch (_: Exception) {}
            touchExpand()
        }
        volRow.addView(volSeek, LinearLayout.LayoutParams(0, dp(24), 1f).apply { marginStart = dp(8); marginEnd = dp(8) })
        volRow.addView(tvSub(14f).apply { text = "🔊" })
        col.addView(volRow, LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(10) })
        return col
    }

    private fun buildToolsPage(): View {
        val match = LinearLayout.LayoutParams.MATCH_PARENT
        val wrap = LinearLayout.LayoutParams.WRAP_CONTENT
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(2), dp(18), dp(16))
        }
        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val left = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        timeTv = tvMain(30f, true)
        dateTv = tvSub(13f)
        alarmTv = tvBase(12f, ORANGE, false)
        left.addView(timeTv); left.addView(dateTv); left.addView(alarmTv)
        batTv = tvMain(14f, true)
        head.addView(left, LinearLayout.LayoutParams(0, wrap, 1f))
        head.addView(batTv, LinearLayout.LayoutParams(wrap, wrap))
        col.addView(head, LinearLayout.LayoutParams(match, wrap))

        // baris timer: [ - 5 mnt + ] [ ▶ Timer ]
        val trow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val stepper = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = fillBg(22)
        }
        val minus = tvMain(20f, true).apply {
            text = "−"; gravity = Gravity.CENTER
            setOnClickListener { changeMin(-1); touchExpand() }
        }
        minTv = tvMain(14f, true).apply { gravity = Gravity.CENTER }
        val plus = tvMain(20f, true).apply {
            text = "+"; gravity = Gravity.CENTER
            setOnClickListener { changeMin(1); touchExpand() }
        }
        stepper.addView(minus, LinearLayout.LayoutParams(dp(44), dp(44)))
        stepper.addView(minTv, LinearLayout.LayoutParams(dp(64), dp(44)))
        stepper.addView(plus, LinearLayout.LayoutParams(dp(44), dp(44)))
        val startTimer = tvBase(14f, Color.BLACK, true).apply {
            text = "▶ Timer"; gravity = Gravity.CENTER
            setPadding(dp(18), 0, dp(18), 0)
            background = GradientDrawable().apply { setColor(ORANGE); cornerRadius = dp(22).toFloat() }
            setOnClickListener {
                resetTm(); startTm(); timerMode = true; timerPinned = true; goToPage(PG_TIMER); touchExpand()
            }
        }
        trow.addView(stepper, LinearLayout.LayoutParams(wrap, dp(44)))
        trow.addView(startTimer, LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginStart = dp(10) })
        col.addView(trow, LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(10) })

        // grid tombol 3 x 2
        torchTv = toolBtn("Senter") { toggleTorch() }
        val row1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val row2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val b1 = toolBtn("Stopwatch") {
            timerMode = false; timerPinned = true
            if (!swRunning) startSw()
            goToPage(PG_TIMER)
        }
        val b3 = toolBtn("Kamera") {
            launch(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)); setExpanded(false)
        }
        val b4 = toolBtn("Wi-Fi") {
            launch(Intent(if (Build.VERSION.SDK_INT >= 29) Settings.Panel.ACTION_INTERNET_CONNECTIVITY else Settings.ACTION_WIFI_SETTINGS))
            setExpanded(false)
        }
        val b5 = toolBtn("Bluetooth") { launch(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)); setExpanded(false) }
        val b6 = toolBtn("Matikan Island") {
            Prefs.setBool(this, "enabled", false)
            stopSelf()
        }
        fun lpw(first: Boolean) = LinearLayout.LayoutParams(0, dp(40), 1f).apply { if (!first) marginStart = dp(8) }
        row1.addView(b1, lpw(true)); row1.addView(torchTv, lpw(false)); row1.addView(b3, lpw(false))
        row2.addView(b4, lpw(true)); row2.addView(b5, lpw(false)); row2.addView(b6, lpw(false))
        col.addView(row1, LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(10) })
        col.addView(row2, LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(8) })
        return col
    }

    private fun buildTimerPage(): View {
        val wrap = LinearLayout.LayoutParams.WRAP_CONTENT
        val match = LinearLayout.LayoutParams.MATCH_PARENT
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(4), dp(16), dp(10))
        }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        tmPlay = tvBase(18f, ORANGE, true).apply {
            text = "⏸"; gravity = Gravity.CENTER
            background = circleBg(0x33FF9F0A)
            setOnClickListener {
                if (!timerMode) { if (swRunning) pauseSw() else startSw() }
                else { if (tmRunning) pauseTm() else startTm() }
                touchExpand(); refreshTimer()
            }
        }
        tmClose = tvMain(16f, true).apply {
            text = "✕"; gravity = Gravity.CENTER
            background = fillBg(22)
            setOnClickListener { if (!timerMode) resetSw() else resetTm(); touchExpand(); refreshTimer() }
        }
        row.addView(tmPlay, LinearLayout.LayoutParams(dp(44), dp(44)))
        row.addView(tmClose, LinearLayout.LayoutParams(dp(44), dp(44)).apply { marginStart = dp(8) })
        val right = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.END }
        tmLabel = tvBase(12f, ORANGE, true).apply {
            gravity = Gravity.END
            setOnClickListener {
                timerMode = !timerMode
                touchExpand()
                animateTo(expW(), expH(), null)
                refreshTimer()
            }
        }
        tmBig = tvBase(34f, ORANGE, true).apply { gravity = Gravity.END }
        right.addView(tmLabel, LinearLayout.LayoutParams(wrap, wrap))
        right.addView(tmBig, LinearLayout.LayoutParams(wrap, wrap))
        row.addView(right, LinearLayout.LayoutParams(0, wrap, 1f).apply { marginStart = dp(12) })
        col.addView(row, LinearLayout.LayoutParams(match, wrap))
        tickView = TickView(this)
        col.addView(tickView, LinearLayout.LayoutParams(match, dp(28)).apply { topMargin = dp(8) })
        return col
    }

    private fun buildNetPage(): View {
        val match = LinearLayout.LayoutParams.MATCH_PARENT
        val wrap = LinearLayout.LayoutParams.WRAP_CONTENT
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(2), dp(18), dp(16))
        }
        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val left = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        left.addView(tvSub(12f).apply { text = "Jaringan" })
        netNow = tvMain(22f, true)
        left.addView(netNow)
        netPeak = tvSub(12f).apply { gravity = Gravity.END }
        head.addView(left, LinearLayout.LayoutParams(0, wrap, 1f))
        head.addView(netPeak, LinearLayout.LayoutParams(wrap, wrap))
        col.addView(head, LinearLayout.LayoutParams(match, wrap))
        netGraph = GraphView(this)
        col.addView(netGraph, LinearLayout.LayoutParams(match, dp(70)).apply { topMargin = dp(8) })
        return col
    }

    private fun buildCalPage(): View {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(2), dp(18), dp(14))
        }
        calView = CalView(this)
        col.addView(calView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT))
        return col
    }

    private fun buildWaterPage(): View {
        val match = LinearLayout.LayoutParams.MATCH_PARENT
        val wrap = LinearLayout.LayoutParams.WRAP_CONTENT
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(4), dp(18), dp(14))
        }
        waterView = WaterView(this)
        row.addView(waterView, LinearLayout.LayoutParams(dp(52), dp(110)))
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(tvSub(12f).apply { text = "Minum air hari ini" })
        waterNow = tvMain(30f, true)
        waterGoalTv = tvSub(12f)
        col.addView(waterNow)
        col.addView(waterGoalTv)
        val btns = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        btns.addView(toolBtn("−250") { addWater(-250) }, LinearLayout.LayoutParams(dp(72), dp(40)))
        btns.addView(toolBtn("+250 mL") { addWater(250) }, LinearLayout.LayoutParams(0, dp(40), 1f).apply { marginStart = dp(8) })
        col.addView(btns, LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(8) })
        row.addView(col, LinearLayout.LayoutParams(0, wrap, 1f).apply { marginStart = dp(16) })
        return row
    }

    private fun buildPrayerPage(): View {
        val match = LinearLayout.LayoutParams.MATCH_PARENT
        val wrap = LinearLayout.LayoutParams.WRAP_CONTENT
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(2), dp(18), dp(14))
        }
        col.addView(tvSub(12f).apply { text = "Waktu shalat · perkiraan" })
        prNext = tvMain(28f, true)
        prSub = tvSub(13f)
        col.addView(prNext)
        col.addView(prSub)
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (i in 0..4) {
            val cell = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
            val n = tvSub(11f)
            val t = tvMain(13f, true)
            prName += n; prTime += t
            cell.addView(n); cell.addView(t)
            row.addView(cell, LinearLayout.LayoutParams(0, wrap, 1f))
        }
        col.addView(row, LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(12) })
        return col
    }

    private val prayerNames = arrayOf("Subuh", "Terbit", "Zuhur", "Ashar", "Magrib", "Isya")
    private val prayerIdx = intArrayOf(0, 2, 3, 4, 5)

    private fun dayKey(): Int {
        val c = Calendar.getInstance()
        return c.get(Calendar.YEAR) * 10000 + (c.get(Calendar.MONTH) + 1) * 100 + c.get(Calendar.DAY_OF_MONTH)
    }

    private fun waterMl(): Int {
        if (Prefs.int(this, "waterDay", 0) != dayKey()) {
            Prefs.setInt(this, "waterDay", dayKey()); Prefs.setInt(this, "waterMl", 0)
        }
        return Prefs.int(this, "waterMl", 0)
    }

    private fun addWater(d: Int) {
        Prefs.setInt(this, "waterMl", (waterMl() + d).coerceIn(0, 10000))
        touchExpand(); refreshWater()
    }

    private fun refreshWater() {
        val ml = waterMl()
        val goal = max(500, Prefs.int(this, "waterGoal", 2000))
        waterNow.text = String.format(Locale.US, "%.2f L", ml / 1000f)
        waterGoalTv.text = String.format(Locale.US, "Target %.1f L · %d%%", goal / 1000f, min(100, ml * 100 / goal))
        waterView.fraction = ml.toFloat() / goal
    }

    private fun ensurePrayer() {
        val dk = dayKey()
        if (dk == prDay) return
        prDay = dk
        val c = Calendar.getInstance()
        val tz = TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 3_600_000.0
        prTimes = Prayer.times(
            c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH),
            Prefs.float(this, "lat", -6.2088f).toDouble(), Prefs.float(this, "lon", 106.8456f).toDouble(), tz
        )
    }

    private fun hoursNow(): Double {
        val c = Calendar.getInstance()
        return c.get(Calendar.HOUR_OF_DAY) + c.get(Calendar.MINUTE) / 60.0 + c.get(Calendar.SECOND) / 3600.0
    }

    private fun fmtHM(h: Double): String {
        val m = (h * 60).toInt()
        return String.format(Locale.US, "%02d:%02d", (m / 60) % 24, m % 60)
    }

    /** Indeks (0..5) shalat berikutnya dan jam desimalnya (bisa >24 untuk Subuh besok). */
    private fun nextPrayer(): Pair<Int, Double> {
        ensurePrayer()
        val now = hoursNow()
        for (i in prayerIdx) if (prTimes[i] > now) return i to prTimes[i]
        return 0 to prTimes[0] + 24.0
    }

    private fun refreshPrayer() {
        ensurePrayer()
        val (ni, nt) = nextPrayer()
        prNext.text = "${prayerNames[ni]} ${fmtHM(nt)}"
        prSub.text = "dalam ${fmtDur(((nt - hoursNow()) * 3_600_000).toLong())}"
        for (k in 0..4) {
            val i = prayerIdx[k]
            prName[k].text = prayerNames[i]
            prTime[k].text = fmtHM(prTimes[i])
            prTime[k].setTextColor(if (i == ni) tc(GREEN) else (if (lightPill()) DARK else Color.WHITE))
        }
    }

    private fun buildSleepPage(): View {
        val wrap = LinearLayout.LayoutParams.WRAP_CONTENT
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(4), dp(18), dp(14))
        }
        sleepView = SleepView(this)
        row.addView(sleepView, LinearLayout.LayoutParams(dp(84), dp(84)))
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        wakeTv = tvSub(13f)
        wakeTime = tvMain(32f, true)
        sleepTv = tvBase(13f, PURPLE, false)
        col.addView(wakeTv); col.addView(wakeTime); col.addView(sleepTv)
        row.addView(col, LinearLayout.LayoutParams(0, wrap, 1f).apply { marginStart = dp(16) })
        return row
    }

    // ---------- tema & preferensi ----------

    private fun isGlass() = pb("glass", false)

    private fun pillMode() = Prefs.int(this, "pillMode", 0)
    private fun colorA() = Prefs.int(this, "colorA", Color.BLACK)
    private fun colorB() = Prefs.int(this, "colorB", 0xFF5856D6.toInt())
    private fun lum(c: Int) = (0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)) / 255f

    /** True bila latar pill terang sehingga teks harus gelap. */
    private fun lightPill(): Boolean = when {
        isGlass() -> true
        pillMode() == 1 -> lum(colorA()) > 0.6f
        pillMode() == 2 -> (lum(colorA()) + lum(colorB())) / 2f > 0.6f
        else -> false
    }

    private fun gradOrientation() = when (Prefs.int(this, "gradDir", 0)) {
        1 -> GradientDrawable.Orientation.TOP_BOTTOM
        2 -> GradientDrawable.Orientation.TL_BR
        3 -> GradientDrawable.Orientation.BL_TR
        else -> GradientDrawable.Orientation.LEFT_RIGHT
    }

    private fun applyStroke(d: GradientDrawable) {
        if (pb("outline", false)) d.setStroke(dp(Prefs.int(this, "outlineW", 1)), Prefs.int(this, "outlineColor", 0x66FFFFFF))
        else d.setStroke(0, 0)
    }

    private fun applyTextScale() {
        val s = Prefs.int(this, "textScale", 100) / 100f
        for (t in allTexts) {
            val base = t.tag as? Float ?: continue
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, base * s)
        }
    }

    /** Atur ukuran cover, baris volume, dan jarak di halaman musik sesuai tinggi yang dipilih. */
    private fun layoutMusic() {
        val h = Prefs.int(this, "musicH", 230)
        val cover = (54 + (h - 172) * 0.6f).coerceIn(54f, 150f)
        val vol = h >= 210
        val fixed = cover + 10 + 24 + 6 + 44 + 18 + (if (vol) 38 else 0)
        val extra = max(0f, h - fixed)
        val cl = coverIv.layoutParams
        cl.width = dp(cover.toInt()); cl.height = dp(cover.toInt())
        coverIv.layoutParams = cl
        coverIv.outlineProvider = roundOutline(dp(14 + (cover - 54).toInt() / 6))
        volRow.visibility = if (vol) View.VISIBLE else View.GONE
        (seekRowV.layoutParams as LinearLayout.LayoutParams).topMargin = dp((10 + extra * 0.4f).toInt())
        (ctrlRowV.layoutParams as LinearLayout.LayoutParams).topMargin = dp((6 + extra * 0.4f).toInt())
        (volRow.layoutParams as LinearLayout.LayoutParams).topMargin = dp((10 + extra * 0.2f).toInt())
        coverIv.requestLayout(); seekRowV.requestLayout(); ctrlRowV.requestLayout(); volRow.requestLayout()
    }

    private fun tc(c: Int): Int {
        if (!lightPill()) return c
        return when (c) {
            Color.WHITE -> DARK
            GREEN -> 0xFF1E8E3E.toInt()
            BLUE -> 0xFF0A60C8.toInt()
            ORANGE -> 0xFFB35C00.toInt()
            PURPLE -> 0xFF5B4BDB.toInt()
            else -> c
        }
    }

    private fun isLandscape() = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    private fun inSchedule(): Boolean {
        if (!pb("schedOn", false)) return true
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val from = Prefs.int(this, "schedFrom", 8)
        val to = Prefs.int(this, "schedTo", 22)
        return if (from <= to) h in from until to else (h >= from || h < to)
    }

    private fun styleBg() {
        val glass = isGlass()
        val alpha = Prefs.int(this, "opacity", 100) * 255 / 100
        for (d in listOf(bg, bgBubble)) {
            if (glass) {
                d.orientation = GradientDrawable.Orientation.TOP_BOTTOM
                d.colors = intArrayOf(0xCCFFFFFF.toInt(), 0x99FFFFFF.toInt())
                d.setStroke(dp(2), 0xE6FFFFFF.toInt())
            } else if (pillMode() == 2) {
                d.orientation = gradOrientation()
                d.colors = intArrayOf(colorA(), colorB())
                applyStroke(d)
            } else {
                d.setColor(if (pillMode() == 1) colorA() else Color.BLACK)
                applyStroke(d)
            }
            d.alpha = alpha
        }
    }

    private fun setCorner(r: Float) {
        if (pb("notch", false)) bg.cornerRadii = floatArrayOf(0f, 0f, 0f, 0f, r, r, r, r)
        else bg.cornerRadius = r
    }

    private fun applyPrefs() {
        styleBg()
        val glass = lightPill()
        val titleC = if (glass) DARK else Color.WHITE
        val subC = if (glass) 0xFF5C5C61.toInt() else 0xFFB0B0B0.toInt()
        for (t in mainTexts) t.setTextColor(titleC)
        for (t in subTexts) t.setTextColor(subC)
        for (b in ctrlBtns) b.setColorFilter(titleC)
        for (f in fills) f.setColor(if (glass) 0x1A000000 else 0x26FFFFFF)
        seek.fillColor = titleC
        seek.trackColor = if (glass) 0x33000000 else 0x44FFFFFF
        mEq.color = titleC
        calView.textColor = titleC; calView.subColor = subC; calView.invalidate()
        waterView.outline = titleC
        applyTextScale()
        layoutMusic()

        val ph = pillH()
        pillRow.layoutParams.height = ph
        (panel.layoutParams as FrameLayout.LayoutParams).topMargin = ph + dp(4)
        panel.requestLayout()
        val bs = baseH()
        lp2.width = bs; lp2.height = bs
        lp.y = topY()
        lp2.y = lp.y + (ph - bs) / 2
        if (!expanded) { lp.width = collW(); lp.height = ph; lp.x = collX() }
        setCorner(min(lp.height / 2f, dp(30).toFloat()))
        if (attached) {
            try { wm.updateViewLayout(root, lp) } catch (_: Exception) {}
            try { wm.updateViewLayout(bubble, lp2) } catch (_: Exception) {}
        }
    }

    // ---------- media ----------

    private fun refreshController() {
        controller = try {
            val msm = getSystemService(MediaSessionManager::class.java)
            val list = msm.getActiveSessions(ComponentName(this, NotifListener::class.java))
            list.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: list.firstOrNull()
        } catch (e: SecurityException) { null }
        playing = controller?.playbackState?.state == PlaybackState.STATE_PLAYING
        val md = controller?.metadata
        curTitle = md?.getString(MediaMetadata.METADATA_KEY_TITLE)
        curArtist = md?.getString(MediaMetadata.METADATA_KEY_ARTIST)
        curDuration = md?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        curCover = md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: md?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        val key = "$curTitle|$curArtist"
        if (key != trackKey) { trackKey = key; liked = false }
    }

    private fun currentPosition(): Long {
        val ps = controller?.playbackState ?: return 0L
        var pos = ps.position
        if (ps.state == PlaybackState.STATE_PLAYING) {
            pos += ((SystemClock.elapsedRealtime() - ps.lastPositionUpdateTime) * ps.playbackSpeed).toLong()
        }
        return if (curDuration > 0) pos.coerceIn(0L, curDuration) else max(0L, pos)
    }

    /** Cari aksi kustom "suka" (like=true) atau "tidak suka" (like=false) dari aplikasi musik. */
    private fun findCustom(like: Boolean): PlaybackState.CustomAction? {
        val acts = controller?.playbackState?.customActions ?: return null
        val banKeys = listOf("dislike", "thumbs down", "ban", "hide", "not interested", "block", "tidak suka")
        val likeKeys = listOf("like", "heart", "favorite", "favourite", "love", "suka", "save", "simpan")
        return acts.firstOrNull { a ->
            val n = a.name.toString().lowercase()
            val isBan = banKeys.any { n.contains(it) }
            if (like) !isBan && likeKeys.any { n.contains(it) } else isBan
        }
    }

    // ---------- stopwatch & timer ----------

    private fun swElapsed(): Long =
        if (swRunning) swAccum + (SystemClock.elapsedRealtime() - swBase) else swAccum

    private fun startSw() { swBase = SystemClock.elapsedRealtime(); swRunning = true }
    private fun pauseSw() { swAccum = swElapsed(); swRunning = false }
    private fun resetSw() { swRunning = false; swAccum = 0L }

    private fun tmRemaining(): Long =
        if (tmRunning) max(0L, tmEnd - SystemClock.elapsedRealtime()) else tmLeft

    private fun startTm() {
        if (tmLeft <= 0L) { tmLeft = Prefs.int(this, "tmMin", 5) * 60_000L; tmTotal = tmLeft }
        tmEnd = SystemClock.elapsedRealtime() + tmLeft
        tmRunning = true
    }
    private fun pauseTm() { tmLeft = tmRemaining(); tmRunning = false }
    private fun resetTm() { tmRunning = false; tmLeft = 0L; tmTotal = 0L }

    private fun changeMin(d: Int) {
        val m = (Prefs.int(this, "tmMin", 5) + d).coerceIn(1, 180)
        Prefs.setInt(this, "tmMin", m)
        if (!tmRunning) tmLeft = 0L
        minTv.text = "$m mnt"
    }

    private fun checkTimers() {
        if (tmRunning && tmEnd - SystemClock.elapsedRealtime() <= 0L) {
            tmRunning = false; tmLeft = 0L
            timerDoneAt = SystemClock.elapsedRealtime()
            buzz()
        }
    }

    private fun buzz() {
        try {
            val v = getSystemService(Vibrator::class.java)
            v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 300, 150, 300, 150, 500), -1))
        } catch (_: Exception) {}
    }

    private fun toggleTorch() {
        try {
            val cm = getSystemService(CameraManager::class.java)
            val id = cm.cameraIdList.firstOrNull {
                val ch = cm.getCameraCharacteristics(it)
                ch.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                    ch.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            } ?: return
            torchOn = !torchOn
            cm.setTorchMode(id, torchOn)
            torchTv.text = if (torchOn) "Senter ON" else "Senter"
        } catch (_: Exception) { torchOn = false }
    }

    private fun launch(i: Intent) {
        try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
    }

    // ---------- format ----------

    private fun fmtMs(ms: Long, centis: Boolean): String {
        val t = max(0L, ms)
        val h = t / 3_600_000L
        val m = (t / 60_000L) % 60
        val s = (t / 1000L) % 60
        val cs = (t % 1000L) / 10
        val base = if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        else String.format(Locale.US, "%d:%02d", m, s)
        return if (centis) base + String.format(Locale.US, ".%02d", cs) else base
    }

    private fun fmtDur(ms: Long): String {
        val mins = max(0L, ms) / 60_000L
        val h = mins / 60
        val m = mins % 60
        return if (h > 0) "$h j $m m" else "$m m"
    }

    private fun fmtSpeed(b: Long): String = when {
        b < 1024 -> "$b B/s"
        b < 1024 * 1024 -> String.format(Locale.US, "%.1f KB/s", b / 1024.0)
        else -> String.format(Locale.US, "%.1f MB/s", b / 1048576.0)
    }

    private fun fmtShort(b: Long): String = when {
        b < 1024 -> "${b}B"
        b < 1024 * 1024 -> "${b / 1024}K"
        else -> "${b / 1048576}M"
    }

    // ---------- FPS & cuaca ----------

    private fun manageFps() {
        val want = pb("showFps", false)
        if (want && !fpsRunning) {
            fpsRunning = true; frames = 0
            Choreographer.getInstance().postFrameCallback(frameCb)
        } else if (!want && fpsRunning) fpsRunning = false
    }

    private fun weatherInfo(c: Int): Pair<String, String> = when (c) {
        0 -> "☀" to "Cerah"
        1, 2 -> "🌤" to "Cerah berawan"
        3 -> "☁" to "Berawan"
        45, 48 -> "🌫" to "Berkabut"
        in 51..57 -> "🌦" to "Gerimis"
        in 61..67 -> "🌧" to "Hujan"
        in 71..77 -> "❄" to "Salju"
        in 80..82 -> "🌧" to "Hujan lebat"
        85, 86 -> "❄" to "Salju lebat"
        in 95..99 -> "⛈" to "Badai petir"
        else -> "🌡" to "Cuaca"
    }

    private fun maybeFetchWeather() {
        if (!pb("showWeather", true)) return
        val now = SystemClock.elapsedRealtime()
        if (lastWeather != 0L && now - lastWeather < 30 * 60 * 1000L) return
        lastWeather = now
        Thread {
            try {
                var lat = -6.2
                var lon = 106.8167
                var city = "Jakarta"
                if (checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                    val lm = getSystemService(LocationManager::class.java)
                    val loc = listOf("network", "passive", "gps").mapNotNull {
                        try { lm.getLastKnownLocation(it) } catch (e: Exception) { null }
                    }.maxByOrNull { it.time }
                    if (loc != null) {
                        lat = loc.latitude; lon = loc.longitude; city = "Lokasi saya"
                        Prefs.setFloat(this, "lat", lat.toFloat()); Prefs.setFloat(this, "lon", lon.toFloat())
                        prDay = 0
                        try {
                            @Suppress("DEPRECATION")
                            val ad = Geocoder(this, Locale("id", "ID")).getFromLocation(lat, lon, 1)?.firstOrNull()
                            city = ad?.locality ?: ad?.subAdminArea ?: city
                        } catch (_: Exception) {}
                    }
                }
                val url = URL("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,weather_code&timezone=auto")
                val conn = url.openConnection() as HttpURLConnection
                conn.connectTimeout = 8000; conn.readTimeout = 8000
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val cur = JSONObject(body).getJSONObject("current")
                val t = Math.round(cur.getDouble("temperature_2m")).toInt()
                val (ic, d) = weatherInfo(cur.getInt("weather_code"))
                handler.post { wTemp = t; wIcon = ic; wDesc = d; wCity = city }
            } catch (e: Exception) {
                handler.post { lastWeather = SystemClock.elapsedRealtime() - 25 * 60 * 1000L }
            }
        }.start()
    }

    // ---------- aktivitas pill ----------

    private fun buildActs(prio: MutableList<Act>): List<Act> {
        val nowMs = System.currentTimeMillis()
        val nowEl = SystemClock.elapsedRealtime()

        val ci = callInfo
        if (ci != null && pb("showCall", true) && (!ci.incoming || callHidden)) {
            if (ci.incoming) {
                prio += Act("call", "📞 ${ci.name}", "Panggilan masuk", GREEN, "📞", GREEN, GREEN)
            } else {
                // panggilan berlangsung: ikon telepon + durasi di kiri, gelombang suara hijau di kanan
                prio += Act("call", "📞 ${fmtMs(nowEl - callStart, false)}", "", GREEN, "📞", GREEN, GREEN, eq = true)
            }
        }
        if (pb("showRinger", true) && ringerAt != 0L && nowEl - ringerAt < 2500L) {
            val (ic, lb) = when (ringerMode) {
                AudioManager.RINGER_MODE_SILENT -> "🔕" to "Silent"
                AudioManager.RINGER_MODE_VIBRATE -> "📳" to "Getar"
                else -> "🔔" to "Ring"
            }
            prio += Act("ringer", ic, lb, Color.WHITE, ic)
        }
        val pi = IslandBus.progress
        if (pb("showProgress", true) && pi != null && nowMs - pi.time < 90_000L) {
            prio += Act("progress", "⬇ ${pi.title}", "${pi.pct}%", BLUE, "${pi.pct}%", BLUE, progress = pi.pct)
        }
        if (pb("showPrayer", true)) {
            ensurePrayer()
            val nh = hoursNow()
            for (i in prayerIdx) {
                if (abs(nh - prTimes[i]) < 1.0 / 60.0) {
                    prio += Act("adzan", "🕌 Waktu ${prayerNames[i]}", fmtHM(prTimes[i]), GREEN, "🕌", GREEN, GREEN)
                    break
                }
            }
        }
        val nTitle = IslandBus.title
        if (pb("showNotif", true) && !pb("cardNotif", true) && nTitle != null && nowMs - IslandBus.time < 5000) {
            prio += Act("notif", "🔔 ${IslandBus.app}", nTitle, Color.WHITE, "🔔")
        }
        val paid = IslandBus.paidAmount
        if (pb("showPaid", true) && paid != null && nowMs - IslandBus.paidTime < 6000) {
            prio += Act("paid", "✓ Dibayar", paid, GREEN, "✓", GREEN, GREEN)
        }
        if (timerDoneAt != 0L && nowEl - timerDoneAt < 10_000L) {
            prio += Act("timerdone", "⏰ Timer selesai", "00:00", ORANGE, "⏰", ORANGE, ORANGE)
        }
        if (playing && curTitle != null) {
            prio += Act("media", "$curTitle", "", GREEN, "♪", GREEN, Color.WHITE, eq = pb("fxEq", true), cover = true)
        }
        if (tmRunning) {
            prio += Act("timer", "⏳ Timer", fmtMs(((tmRemaining() + 999) / 1000) * 1000, false), ORANGE, "⏳", ORANGE)
        }
        if (swRunning) {
            prio += Act("sw", "⏱ Stopwatch", fmtMs(swElapsed(), false), ORANGE, "⏱", ORANGE)
        }
        if (charging && pb("showBattery", true)) {
            prio += Act("charge", "Mengisi", "$battery%", GREEN, "$battery", GREEN, Color.WHITE, battery = true)
        }

        val others = ArrayList<Act>()
        if (pb("showBattery", true) && !charging) {
            val c = if (battery <= 15) ORANGE else Color.WHITE
            others += Act("bat", "Baterai", "$battery%", c, "$battery", c, battery = true)
        }
        val t = wTemp
        if (pb("showWeather", true) && t != null) others += Act("weather", "$wIcon $t°C", wCity, BLUE, "$t°", BLUE)
        if (pb("showPrayer", true)) {
            val (pi2, pt) = nextPrayer()
            others += Act("prayer", "🕌 ${prayerNames[pi2]}", fmtHM(pt), GREEN, fmtHM(pt), GREEN)
        }
        val al = nextAlarm
        if (pb("showAlarm", true) && al != null && al - System.currentTimeMillis() in 0..43_200_000L) {
            val s = fmtTime.format(Date(al))
            others += Act("alarm", "⏰ Alarm", s, PURPLE, s, PURPLE)
        }
        if (pb("showNet", true)) others += Act("net", "Internet", "↓ ${fmtSpeed(speed)}", BLUE, fmtShort(speed), BLUE)
        if (pb("showFps", false)) others += Act("fps", "FPS", "$fps", GREEN, "$fps", GREEN)
        if (pb("showClock", false) || (others.isEmpty() && prio.isEmpty())) {
            val time = fmtTime.format(Date())
            others += Act("clock", time, SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(Date()), Color.WHITE, time)
        }
        val rot = if (others.isEmpty()) 0 else (ticks / 4) % others.size
        return prio + others.drop(rot) + others.take(rot)
    }

    private fun update() {
        ticks++
        if (ticks % 10 == 1) {
            nextAlarm = try { getSystemService(AlarmManager::class.java).nextAlarmClock?.triggerTime } catch (e: Exception) { null }
        }
        val okShow = !isLandscape() && inSchedule()
        if (!okShow) {
            hidden = true
            if (expanded) setExpanded(false)
            root.visibility = View.GONE
            bubble.visibility = View.GONE
            fpsRunning = false
            return
        }

        val rx = TrafficStats.getTotalRxBytes()
        if (lastRx > 0 && rx != TrafficStats.UNSUPPORTED.toLong()) speed = (rx - lastRx).coerceAtLeast(0L)
        lastRx = rx
        netGraph.push(speed.toFloat())
        fps = frames; frames = 0
        manageFps()
        refreshController()
        checkTimers()
        maybeFetchWeather()

        val prio = ArrayList<Act>()
        val acts = buildActs(prio)
        val p = acts[0]

        val topTag = prio.firstOrNull()?.tag
        if (topTag != lastTopTag) {
            if (topTag == "notif" || topTag == "call" || topTag == "paid" || topTag == "timerdone" || topTag == "ringer" || topTag == "adzan") fx()
            lastTopTag = topTag
        }

        val show = pb("alwaysShow", true) || prio.isNotEmpty() || expanded
        hidden = !show
        root.visibility = if (show) View.VISIBLE else View.GONE

        leftTv.text = p.left; leftTv.setTextColor(tc(p.leftColor))
        rightTv.text = p.right; rightTv.setTextColor(tc(p.rightColor))
        val cv = curCover
        if (p.cover && cv != null) {
            if (shownCover !== cv) { pillIcon.setImageBitmap(cv); shownCover = cv }
            pillIcon.visibility = View.VISIBLE
        } else pillIcon.visibility = View.GONE
        pillEq.visibility = if (p.eq) View.VISIBLE else View.GONE
        pillEq.color = tc(GREEN)
        pillEq.active = p.eq
        pillBat.visibility = if (p.battery) View.VISIBLE else View.GONE
        if (p.battery) pillBat.set(battery, charging, tc(Color.WHITE))
        if (p.progress >= 0 && !expanded) {
            val plp = progBar.layoutParams as FrameLayout.LayoutParams
            plp.topMargin = pillH() - dp(5)
            plp.leftMargin = dp(14)
            plp.width = max(1, (lp.width - dp(28)) * p.progress / 100)
            progBar.layoutParams = plp
            progBar.visibility = View.VISIBLE
        } else progBar.visibility = View.GONE

        val sec = acts.getOrNull(1)
        val wantBubble = show && !expanded && anim?.isRunning != true && pb("dual", true) && sec != null
        if (wantBubble && sec != null) {
            bubble.text = sec.bubble
            bubble.setTextColor(tc(sec.bubbleColor))
            lp2.x = lp.x + lp.width / 2 + baseH() / 2 + dp(6)
            bubble.visibility = View.VISIBLE
            try { wm.updateViewLayout(bubble, lp2) } catch (_: Exception) {}
        } else bubble.visibility = View.GONE

        if (expanded) refreshPanel()
    }

    // ---------- panggilan ----------

    private fun handleCall(info: CallInfo?) {
        val old = callInfo
        callInfo = info
        if (info == null) { callCard.dismiss(); callHidden = false; return }
        if (!info.incoming && (old == null || old.incoming)) callStart = SystemClock.elapsedRealtime()
        if (old != null && old.key == info.key && old.incoming == info.incoming) return
        if (info.incoming && pb("showCall", true) && !isLandscape()) {
            callHidden = false
            callCard.show(info) { callHidden = true }
            fx()
        } else callCard.dismiss()
    }

    // ---------- efek ----------

    private fun fx() {
        if (pb("fxShake", true)) shake()
        if (pb("fxWave", true)) wave()
    }

    private fun shake() {
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 420
            addUpdateListener {
                val v = it.animatedValue as Float
                lp.x = collX() + (sin(v * Math.PI * 6) * dp(8) * (1 - v)).toInt()
                try { wm.updateViewLayout(root, lp) } catch (_: Exception) {}
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(a: Animator) {
                    lp.x = if (expanded) 0 else collX()
                    try { wm.updateViewLayout(root, lp) } catch (_: Exception) {}
                }
            })
            start()
        }
    }

    private fun wave() {
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 650
            repeatCount = 1
            addUpdateListener {
                val v = it.animatedValue as Float
                val a = (sin(v * Math.PI) * 255).toInt()
                bg.setStroke(dp(3), Color.argb(a, 120, 200, 255))
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(a: Animator) { styleBg() }
            })
            start()
        }
    }

    // ---------- animasi buka ----------

    private fun playOpen() {
        if (expanded || hidden) return
        when (Prefs.int(this, "openAnim", 0)) {
            1 -> growIn()
            2 -> glow(0xFFFF9F0A.toInt(), 2)
            3 -> sweep()
        }
    }

    private fun growIn() {
        val full = collW()
        ValueAnimator.ofFloat(0.3f, 1f).apply {
            duration = 450
            interpolator = OvershootInterpolator(1.2f)
            addUpdateListener {
                lp.width = (full * (it.animatedValue as Float)).toInt()
                try { wm.updateViewLayout(root, lp) } catch (_: Exception) {}
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(a: Animator) {
                    lp.width = full
                    try { wm.updateViewLayout(root, lp) } catch (_: Exception) {}
                }
            })
            start()
        }
    }

    private fun glow(color: Int, pulses: Int) {
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 600
            repeatCount = pulses - 1
            addUpdateListener {
                val v = it.animatedValue as Float
                val a = (sin(v * Math.PI) * 255).toInt()
                bg.setStroke(dp(4), (color and 0x00FFFFFF) or (a shl 24))
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(a: Animator) { styleBg() }
            })
            start()
        }
    }

    private fun sweep() {
        ValueAnimator.ofFloat(0f, 360f).apply {
            duration = 900
            addUpdateListener {
                bg.setStroke(dp(3), Color.HSVToColor(floatArrayOf(it.animatedValue as Float, 0.8f, 1f)))
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(a: Animator) { styleBg() }
            })
            start()
        }
    }

    // ---------- panel ----------

    private fun touchExpand() {
        if (!expanded) return
        handler.removeCallbacks(collapseRun)
        handler.postDelayed(collapseRun, 8000)
    }

    private fun availablePages(): List<Int> {
        val l = ArrayList<Int>()
        if (controller != null) l += PG_MUSIC
        l += PG_TOOLS
        if (pb("showCalendar", true)) l += PG_CAL
        if (pb("showNet", true)) l += PG_NET
        if (timerPinned || swElapsed() > 0L || tmRunning || tmLeft > 0L) l += PG_TIMER
        if (nextAlarm != null) l += PG_SLEEP
        if (pb("showWater", true)) l += PG_WATER
        if (pb("showPrayer", true)) l += PG_PRAYER
        return l
    }

    private fun showPageInternal(p: Int) {
        currentPage = p
        for ((id, v) in pageViews) v.visibility = if (id == p) View.VISIBLE else View.GONE
        updateDots()
    }

    private fun updateDots() {
        val l = availablePages()
        dotsTv.visibility = if (expanded && l.size > 1) View.VISIBLE else View.GONE
        dotsTv.text = l.joinToString("  ") { if (it == currentPage) "●" else "○" }
    }

    private fun goToPage(p: Int) {
        showPageInternal(p)
        if (expanded) {
            animateTo(expW(), expH(), null)
            pageViews[p]?.let { it.alpha = 0f; it.animate().alpha(1f).setDuration(160).start() }
            refreshPanel()
        }
    }

    private fun pageStep(d: Int) {
        val l = availablePages()
        val n = l.indexOf(currentPage) + d
        if (n in l.indices) goToPage(l[n])
    }

    private fun refreshPanel() {
        val av = availablePages()
        if (currentPage !in av) { goToPage(av.first()); return }
        updateDots()
        when (currentPage) {
            PG_MUSIC -> refreshMusic()
            PG_TOOLS -> refreshTools()
            PG_TIMER -> refreshTimer()
            PG_NET -> refreshNet()
            PG_CAL -> calView.invalidate()
            PG_WATER -> refreshWater()
            PG_PRAYER -> refreshPrayer()
            else -> refreshSleep()
        }
    }

    private fun refreshMusic() {
        titleTv.text = curTitle ?: "Tidak ada media diputar"
        artistTv.text = curArtist ?: ""
        val cv = curCover
        if (shownCover !== cv) {
            if (cv != null) coverIv.setImageBitmap(cv) else coverIv.setImageDrawable(null)
            shownCover = cv
        }
        mEq.active = playing && pb("fxEq", true)
        mEq.visibility = if (pb("fxEq", true)) View.VISIBLE else View.GONE
        playBtn.setImageResource(if (playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play)
        if (curDuration > 0) {
            val pos = currentPosition()
            seek.progress = pos.toFloat() / curDuration
            curTv.text = fmtMs(pos, false)
            remTv.text = "-" + fmtMs(curDuration - pos, false)
        } else {
            seek.progress = 0f; curTv.text = ""; remTv.text = ""
        }
        likeTv.text = if (liked) "♥" else "♡"
        likeTv.setTextColor(if (liked) PINK else if (lightPill()) DARK else Color.WHITE)
        if (volRow.visibility == View.VISIBLE) {
            try {
                val am = getSystemService(AudioManager::class.java)
                volSeek.progress = am.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            } catch (_: Exception) {}
        }
    }

    private fun refreshTools() {
        val now = Date()
        timeTv.text = fmtTime.format(now)
        dateTv.text = fmtDate.format(now)
        val al = nextAlarm
        alarmTv.text = if (al != null) "⏰ ${fmtTime.format(Date(al))} · ${fmtDur(al - System.currentTimeMillis())}" else ""
        batTv.text = "▮ $battery%"
        minTv.text = "${Prefs.int(this, "tmMin", 5)} mnt"
        torchTv.text = if (torchOn) "Senter ON" else "Senter"
    }

    private fun refreshTimer() {
        tickView.visibility = if (timerMode) View.VISIBLE else View.GONE
        if (!timerMode) {
            tmLabel.text = "Stopwatch" + if (swRunning) "" else " · jeda"
            tmBig.text = fmtMs(swElapsed(), true)
            tmPlay.text = if (swRunning) "⏸" else "▶"
        } else {
            tmLabel.text = "Timer" + if (tmRunning) "" else " · jeda"
            val rem = if (tmRunning || tmLeft > 0L) tmRemaining() else Prefs.int(this, "tmMin", 5) * 60_000L
            tmBig.text = fmtMs(((rem + 999) / 1000) * 1000, false)
            tmPlay.text = if (tmRunning) "⏸" else "▶"
            val total = if (tmTotal > 0L) tmTotal else Prefs.int(this, "tmMin", 5) * 60_000L
            tickView.set(rem.toFloat() / total, ORANGE)
        }
    }

    private fun refreshNet() {
        netNow.text = "↓ ${fmtSpeed(speed)}"
        netPeak.text = "puncak ${fmtSpeed(netGraph.peak().toLong())}"
    }

    private fun refreshSleep() {
        val al = nextAlarm
        if (al == null) {
            wakeTv.text = "Belum ada alarm"; wakeTime.text = "--:--"; sleepTv.text = ""
            sleepView.set(0f, "--", "")
            return
        }
        val rem = al - System.currentTimeMillis()
        val a = Calendar.getInstance().apply { timeInMillis = al }
        val n = Calendar.getInstance()
        val sameDay = a.get(Calendar.DAY_OF_YEAR) == n.get(Calendar.DAY_OF_YEAR) && a.get(Calendar.YEAR) == n.get(Calendar.YEAR)
        wakeTv.text = "Bangun · ${if (sameDay) "hari ini" else "besok"}"
        wakeTime.text = fmtTime.format(Date(al))
        sleepTv.text = "🌙 Tidur — ${fmtDur(rem)}"
        val h = max(0L, rem) / 3_600_000L
        val m = (max(0L, rem) / 60_000L) % 60
        sleepView.set(1f - (rem / 43_200_000f).coerceIn(0f, 1f), String.format(Locale.US, "%d:%02d", h, m), "tersisa")
    }

    private fun animateTo(tw: Int, th: Int, onEnd: (() -> Unit)?) {
        val fw = lp.width
        val fh = lp.height
        val fx = lp.x
        val tx = if (expanded) 0 else collX()
        anim?.cancel()
        anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 320
            interpolator = OvershootInterpolator(0.7f)
            addUpdateListener {
                val f = it.animatedValue as Float
                lp.width = (fw + (tw - fw) * f).toInt()
                lp.height = (fh + (th - fh) * f).toInt()
                lp.x = (fx + (tx - fx) * f).toInt()
                setCorner(min(lp.height / 2f, dp(30).toFloat()))
                try { wm.updateViewLayout(root, lp) } catch (_: Exception) {}
            }
            addListener(object : AnimatorListenerAdapter() {
                private var cancelled = false
                override fun onAnimationCancel(a: Animator) { cancelled = true }
                override fun onAnimationEnd(a: Animator) { if (!cancelled) onEnd?.invoke() }
            })
            start()
        }
    }

    /** Konten tumbuh bersama island dan "keluar dari blur" (liquid expansion). */
    private fun liquidIn() {
        panel.alpha = 0f; panel.scaleX = 0.9f; panel.scaleY = 0.9f
        panel.animate().alpha(1f).scaleX(1f).scaleY(1f).setStartDelay(80).setDuration(280).start()
        if (Build.VERSION.SDK_INT >= 31 && pb("fxBlur", true)) {
            ValueAnimator.ofFloat(26f, 0f).apply {
                duration = 420
                addUpdateListener { a ->
                    val r = a.animatedValue as Float
                    panel.setRenderEffect(if (r < 0.5f) null else RenderEffect.createBlurEffect(r, r, Shader.TileMode.CLAMP))
                }
                start()
            }
        }
    }

    private fun setExpanded(v: Boolean) {
        if (expanded == v) return
        expanded = v
        handler.removeCallbacks(collapseRun)
        if (v) {
            bubble.visibility = View.GONE
            showPageInternal(if (controller != null) PG_MUSIC else PG_TOOLS)
            panel.visibility = View.VISIBLE
            liquidIn()
            if (pb("haptic", true)) root.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            handler.postDelayed(collapseRun, 8000)
            handler.removeCallbacks(fastTick)
            handler.post(fastTick)
            animateTo(expW(), expH(), null)
        } else {
            timerPinned = false
            dotsTv.visibility = View.GONE
            panel.animate().alpha(0f).setStartDelay(0).setDuration(140).start()
            animateTo(collW(), pillH()) { panel.visibility = View.GONE }
        }
    }

    // ---------- easter egg ----------

    private fun showEgg() {
        val msg = "* You're filled with DETERMINATION."
        val tvE = TextView(this).apply {
            typeface = Typeface.MONOSPACE; setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setPadding(dp(16), dp(14), dp(16), dp(14)); minLines = 2
        }
        val inner = FrameLayout(this).apply {
            background = GradientDrawable().apply { setColor(Color.BLACK); setStroke(dp(3), Color.WHITE) }
            setPadding(dp(4), dp(4), dp(4), dp(4))
            addView(tvE)
        }
        val gdr = GradientDrawable().apply { setColor(Color.BLACK); cornerRadius = dp(14).toFloat(); setStroke(dp(2), Color.RED) }
        val outer = FrameLayout(this).apply {
            setPadding(dp(4), dp(4), dp(4), dp(4)); background = gdr; addView(inner)
        }
        val p = WindowManager.LayoutParams(
            minOf(dp(340), resources.displayMetrics.widthPixels - dp(24)), WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = dp(70) }
        try { wm.addView(outer, p) } catch (e: Exception) { return }
        val rb = ValueAnimator.ofFloat(0f, 360f).apply {
            duration = 1500; repeatCount = ValueAnimator.INFINITE
            addUpdateListener { gdr.setStroke(dp(2), Color.HSVToColor(floatArrayOf(it.animatedValue as Float, 1f, 1f))) }
            start()
        }
        var i = 0
        val typer = object : Runnable {
            override fun run() {
                i++
                tvE.text = msg.substring(0, min(i, msg.length))
                if (i < msg.length) handler.postDelayed(this, 45)
                else handler.postDelayed({
                    rb.cancel()
                    try { wm.removeView(outer) } catch (_: Exception) {}
                }, 2500)
            }
        }
        handler.post(typer)
    }
}
