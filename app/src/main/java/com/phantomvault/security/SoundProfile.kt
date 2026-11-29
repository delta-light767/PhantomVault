package com.phantomvault.security

import android.content.Context
import android.media.AudioManager

/**
 * Snapshots the phone's media volume before muting it for an unlocked vault session.
 * The saved level survives process death so the next launch can recover an interrupted session.
 */
object SoundProfile {
    private const val PREFS = "pv_sound_profile"
    private const val LEVEL = "saved_media_level"
    private const val ENABLED = "restore_media_on_lock"
    private const val ACTIVE = "vault_audio_session_active"

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(ENABLED, false)

    fun hasSavedLevel(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).contains(LEVEL)

    fun saveCurrent(context: Context): Int {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val level = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(LEVEL, level).apply()
        return level
    }

    /** Save the real system level once, then mute media while the vault is unlocked. */
    fun enterVault(context: Context) {
        if (!isEnabled(context)) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (!prefs.getBoolean(ACTIVE, false)) {
            val level = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
            prefs.edit().putInt(LEVEL, level).putBoolean(ACTIVE, true).commit()
        }
        runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0) }
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(ENABLED, enabled).apply()
    }

    /** Restore after screen-off/lock, and also recover a session interrupted by process death. */
    fun restore(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(ACTIVE, false) || !prefs.contains(LEVEL)) return false
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val level = prefs.getInt(LEVEL, audio.getStreamVolume(AudioManager.STREAM_MUSIC))
            .coerceIn(0, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC))
        val restored = runCatching {
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, level, 0)
            true
        }.getOrDefault(false)
        if (restored) prefs.edit().putBoolean(ACTIVE, false).commit()
        return restored
    }

    fun recoverInterruptedSession(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(ACTIVE, false)) restore(context)
    }
}
