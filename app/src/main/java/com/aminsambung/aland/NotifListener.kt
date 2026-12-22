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
    val demo: Boolean = false,
    val markRead: Notification.Action? = null
)

/** Panggilan telepon (dari notifikasi aplikasi telepon). */
class CallInfo(
    val key: String,
    val name: String,
    val incoming: Boolean,
    val answer: PendingIntent?,
    val decline: PendingIntent?
)

/** Notifikasi berprogres (unduhan, pengantaran, dll). */
class ProgressInfo(val key: String, val title: String, val pct: Int, val time: Long)

object IslandBus {
    @Volatile var progress: ProgressInfo? = null
    @Volatile var app: String = ""
    @Volatile var title: String? = null
    @Volatile var time: Long = 0L
    @Volatile var call: CallInfo? = null
    @Volatile var paidAmount: String? = null
    @Volatile var paidTime: Long = 0L
    /** Diisi oleh IslandService; dipanggil di main thread. */
    @Volatile var onNotif: ((NotifData) -> Unit)? = null
    @Volatile var onCall: ((CallInfo?) -> Unit)? = null
}

private val walletPkgs = setOf(
    "com.google.android.apps.walletnfcrel",
    "com.samsung.android.spay",
    "com.google.android.apps.nbu.paisa.user",
    "com.paypal.android.p2pmobile"
)

private val amountRe = Regex(
    "(?:[\$€£¥₹]|Rp\\.?\\s?|IDR\\s?|USD\\s?|EUR\\s?)\\d[\\d.,]*|\\d[\\d.,]*\\s?(?:USD|EUR|IDR)",
    RegexOption.IGNORE_CASE
)

/** Dibutuhkan untuk sesi media aktif, notifikasi masuk, panggilan, dan notifikasi pembayaran. */
class NotifListener : NotificationListenerService() {
    private val main = Handler(Looper.getMainLooper())
    private var lastKey = ""
    private var lastText = ""
    private var lastAt = 0L

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        val n = sbn.notification ?: return

        if (n.category == Notification.CATEGORY_CALL) { handleCall(sbn, n); return }
        if (sbn.packageName in walletPkgs && handlePaid(n)) return

        val pMax = n.extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0)
        if (pMax > 0 && !n.extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false) &&
            n.category != Notification.CATEGORY_TRANSPORT
        ) {
            val pTitle = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
            val pct = (n.extras.getInt(Notification.EXTRA_PROGRESS, 0).toLong() * 100 / pMax).toInt().coerceIn(0, 100)
            IslandBus.progress = if (pct >= 100) null
            else ProgressInfo(sbn.key, pTitle.ifBlank { "Proses" }, pct, System.currentTimeMillis())
            return
        }

        if (sbn.isOngoing) return
        if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        if (n.category == Notification.CATEGORY_TRANSPORT) return
        val title = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        if (title.isNullOrBlank()) return
        val text = n.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: ""

        // Tidak ada banner ganda: abaikan update notifikasi yang sama dalam 8 detik.
        val now = System.currentTimeMillis()
        if (sbn.key == lastKey && text == lastText && now - lastAt < 8000) return
        lastKey = sbn.key; lastText = text; lastAt = now

        val label = try {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName, 0)).toString()
        } catch (e: Exception) { sbn.packageName }
        IslandBus.app = label
        IslandBus.title = title
        IslandBus.time = now

        val reply = n.actions?.firstOrNull { a -> a.remoteInputs?.any { it.allowFreeFormInput } == true }
        val icon = try { n.getLargeIcon()?.loadDrawable(this) } catch (e: Exception) { null }
        val mr = if (android.os.Build.VERSION.SDK_INT >= 28)
            n.actions?.firstOrNull { it.semanticAction == Notification.Action.SEMANTIC_ACTION_MARK_AS_READ } else null
        val d = NotifData(sbn.key, sbn.packageName, label, title, text, n.contentIntent, reply, icon, false, mr)
        main.post { IslandBus.onNotif?.invoke(d) }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        val pg = IslandBus.progress
        if (pg != null && pg.key == sbn.key) IslandBus.progress = null
        val c = IslandBus.call
        if (c != null && c.key == sbn.key) {
            IslandBus.call = null
            main.post { IslandBus.onCall?.invoke(null) }
        }
    }

    private fun handleCall(sbn: StatusBarNotification, n: Notification) {
        val name = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
            ?.takeIf { it.isNotBlank() } ?: "Telepon"
        val acts: Array<Notification.Action> = n.actions ?: emptyArray()
        val callType = n.extras.getInt("android.callType", 0)
        val incoming = if (callType != 0) callType == 1 else (acts.size >= 2 && !sbn.isOngoing)
        // CallStyle: aksi pertama = tolak, terakhir = jawab (tidak bergantung bahasa)
        val info = CallInfo(sbn.key, name, incoming, acts.lastOrNull()?.actionIntent, acts.firstOrNull()?.actionIntent)
        IslandBus.call = info
        main.post { IslandBus.onCall?.invoke(info) }
    }

    private fun handlePaid(n: Notification): Boolean {
        val t = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
        val x = n.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: ""
        val m = amountRe.find("$t $x") ?: return false
        IslandBus.paidAmount = m.value.trim()
        IslandBus.paidTime = System.currentTimeMillis()
        return true
    }
}
