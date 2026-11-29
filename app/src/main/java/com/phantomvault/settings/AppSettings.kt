package com.phantomvault.settings

import android.content.Context

class AppSettings(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("pv_settings", Context.MODE_PRIVATE)

    var autoLockMs: Long
        get() = prefs.getLong("auto_lock_ms", 60_000L)
        set(v) { prefs.edit().putLong("auto_lock_ms", v).apply() }

    var deleteOriginals: Boolean
        get() = prefs.getBoolean("delete_originals", false)
        set(v) { prefs.edit().putBoolean("delete_originals", v).apply() }

    companion object {
        val AUTO_LOCK_OPTIONS = listOf(
            15_000L to "15 seconds", 30_000L to "30 seconds", 60_000L to "1 minute",
            120_000L to "2 minutes", 300_000L to "5 minutes", 600_000L to "10 minutes"
        )
    }
}
