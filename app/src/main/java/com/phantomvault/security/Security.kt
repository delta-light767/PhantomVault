package com.phantomvault.security

import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.util.UUID

/** Holds the in-memory unlocked/locked state. Nothing here is persisted. */
object SessionManager {
    private val _unlocked = MutableStateFlow(false)
    val unlocked: StateFlow<Boolean> = _unlocked

    @Volatile private var lastTouch: Long = SystemClock.elapsedRealtime()
    @Volatile private var externalUiPending = false
    @Volatile private var backgroundedAt = 0L
    private const val EXTERNAL_GRACE_MS = 60_000L

    fun touch() { lastTouch = SystemClock.elapsedRealtime() }

    fun unlock() {
        externalUiPending = false
        touch()
        _unlocked.value = true
    }

    fun lock(context: Context) {
        _unlocked.value = false
        externalUiPending = false
        backgroundedAt = 0L
        TempFiles.clear(context)
        BrowserCache.clear(context)
        runCatching { SoundProfile.restore(context) }
    }

    /** Call right before launching a system picker / installer so a short trip outside the app does not force a lock. */
    fun beginExternalUi() { externalUiPending = true }

    /** Locks immediately when the activity loses foreground, except for a system picker we explicitly opened. */
    fun onBackground(context: Context) {
        if (_unlocked.value && !externalUiPending) lock(context)
    }

    fun onStop(context: Context) {
        if (!_unlocked.value) return
        if (externalUiPending) backgroundedAt = SystemClock.elapsedRealtime() else lock(context)
    }

    fun onForeground(context: Context) {
        if (externalUiPending && backgroundedAt != 0L &&
            SystemClock.elapsedRealtime() - backgroundedAt > EXTERNAL_GRACE_MS && _unlocked.value
        ) lock(context)
        externalUiPending = false
        backgroundedAt = 0L
    }

    fun isTimedOut(timeoutMs: Long) = SystemClock.elapsedRealtime() - lastTouch > timeoutMs
}

/** Private, app-internal scratch space for short-lived plaintext (viewers, APK install). */
object TempFiles {
    private fun dir(ctx: Context) = File(ctx.cacheDir, "pv_tmp").apply { mkdirs() }

    fun newFile(ctx: Context, suffix: String): File =
        File(dir(ctx), UUID.randomUUID().toString() + suffix)

    fun clear(ctx: Context) {
        dir(ctx).listFiles()?.forEach { runCatching { it.delete() } }
    }

    fun clearApks(ctx: Context) {
        dir(ctx).listFiles()?.filter { it.name.endsWith(".apk") }?.forEach { runCatching { it.delete() } }
    }

    fun size(ctx: Context): Long = dir(ctx).listFiles()?.sumOf { it.length() } ?: 0L
}


/** Clears WebView's cached page resources without deleting saved downloads or sign-in cookies. */
object BrowserCache {
    fun clear(context: Context) {
        runCatching {
            android.webkit.WebView(context).apply {
                clearCache(true)
                clearHistory()
                clearFormData()
                destroy()
            }
            android.webkit.CookieManager.getInstance().removeAllCookies(null)
            android.webkit.CookieManager.getInstance().flush()
            android.webkit.WebStorage.getInstance().deleteAllData()
        }
    }
}
