package com.aminsambung.aland

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.content.ContextCompat

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action == Intent.ACTION_BOOT_COMPLETED &&
            Prefs.bool(c, "enabled", false) &&
            Prefs.bool(c, "boot", true) &&
            Settings.canDrawOverlays(c)
        ) {
            ContextCompat.startForegroundService(c, Intent(c, IslandService::class.java))
        }
    }
}
