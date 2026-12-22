package com.aminsambung.aland

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    companion object { var lastTab = 0 }

    private lateinit var sw: SwitchCompat
    private var eggTaps = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val names = listOf("Beranda", "Fitur", "Tampilan", "Tentang")
        val pages = listOf(homeTab(), featureTab(), looksTab(), aboutTab())
        val labels = ArrayList<TextView>()
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val holder = FrameLayout(this)

        fun select(i: Int) {
            lastTab = i
            pages.forEachIndexed { idx, v -> v.visibility = if (idx == i) View.VISIBLE else View.GONE }
            labels.forEachIndexed { idx, t ->
                t.setTypeface(null, if (idx == i) Typeface.BOLD else Typeface.NORMAL)
                t.setBackgroundColor(if (idx == i) 0x33888888 else 0)
            }
        }
        names.forEachIndexed { i, n ->
            val t = TextView(this).apply {
                text = n; gravity = android.view.Gravity.CENTER
                setPadding(0, dp(14), 0, dp(14))
                setOnClickListener { select(i) }
            }
            labels += t
            bar.addView(t, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            holder.addView(pages[i])
        }
        select(lastTab)

        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(bar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            addView(holder, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        })
    }

    // ---------- tab ----------

    private fun tab(build: (LinearLayout) -> Unit): ScrollView {
        val c = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(28))
        }
        build(c)
        return ScrollView(this).apply { addView(c) }
    }

    private fun homeTab() = tab { c ->
        text(c, "Aland", 28f, true)
        text(c, "Dynamic Island untuk Android: musik dengan cover & seek, panggilan, timer, stopwatch, alarm, cuaca, baterai, internet, FPS, dan kartu notifikasi kaca ala OneUI 10.", 14f, false)

        button(c, "1. Izinkan tampil di atas aplikasi lain") {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        button(c, "2. Izinkan akses notifikasi (musik, notifikasi, panggilan)") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        button(c, "3. Izinkan jawab/tolak panggilan dari island") {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.ANSWER_PHONE_CALLS), 3)
        }

        sw = SwitchCompat(this).apply {
            text = "Aktifkan Island"
            isChecked = Prefs.bool(this@MainActivity, "enabled", false) && Settings.canDrawOverlays(this@MainActivity)
            setPadding(0, dp(16), 0, dp(8))
        }
        sw.setOnCheckedChangeListener { _, on ->
            if (on) {
                if (!Settings.canDrawOverlays(this)) {
                    Toast.makeText(this, "Berikan izin overlay dulu (langkah 1)", Toast.LENGTH_LONG).show()
                    sw.isChecked = false
                    return@setOnCheckedChangeListener
                }
                val perms = ArrayList<String>()
                if (Build.VERSION.SDK_INT >= 33) perms += Manifest.permission.POST_NOTIFICATIONS
                if (!hasLocation()) perms += Manifest.permission.ACCESS_COARSE_LOCATION
                if (perms.isNotEmpty()) ActivityCompat.requestPermissions(this, perms.toTypedArray(), 1)
                Prefs.setBool(this, "enabled", true)
                refreshService()
            } else {
                Prefs.setBool(this, "enabled", false)
                stopService(Intent(this, IslandService::class.java))
            }
        }
        c.addView(sw)
        check(c, "Jalan otomatis setelah HP menyala", "boot", true)
    }

    private fun featureTab() = tab { c ->
        text(c, "Aktivitas", 18f, true)
        check(c, "Aktivitas ganda (bubble kedua di samping pill)", "dual", true)
        check(c, "Baterai & status mengisi", "showBattery", true)
        check(c, "Cuaca (butuh internet; izin lokasi opsional)", "showWeather", true) { on ->
            if (on && !hasLocation()) ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION), 2)
        }
        check(c, "Kecepatan internet", "showNet", true)
        check(c, "FPS layar", "showFps", false)
        check(c, "Jam & tanggal", "showClock", false)
        check(c, "Alarm berikutnya (kurang dari 12 jam)", "showAlarm", true)
        check(c, "Halaman kalender", "showCalendar", true)
        check(c, "Halaman minum air (catat 250 mL per tap)", "showWater", true)
        check(c, "Waktu shalat + pengingat di pill (perkiraan, metode Kemenag)", "showPrayer", true)
        check(c, "Panggilan masuk + durasi dan gelombang saat berbicara", "showCall", true)
        check(c, "Tanda Ring / Silent / Getar saat mode suara berubah", "showRinger", true)
        check(c, "Progres unduhan/pengantaran dari notifikasi (garis di pill)", "showProgress", true)
        check(c, "\"Dibayar\" saat bayar dengan HP (notifikasi dompet digital)", "showPaid", true)
        check(c, "Notifikasi masuk", "showNotif", true) { on ->
            if (on && !NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)) {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
        }

        text(c, "Kartu notifikasi (ala OneUI 10)", 18f, true)
        check(c, "Tampilkan notifikasi sebagai kartu kaca + balas cepat", "cardNotif", true)
        seek(c, "Durasi kartu (detik)", "cardSec", 2, 10, 5)
        seek(c, "Baris teks pesan di kartu", "cardLines", 1, 6, 2)
        check(c, "Blur latar kartu (eksperimental, Android 12+)", "cardBlur", false)
        button(c, "Tes kartu dengan balas cepat") { testCard(true) }
        button(c, "Tes kartu kapsul") { testCard(false) }

        text(c, "Jadwal", 18f, true)
        check(c, "Tampilkan island hanya pada jam yang dipilih", "schedOn", false)
        seek(c, "Dari jam", "schedFrom", 0, 23, 8)
        seek(c, "Sampai jam", "schedTo", 0, 23, 22)
    }

    private fun looksTab() = tab { c ->
        text(c, "Tema pill", 18f, true)
        val presets = listOf("Klasik", "Crystal Glass", "Halo", "Matcha", "Merah Sinyal", "Samudra", "Senja", "Aurora")
        val hs = HorizontalScrollView(this)
        val prow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        presets.forEach { n -> prow.addView(Button(this).apply { text = n; setOnClickListener { preset(n) } }) }
        hs.addView(prow)
        c.addView(hs)

        text(c, "Warna pill", 18f, true)
        modeRow(c, listOf("Hitam", "Solid", "Gradien"), "pillMode", 0)
        colorRow(c, "Warna solid / awal gradien", "colorA", Color.BLACK)
        colorRow(c, "Warna akhir gradien", "colorB", 0xFF5856D6.toInt())
        text(c, "Arah gradien", 14f, false)
        modeRow(c, listOf("Kiri → kanan", "Atas → bawah", "Diagonal ↘", "Diagonal ↗"), "gradDir", 0)
        seek(c, "Transparansi", "opacity", 20, 100, 100)
        check(c, "Gaya kaca OneUI 10 (putih tembus pandang, menimpa warna di atas)", "glass", false)
        check(c, "Garis tepi pill", "outline", false)
        colorRow(c, "Warna garis tepi", "outlineColor", 0x66FFFFFF)
        seek(c, "Tebal garis tepi (dp)", "outlineW", 1, 4, 1)

        text(c, "Ukuran pill", 18f, true)
        seek(c, "Lebar dasar (dp)", "width", 100, 260, 160)
        seek(c, "Tinggi dasar (dp)", "pillH", 24, 48, 36)
        seek(c, "Perbesar ke kiri (dp)", "extraL", 0, 80, 0)
        seek(c, "Perbesar ke kanan (dp)", "extraR", 0, 80, 0)
        seek(c, "Perbesar ke atas (dp)", "extraU", 0, 40, 0)
        seek(c, "Perbesar ke bawah (dp)", "extraD", 0, 60, 0)
        seek(c, "Jarak dari atas (dp)", "top", 0, 60, 8)
        check(c, "Mode notch (menempel ke tepi atas, cocok untuk kamera tengah)", "notch", false)
        check(c, "Selalu tampilkan pill (matikan = muncul hanya saat ada aktivitas)", "alwaysShow", true)

        text(c, "Ukuran teks", 18f, true)
        seek(c, "Teks di pill, panel, dan kartu (%)", "textScale", 70, 220, 100)

        text(c, "Panel ekspand", 18f, true)
        seek(c, "Lebar panel (dp)", "expW", 260, 480, 360)
        seek(c, "Tinggi panel musik (dp)", "musicH", 170, 380, 230)
        seek(c, "Target minum air (mL)", "waterGoal", 1000, 4000, 2000)

        text(c, "Animasi buka (saat layar menyala)", 18f, true)
        modeRow(c, listOf("Tanpa", "Obsidian", "Gerhana", "Lompatan cahaya"), "openAnim", 0)

        text(c, "Lainnya", 18f, true)
        check(c, "Getar saat dibuka", "haptic", true)
        check(c, "Liquid: konten keluar dari blur saat island membesar (Android 12+)", "fxBlur", true)
        check(c, "Equalizer 60 fps", "fxEq", true)
        check(c, "Goyang saat ada aktivitas baru", "fxShake", true)
        check(c, "Gelombang cahaya di tepi pill", "fxWave", true)
    }

    private fun aboutTab() = tab { c ->
        val v = TextView(this).apply {
            text = "Aland 2.0"; textSize = 24f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(8), 0, dp(8))
            setOnClickListener {
                eggTaps++
                if (eggTaps >= 7) {
                    eggTaps = 0
                    if (Prefs.bool(this@MainActivity, "enabled", false)) {
                        ContextCompat.startForegroundService(
                            this@MainActivity,
                            Intent(this@MainActivity, IslandService::class.java).setAction("egg")
                        )
                    } else Toast.makeText(this@MainActivity, "Nyalakan Island dulu", Toast.LENGTH_SHORT).show()
                }
            }
        }
        c.addView(v)
        text(c, "Apa yang ada di dalamnya:", 16f, true)
        text(c, "• Musik: cover per lagu, seek bar, suka/tidak suka, equalizer 60 fps\n" +
            "• Pill terbelah jadi dua (aktivitas ganda), mis. musik + timer\n" +
            "• Panel tombol: timer, stopwatch, senter, kamera, Wi-Fi, Bluetooth\n" +
            "• Sleep dial dari alarm berikutnya\n" +
            "• Panggilan masuk: jawab/tolak, geser ke atas untuk menyembunyikan\n" +
            "• \"Dibayar\" saat bayar dengan HP\n" +
            "• Kartu notifikasi kaca + balas cepat\n" +
            "• Mode notch, jadwal tampil, ukuran pill, efek\n" +
            "• Geser kiri/kanan di panel untuk pindah halaman, geser atas untuk menutup\n" +
            "• Gaya iPhone: timer dengan tombol jeda dan X + deret tick, grafik jaringan berwarna, baterai bergambar dengan petir\n" +
            "• Tema pill: warna solid atau gradien, garis tepi, kaca, ukuran bebas ke 4 arah, teks bisa diperbesar\n" +
            "• Halaman kalender, minum air, dan waktu shalat; panel musik lebih panjang dengan volume\n" +
            "• Animasi buka saat layar menyala; tombol \"Tandai dibaca\" di kartu notifikasi", 14f, false)
        text(c, "Batasan:", 16f, true)
        text(c, "• Aland memakai overlay biasa, bukan layanan aksesibilitas, jadi aplikasi bank tetap bisa dibuka. Konsekuensinya island tidak tampil di layar kunci.\n" +
            "• Tidak ada tombol screenshot dan \"screenshot bersih\" (butuh aksesibilitas).\n" +
            "• Waktu shalat dihitung di HP (perkiraan, bisa berbeda 1-3 menit dari jadwal resmi); lokasi memakai izin lokasi, tanpa itu dipakai Jakarta.\n" +
            "• FPS adalah frame rate layar, bukan FPS game.\n" +
            "• Merekam layar, detak jantung, glukosa, olahraga, lintasan balap, dan ISS di video itu adalah live activity khusus iPhone/Apple; tidak ada padanan di Android.", 14f, false)
    }

    // ---------- helper ----------

    private val palette = longArrayOf(
        0xFF000000, 0xFF1C1C1E, 0xFFFFFFFF, 0xFFFF3B30, 0xFFFF9500, 0xFFFFCC00, 0xFF34C759, 0xFF00C7BE,
        0xFF32ADE6, 0xFF007AFF, 0xFF5856D6, 0xFFAF52DE, 0xFFFF2D55, 0xFFA2845E, 0xFF8E8E93, 0xFFF2D7D5
    ).map { it.toInt() }

    private fun preset(name: String) {
        fun set(mode: Int, a: Long, b: Long, glass: Boolean, outline: Boolean, oc: Long, dir: Int) {
            Prefs.setInt(this, "pillMode", mode)
            Prefs.setInt(this, "colorA", a.toInt())
            Prefs.setInt(this, "colorB", b.toInt())
            Prefs.setBool(this, "glass", glass)
            Prefs.setBool(this, "outline", outline)
            Prefs.setInt(this, "outlineColor", oc.toInt())
            Prefs.setInt(this, "gradDir", dir)
        }
        when (name) {
            "Klasik" -> set(0, 0xFF000000, 0xFF000000, false, false, 0x66FFFFFF, 0)
            "Crystal Glass" -> set(0, 0xFF000000, 0xFF000000, true, true, 0xE6FFFFFF, 0)
            "Halo" -> set(0, 0xFF000000, 0xFF000000, false, true, 0xFF64D2FF, 0)
            "Matcha" -> set(2, 0xFF8FB996, 0xFF3D5A45, false, false, 0x66FFFFFF, 1)
            "Merah Sinyal" -> set(1, 0xFFE53935, 0xFFE53935, false, false, 0x66FFFFFF, 0)
            "Samudra" -> set(2, 0xFF0A84FF, 0xFF5E5CE6, false, false, 0x66FFFFFF, 0)
            "Senja" -> set(2, 0xFFFF9F0A, 0xFFFF2D55, false, false, 0x66FFFFFF, 0)
            "Aurora" -> set(2, 0xFF00C7BE, 0xFFAF52DE, false, true, 0x66FFFFFF, 2)
        }
        refreshService()
        recreate()
    }

    private fun modeRow(c: LinearLayout, labels: List<String>, key: String, def: Int) {
        val hs = HorizontalScrollView(this)
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val btns = ArrayList<Button>()
        fun paint() {
            val cur = Prefs.int(this, key, def)
            btns.forEachIndexed { i, b ->
                b.alpha = if (i == cur) 1f else 0.45f
                b.setTypeface(null, if (i == cur) Typeface.BOLD else Typeface.NORMAL)
            }
        }
        labels.forEachIndexed { i, n ->
            val b = Button(this).apply {
                text = n
                setOnClickListener { Prefs.setInt(this@MainActivity, key, i); paint(); refreshService() }
            }
            btns += b
            row.addView(b)
        }
        paint()
        hs.addView(row)
        c.addView(hs)
    }

    private fun colorRow(c: LinearLayout, label: String, key: String, def: Int) {
        val cur = Prefs.int(this, key, def)
        val tv = TextView(this).apply { setPadding(0, dp(12), 0, dp(4)) }
        fun setLabel(v: Int) { tv.text = String.format("%s: #%06X", label, v and 0xFFFFFF) }
        setLabel(cur)
        c.addView(tv)
        val hs = HorizontalScrollView(this)
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (col in palette) {
            val dot = View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL; setColor(col); setStroke(dp(1), 0x66888888)
                }
                setOnClickListener { Prefs.setInt(this@MainActivity, key, col); setLabel(col); refreshService() }
            }
            row.addView(dot, LinearLayout.LayoutParams(dp(38), dp(38)).apply { marginEnd = dp(8) })
        }
        hs.addView(row)
        c.addView(hs)
        val hex = EditText(this).apply { hint = "#RRGGBB atau #AARRGGBB"; setSingleLine(true) }
        val ok = Button(this).apply {
            text = "Pakai"
            setOnClickListener {
                try {
                    val v = Color.parseColor(hex.text.toString().trim())
                    Prefs.setInt(this@MainActivity, key, v)
                    setLabel(v)
                    refreshService()
                } catch (_: Exception) {
                    Toast.makeText(this@MainActivity, "Format warna salah", Toast.LENGTH_SHORT).show()
                }
            }
        }
        val hr = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        hr.addView(hex, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        hr.addView(ok)
        c.addView(hr)
    }

    private fun testCard(withReply: Boolean) {
        val cb = IslandBus.onNotif
        if (cb == null) {
            Toast.makeText(this, "Nyalakan Island dulu", Toast.LENGTH_SHORT).show()
            return
        }
        val d = if (withReply)
            NotifData("t1", packageName, "Aland", "Mom", "Call me when you land ❤️", demo = true)
        else
            NotifData("t2", packageName, "Aland", "Dentist appointment", "Tomorrow at 10:30 AM · Dr. Lee")
        cb(d)
    }

    private fun hasLocation() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun refreshService() {
        if (Prefs.bool(this, "enabled", false) && Settings.canDrawOverlays(this))
            ContextCompat.startForegroundService(this, Intent(this, IslandService::class.java))
    }

    private fun text(c: LinearLayout, t: String, size: Float, bold: Boolean) {
        c.addView(TextView(this).apply {
            text = t; textSize = size
            if (bold) setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(12), 0, dp(8))
        })
    }

    private fun button(c: LinearLayout, t: String, onClick: () -> Unit) {
        c.addView(Button(this).apply { text = t; setOnClickListener { onClick() } })
    }

    private fun check(c: LinearLayout, label: String, key: String, def: Boolean, extra: ((Boolean) -> Unit)? = null) {
        c.addView(CheckBox(this).apply {
            text = label
            isChecked = Prefs.bool(this@MainActivity, key, def)
            setOnCheckedChangeListener { _, v ->
                Prefs.setBool(this@MainActivity, key, v)
                extra?.invoke(v)
                refreshService()
            }
        })
    }

    private fun seek(c: LinearLayout, label: String, key: String, min: Int, max: Int, def: Int) {
        val cur = Prefs.int(this, key, def)
        val tv = TextView(this).apply { text = "$label: $cur"; setPadding(0, dp(12), 0, 0) }
        val sb = SeekBar(this).apply {
            this.max = max - min
            progress = cur - min
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    tv.text = "$label: ${p + min}"
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {
                    Prefs.setInt(this@MainActivity, key, (s?.progress ?: 0) + min)
                    refreshService()
                }
            })
        }
        c.addView(tv); c.addView(sb)
    }
}
