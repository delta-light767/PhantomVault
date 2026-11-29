package com.phantomvault.ui

import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.Icon
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.phantomvault.MainActivity
import com.phantomvault.security.SessionManager
import java.io.File
import java.io.FileOutputStream

@Composable
fun LauncherBrandingCard() {
    val context = LocalContext.current
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var status by remember { mutableStateOf("Choose an image to create a CODING PLUS home-screen shortcut.") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                val decoded = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                    ?: error("The selected image could not be read.")
                val side = minOf(decoded.width, decoded.height)
                val square = Bitmap.createBitmap(decoded, (decoded.width - side) / 2, (decoded.height - side) / 2, side, side)
                val iconBitmap = Bitmap.createScaledBitmap(square, 192, 192, true)
                File(context.filesDir, "custom_launcher_logo.png").outputStream().use { iconBitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                preview = iconBitmap
                val manager = context.getSystemService(ShortcutManager::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && manager != null && manager.isRequestPinShortcutSupported) {
                    val launch = Intent(context, MainActivity::class.java).apply {
                        action = Intent.ACTION_MAIN
                        addCategory(Intent.CATEGORY_LAUNCHER)
                    }
                    val shortcut = ShortcutInfo.Builder(context, "coding-plus-custom-icon")
                        .setShortLabel("CODING PLUS")
                        .setLongLabel("CODING PLUS — Custom Icon")
                        .setIcon(Icon.createWithBitmap(iconBitmap))
                        .setIntent(launch)
                        .build()
                    manager.requestPinShortcut(shortcut, null)
                    status = "Custom icon saved. Android has been asked to add a CODING PLUS shortcut; confirm the launcher prompt if shown."
                } else {
                    status = "Custom icon saved in app storage. This launcher does not support pinned shortcuts."
                }
            }.onFailure { status = "Could not apply image: ${it.message}" }
        }
    }
    GlassCard {
        SectionTitle("Custom launcher branding")
        Row(verticalAlignment = Alignment.CenterVertically) {
            preview?.let { Image(it.asImageBitmap(), null, Modifier.size(64.dp)) }
                ?: Icon(Icons.Filled.Image, null, tint = Cyan, modifier = Modifier.size(48.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Choose your logo", color = TextPrimary)
                Text("Creates a custom home-screen shortcut where supported. Android does not allow every launcher to replace the installed app icon dynamically.", color = TextMuted, style = MaterialTheme.typography.bodySmall)
            }
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(onClick = { SessionManager.beginExternalUi(); picker.launch(arrayOf("image/*")) }) {
            Icon(Icons.Filled.Image, null)
            Spacer(Modifier.width(8.dp))
            Text("Choose image")
        }
        Text(status, color = TextMuted, style = MaterialTheme.typography.bodySmall)
    }
}
