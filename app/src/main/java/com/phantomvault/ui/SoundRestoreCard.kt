package com.phantomvault.ui

import android.media.AudioManager
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.phantomvault.security.SoundProfile

@Composable
fun SoundRestoreCard() {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(SoundProfile.isEnabled(context)) }
    var hasSaved by remember { mutableStateOf(SoundProfile.hasSavedLevel(context)) }
    val audio = remember { context.getSystemService(android.content.Context.AUDIO_SERVICE) as AudioManager }
    GlassCard {
        SectionTitle("Sound profile")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.VolumeUp, null, tint = Cyan)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("Restore media volume when vault locks", color = TextPrimary)
                Text("Captures the current media level at each vault unlock, then restores it on lock. Media only—not ringtone, alarm or notifications.", color = TextMuted, style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked = enabled, onCheckedChange = {
                if (it && !hasSaved) {
                    SoundProfile.saveCurrent(context)
                    hasSaved = true
                }
                SoundProfile.setEnabled(context, it)
                enabled = it
            })
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = {
            SoundProfile.saveCurrent(context)
            hasSaved = true
        }) { Text("Save current media volume (" + audio.getStreamVolume(AudioManager.STREAM_MUSIC) + "/" + audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC) + ")") }
        Text(
            if (hasSaved) "The media level is captured at unlock and restored on lock while this switch is enabled."
            else "No media-volume profile saved yet.",
            color = TextMuted, style = MaterialTheme.typography.bodySmall
        )
    }
}
