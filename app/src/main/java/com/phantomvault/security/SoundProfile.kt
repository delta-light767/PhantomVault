package com.phantomvault.security

import android.content.Context
import android.media.AudioManager

/** Stores and optionally restores only the device's media-stream volume. */
object SoundProfile {
    private const val PREFS = "pv_sound_profile"
    private const val LEVEL = "saved_media_level"
    private const val ENABLED = "restore_media_on_lock"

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

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(ENABLED, enabled).apply()
    }

    fun restore(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(ENABLED, false) || !prefs.contains(LEVEL)) return false
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val level = prefs.getInt(LEVEL, audio.getStreamVolume(AudioManager.STREAM_MUSIC))
            .coerceIn(0, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC))
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, level, 0)
        return true
    }
}
