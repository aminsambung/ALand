package com.aminsambung.aland

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.CheckBox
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

    private lateinit var col: LinearLayout
    private lateinit var sw: SwitchCompat

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(28), dp(20), dp(28))
        }
        text("Aland", 28f, true)
        text("Dynamic Island untuk Android: pill di atas layar dengan baterai, cuaca, internet, FPS, notifikasi masuk, dan kontrol musik. Ketuk pill untuk membuka panel.", 14f, false)

        button("1. Izinkan tampil di atas aplikasi lain") {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        button("2. Izinkan akses notifikasi (musik + notifikasi masuk)") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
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
        col.addView(sw)

        text("Aktivitas", 18f, true)
        check("Aktivitas ganda (bubble kedua di samping pill)", "dual", true)
        check("Baterai & status mengisi", "showBattery", true)
        check("Cuaca (butuh internet; izin lokasi opsional)", "showWeather", true) { on ->
            if (on && !hasLocation()) ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION), 2)
        }
        check("Kecepatan internet", "showNet", true)
        check("FPS layar", "showFps", false)
        check("Jam & tanggal", "showClock", false)
        check("Notifikasi masuk", "showNotif", true) { on ->
            if (on && !NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)) {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
        }

        text("Kartu notifikasi (ala OneUI 10)", 18f, true)
        check("Tampilkan notifikasi sebagai kartu kaca + balas cepat", "cardNotif", true)
        seek("Durasi kartu (detik)", "cardSec", 2, 10, 5)
        check("Blur latar kartu (eksperimental, Android 12+)", "cardBlur", false)
        button("Tes kartu dengan balas cepat") { testCard(true) }
        button("Tes kartu kapsul") { testCard(false) }

        text("Tampilan", 18f, true)
        seek("Transparansi", "opacity", 20, 100, 100)
        seek("Lebar pill (dp)", "width", 100, 260, 160)
        seek("Jarak dari atas (dp)", "top", 0, 60, 8)
        check("Gaya kaca OneUI 10 untuk pill (putih tembus pandang)", "glass", false)
        check("Garis tepi pill", "outline", false)
        check("Selalu tampilkan pill (matikan = muncul hanya saat ada aktivitas)", "alwaysShow", true)
        check("Getar saat dibuka", "haptic", true)

        text("Umum", 18f, true)
        check("Jalan otomatis setelah HP menyala", "boot", true)

        setContentView(ScrollView(this).apply { addView(col) })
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

    private fun text(t: String, size: Float, bold: Boolean) {
        col.addView(TextView(this).apply {
            text = t; textSize = size
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(0, dp(12), 0, dp(8))
        })
    }

    private fun button(t: String, onClick: () -> Unit) {
        col.addView(Button(this).apply { text = t; setOnClickListener { onClick() } })
    }

    private fun check(label: String, key: String, def: Boolean, extra: ((Boolean) -> Unit)? = null) {
        col.addView(CheckBox(this).apply {
            text = label
            isChecked = Prefs.bool(this@MainActivity, key, def)
            setOnCheckedChangeListener { _, v ->
                Prefs.setBool(this@MainActivity, key, v)
                extra?.invoke(v)
                refreshService()
            }
        })
    }

    private fun seek(label: String, key: String, min: Int, max: Int, def: Int) {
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
        col.addView(tv); col.addView(sb)
    }
}
