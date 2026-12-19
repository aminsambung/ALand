package com.aminsambung.aland

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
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
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.location.Geocoder
import android.location.LocationManager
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
import android.text.TextUtils
import android.util.TypedValue
import android.view.Choreographer
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val GREEN = 0xFF30D158.toInt()
private const val BLUE = 0xFF64D2FF.toInt()
private const val ORANGE = 0xFFFF9F0A.toInt()

/** Satu "aktivitas" yang bisa tampil di pill utama (left/right) dan di bubble kedua (bubble). */
private class Act(
    val left: String,
    val right: String,
    val rightColor: Int = Color.WHITE,
    val bubble: String = right,
    val bubbleColor: Int = Color.WHITE,
    val leftColor: Int = Color.WHITE
)

class IslandService : Service() {

    private lateinit var wm: WindowManager
    private lateinit var lp: WindowManager.LayoutParams
    private lateinit var lp2: WindowManager.LayoutParams
    private lateinit var root: FrameLayout
    private lateinit var bg: GradientDrawable
    private lateinit var bubble: TextView
    private lateinit var bgBubble: GradientDrawable
    private lateinit var leftTv: TextView
    private lateinit var rightTv: TextView
    private lateinit var panel: LinearLayout
    private lateinit var titleTv: TextView
    private lateinit var artistTv: TextView
    private lateinit var infoTv: TextView
    private lateinit var playBtn: ImageButton
    private val ctrlBtns = ArrayList<ImageButton>()
    private lateinit var card: NotifCard

    private val handler = Handler(Looper.getMainLooper())
    private var anim: ValueAnimator? = null
    private var expanded = false
    private var attached = false
    private var ticks = 0

    private var battery = 0
    private var charging = false
    private var lastRx = 0L
    private var speed = 0L

    private var controller: MediaController? = null
    private var playing = false
    private var curTitle: String? = null
    private var curArtist: String? = null

    // FPS
    private var fpsRunning = false
    private var frames = 0
    private var fps = 0
    private val frameCb = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            frames++
            if (fpsRunning) Choreographer.getInstance().postFrameCallback(this)
        }
    }

    // Cuaca
    private var wTemp: Int? = null
    private var wIcon = ""
    private var wDesc = ""
    private var wCity = ""
    private var lastWeather = 0L

    private val collapseRun = Runnable { setExpanded(false) }
    private val tick = object : Runnable {
        override fun run() { update(); handler.postDelayed(this, 1000) }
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

    private fun pb(k: String, d: Boolean) = Prefs.bool(this, k, d)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        card = NotifCard(this, wm, handler)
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
        IslandBus.onNotif = { d ->
            if (pb("showNotif", true) && pb("cardNotif", true) && !isLandscape()) card.show(d)
        }
        handler.post(tick)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (attached) { lastWeather = 0L; applyPrefs(); update() }
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (attached) { applyPrefs(); update() }
    }

    override fun onDestroy() {
        IslandBus.onNotif = null
        if (::card.isInitialized) card.destroy()
        handler.removeCallbacksAndMessages(null)
        fpsRunning = false
        anim?.cancel()
        try { unregisterReceiver(batRx) } catch (_: Exception) {}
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

    private fun tv(sizeSp: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        setTextColor(color); setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun buildViews() {
        root = FrameLayout(this)
        bg = GradientDrawable().apply { setColor(Color.BLACK); cornerRadius = dp(18).toFloat() }
        root.background = bg
        root.setOnClickListener { setExpanded(!expanded) }

        val pill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), 0, dp(14), 0)
        }
        leftTv = tv(12f, Color.WHITE, true).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
        rightTv = tv(12f, Color.WHITE, true).apply { maxLines = 1; gravity = Gravity.END }
        pill.addView(leftTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        pill.addView(rightTv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        root.addView(pill, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, dp(36)))

        panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(18), dp(4), dp(18), dp(12))
            visibility = View.GONE
        }
        titleTv = tv(16f, Color.WHITE, true).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
        artistTv = tv(13f, 0xFFB0B0B0.toInt()).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
        infoTv = tv(12f, 0xFF9A9A9A.toInt()).apply { maxLines = 2; gravity = Gravity.CENTER }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        fun btn(icon: Int, onClick: () -> Unit) = ImageButton(this).apply {
            setImageResource(icon); setColorFilter(Color.WHITE)
            setBackgroundColor(Color.TRANSPARENT)
            setOnClickListener {
                onClick()
                handler.removeCallbacks(collapseRun); handler.postDelayed(collapseRun, 6000)
            }
        }
        val prev = btn(android.R.drawable.ic_media_previous) { controller?.transportControls?.skipToPrevious() }
        playBtn = btn(android.R.drawable.ic_media_play) {
            val c = controller
            if (c?.playbackState?.state == PlaybackState.STATE_PLAYING) c.transportControls.pause()
            else c?.transportControls?.play()
        }
        val next = btn(android.R.drawable.ic_media_next) { controller?.transportControls?.skipToNext() }
        for (b in listOf(prev, playBtn, next)) row.addView(b, LinearLayout.LayoutParams(dp(56), dp(48)))
        ctrlBtns.addAll(listOf(prev, playBtn, next))
        val wrap = LinearLayout.LayoutParams.WRAP_CONTENT
        val match = LinearLayout.LayoutParams.MATCH_PARENT
        panel.addView(titleTv, LinearLayout.LayoutParams(match, wrap))
        panel.addView(artistTv, LinearLayout.LayoutParams(match, wrap))
        panel.addView(row, LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(6) })
        panel.addView(infoTv, LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(4) })
        root.addView(panel, FrameLayout.LayoutParams(match, match).apply { topMargin = dp(40) })

        // Bubble kedua (aktivitas ganda)
        bgBubble = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.BLACK) }
        bubble = tv(11f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER; maxLines = 1; background = bgBubble
            visibility = View.GONE
        }
    }

    private fun isGlass() = pb("glass", false)

    /** Di mode kaca (latar putih) warna teks disesuaikan agar terbaca. */
    private fun tc(c: Int): Int {
        if (!isGlass()) return c
        return when (c) {
            Color.WHITE -> 0xFF1C1C1E.toInt()
            GREEN -> 0xFF1E8E3E.toInt()
            BLUE -> 0xFF0A60C8.toInt()
            ORANGE -> 0xFFB35C00.toInt()
            else -> c
        }
    }

    private fun isLandscape() = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    private fun applyPrefs() {
        val glass = isGlass()
        val alpha = Prefs.int(this, "opacity", 100) * 255 / 100
        for (d in listOf(bg, bgBubble)) {
            if (glass) {
                d.orientation = GradientDrawable.Orientation.TOP_BOTTOM
                d.colors = intArrayOf(0xCCFFFFFF.toInt(), 0x99FFFFFF.toInt())
                d.setStroke(dp(2), 0xE6FFFFFF.toInt())
            } else {
                d.setColor(Color.BLACK)
                if (pb("outline", false)) d.setStroke(dp(1), 0x66FFFFFF) else d.setStroke(0, 0)
            }
            d.alpha = alpha
        }
        val titleC = if (glass) 0xFF1C1C1E.toInt() else Color.WHITE
        val subC = if (glass) 0xFF5C5C61.toInt() else 0xFFB0B0B0.toInt()
        titleTv.setTextColor(titleC); artistTv.setTextColor(subC); infoTv.setTextColor(subC)
        for (b in ctrlBtns) b.setColorFilter(titleC)
        lp.y = dp(Prefs.int(this, "top", 8))
        lp2.y = lp.y
        if (!expanded) lp.width = dp(Prefs.int(this, "width", 160))
        if (attached) {
            try { wm.updateViewLayout(root, lp) } catch (_: Exception) {}
            try { wm.updateViewLayout(bubble, lp2) } catch (_: Exception) {}
        }
    }

    // ---------- Data ----------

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

    /** Ambil cuaca dari Open-Meteo (tanpa API key). Lokasi dari lokasi terakhir; default Jakarta. */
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
                // coba lagi 5 menit kemudian
                handler.post { lastWeather = SystemClock.elapsedRealtime() - 25 * 60 * 1000L }
            }
        }.start()
    }

    // ---------- Aktivitas ----------

    private fun buildActs(prio: MutableList<Act>): List<Act> {
        val nowMs = System.currentTimeMillis()
        val nTitle = IslandBus.title
        if (pb("showNotif", true) && !pb("cardNotif", true) && nTitle != null && nowMs - IslandBus.time < 5000) {
            prio += Act("🔔 ${IslandBus.app}", nTitle, Color.WHITE, "🔔")
        }
        if (playing && curTitle != null) {
            prio += Act("♪ $curTitle", "▮▮▮", GREEN, "♪", GREEN)
        }
        if (charging && pb("showBattery", true)) {
            prio += Act("⚡ Mengisi", "$battery%", GREEN, "$battery", GREEN, GREEN)
        }
        val others = ArrayList<Act>()
        if (pb("showBattery", true) && !charging) {
            others += Act("Baterai", "$battery%", if (battery <= 15) ORANGE else Color.WHITE, "$battery",
                if (battery <= 15) ORANGE else Color.WHITE)
        }
        val t = wTemp
        if (pb("showWeather", true) && t != null) {
            others += Act("$wIcon $t°C", wCity, BLUE, "$t°", BLUE)
        }
        if (pb("showNet", true)) {
            others += Act("Internet", "↓ ${fmtSpeed(speed)}", BLUE, fmtShort(speed), BLUE)
        }
        if (pb("showFps", false)) {
            others += Act("FPS", "$fps", GREEN, "$fps", GREEN)
        }
        if (pb("showClock", false) || (others.isEmpty() && prio.isEmpty())) {
            val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
            val date = SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(Date())
            others += Act(time, date, Color.WHITE, time)
        }
        val rot = if (others.isEmpty()) 0 else (ticks / 4) % others.size
        val rotated = others.drop(rot) + others.take(rot)
        return prio + rotated
    }

    private fun update() {
        ticks++
        val rx = TrafficStats.getTotalRxBytes()
        if (lastRx > 0 && rx != TrafficStats.UNSUPPORTED.toLong()) speed = (rx - lastRx).coerceAtLeast(0L)
        lastRx = rx
        fps = frames; frames = 0
        manageFps()
        refreshController()
        maybeFetchWeather()

        val prio = ArrayList<Act>()
        val acts = buildActs(prio)
        val p = acts[0]
        leftTv.text = p.left; leftTv.setTextColor(tc(p.leftColor))
        rightTv.text = p.right; rightTv.setTextColor(tc(p.rightColor))

        val show = !isLandscape() && (pb("alwaysShow", true) || prio.isNotEmpty() || expanded)
        root.visibility = if (show) View.VISIBLE else View.GONE

        val sec = acts.getOrNull(1)
        val wantBubble = show && !expanded && anim?.isRunning != true && pb("dual", true) && sec != null
        if (wantBubble && sec != null) {
            bubble.text = sec.bubble
            bubble.setTextColor(tc(sec.bubbleColor))
            lp2.x = lp.width / 2 + dp(24)
            bubble.visibility = View.VISIBLE
            try { wm.updateViewLayout(bubble, lp2) } catch (_: Exception) {}
        } else bubble.visibility = View.GONE

        if (expanded) {
            titleTv.text = curTitle ?: "Tidak ada media diputar"
            artistTv.text = curArtist ?: ""
            playBtn.setImageResource(if (playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play)
            val parts = ArrayList<String>()
            val t = wTemp
            if (pb("showWeather", true) && t != null) parts += "$wIcon $t°C $wDesc · $wCity"
            if (pb("showFps", false)) parts += "$fps FPS"
            parts += "↓ ${fmtSpeed(speed)}"
            parts += "🔋 $battery%"
            infoTv.text = parts.joinToString("   |   ")
        }
    }

    private fun setExpanded(v: Boolean) {
        if (expanded == v) return
        expanded = v
        handler.removeCallbacks(collapseRun)
        if (v) {
            bubble.visibility = View.GONE
            panel.visibility = View.VISIBLE
            if (pb("haptic", true)) root.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            handler.postDelayed(collapseRun, 6000)
            update()
        }
        val screenW = resources.displayMetrics.widthPixels
        val tw = if (v) minOf(dp(340), screenW - dp(24)) else dp(Prefs.int(this, "width", 160))
        val th = if (v) dp(190) else dp(36)
        val fw = lp.width
        val fh = lp.height
        anim?.cancel()
        anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 300
            interpolator = OvershootInterpolator(0.7f)
            addUpdateListener {
                val f = it.animatedValue as Float
                lp.width = (fw + (tw - fw) * f).toInt()
                lp.height = (fh + (th - fh) * f).toInt()
                bg.cornerRadius = minOf(lp.height / 2f, dp(30).toFloat())
                try { wm.updateViewLayout(root, lp) } catch (_: Exception) {}
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(a: Animator) {
                    if (!v) panel.visibility = View.GONE
                }
            })
            start()
        }
    }
}
