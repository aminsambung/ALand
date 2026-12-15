package com.aminsambung.aland

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/** Data notifikasi terbaru yang dibaca oleh IslandService. */
object IslandBus {
    @Volatile var app: String = ""
    @Volatile var title: String? = null
    @Volatile var time: Long = 0L
}

/** Dibutuhkan untuk sesi media aktif dan untuk menampilkan notifikasi masuk di island. */
class NotifListener : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        val n = sbn.notification ?: return
        if (sbn.isOngoing) return
        if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        if (n.category == Notification.CATEGORY_TRANSPORT) return
        val t = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: return
        val label = try {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName, 0)).toString()
        } catch (e: Exception) { sbn.packageName }
        IslandBus.app = label
        IslandBus.title = t
        IslandBus.time = System.currentTimeMillis()
    }
}
