package com.phantomvault.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Explains the bundled package icon. The manifest's launcher icon is the actual installed
 * application icon; this card deliberately does not create a pinned shortcut.
 */
@Composable
fun LauncherBrandingCard() {
    GlassCard {
        SectionTitle("CODING PLUS app icon")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Filled.Shield,
                contentDescription = "CODING PLUS shield icon",
                tint = Cyan,
                modifier = Modifier.size(48.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Original installed app icon updated", color = TextPrimary)
                Text(
                    "The new cyan coding-shield logo is bundled as the app's real launcher icon. No extra home-screen shortcut is created. Android requires a new app build/install to replace this icon.",
                    color = TextMuted,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}
