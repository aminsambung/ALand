package com.aminsambung.aland

import android.app.Notification
import android.app.PendingIntent
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/** Data satu notifikasi untuk kartu kaca. [demo] = tampilkan UI balas walau tanpa aksi balas asli (untuk tes). */
class NotifData(
    val key: String,
    val pkg: String,
    val app: String,
    val title: String,
    val text: String,
    val contentIntent: PendingIntent? = null,
    val reply: Notification.Action? = null,
    val icon: Drawable? = null,
    val demo: Boolean = false
)

object IslandBus {
    @Volatile var app: String = ""
    @Volatile var title: String? = null
    @Volatile var time: Long = 0L
    /** Diisi oleh IslandService; dipanggil di main thread. */
    @Volatile var onNotif: ((NotifData) -> Unit)? = null
}

/** Dibutuhkan untuk sesi media aktif dan untuk notifikasi masuk di island. */
class NotifListener : NotificationListenerService() {
    private val main = Handler(Looper.getMainLooper())
    private var lastKey = ""
    private var lastText = ""
    private var lastAt = 0L

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        val n = sbn.notification ?: return
        if (sbn.isOngoing) return
        if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        if (n.category == Notification.CATEGORY_TRANSPORT) return
        val title = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        if (title.isNullOrBlank()) return
        val text = n.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: ""

        val now = System.currentTimeMillis()
        if (sbn.key == lastKey && text == lastText && now - lastAt < 3000) return
        lastKey = sbn.key; lastText = text; lastAt = now

        val label = try {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName, 0)).toString()
        } catch (e: Exception) { sbn.packageName }
        IslandBus.app = label
        IslandBus.title = title
        IslandBus.time = now

        val reply = n.actions?.firstOrNull { a -> a.remoteInputs?.any { it.allowFreeFormInput } == true }
        val icon = try { n.getLargeIcon()?.loadDrawable(this) } catch (e: Exception) { null }
        val d = NotifData(sbn.key, sbn.packageName, label, title, text, n.contentIntent, reply, icon)
        main.post { IslandBus.onNotif?.invoke(d) }
    }
}
