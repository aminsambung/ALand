package com.aminsambung.aland

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.CheckBox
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
        select(0)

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
        check(c, "Panggilan masuk", "showCall", true)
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
        text(c, "Ukuran & posisi", 18f, true)
        seek(c, "Transparansi", "opacity", 20, 100, 100)
        seek(c, "Lebar pill (dp)", "width", 100, 260, 160)
        seek(c, "Tinggi pill (dp)", "pillH", 24, 48, 36)
        seek(c, "Jarak dari atas (dp)", "top", 0, 60, 8)
        check(c, "Mode notch (menempel ke tepi atas, cocok untuk kamera tengah)", "notch", false)
        check(c, "Selalu tampilkan pill (matikan = muncul hanya saat ada aktivitas)", "alwaysShow", true)

        text(c, "Gaya", 18f, true)
        check(c, "Gaya kaca OneUI 10 untuk pill (putih tembus pandang)", "glass", false)
        check(c, "Garis tepi pill", "outline", false)
        check(c, "Getar saat dibuka", "haptic", true)

        text(c, "Efek", 18f, true)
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
            "• Geser kiri/kanan di panel untuk pindah halaman, geser atas untuk menutup", 14f, false)
        text(c, "Batasan:", 16f, true)
        text(c, "• Aland memakai overlay biasa, bukan layanan aksesibilitas, jadi aplikasi bank tetap bisa dibuka. Konsekuensinya island tidak tampil di layar kunci.\n" +
            "• Tidak ada tombol screenshot dan \"screenshot bersih\" (butuh aksesibilitas).\n" +
            "• FPS adalah frame rate layar, bukan FPS game.", 14f, false)
    }

    // ---------- helper ----------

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
