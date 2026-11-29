@file:OptIn(ExperimentalMaterial3Api::class)

package com.phantomvault.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.phantomvault.encryption.KeyStoreManager
import com.phantomvault.vault.FileKind

val MIME_PHOTOS = arrayOf("image/*")
val MIME_VIDEOS = arrayOf("video/*")
val MIME_AUDIO = arrayOf("audio/*")
val MIME_DOCS = arrayOf(
    "application/pdf", "text/plain",
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "application/msword"
)
val MIME_APK = arrayOf("application/vnd.android.package-archive", "application/octet-stream")
val MIME_ANY = arrayOf("*/*")

@Composable
fun HomeScreen(vm: MainViewModel, actions: UiActions) {
    val files = vm.files
    val hardware = remember { KeyStoreManager.isHardwareBacked() }
    val recent = files.sortedByDescending { it.addedAt }.take(5)

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            GlassCard {
                SectionTitle("Security status")
                StatusLine("Gesture password", "Active", true)
                StatusLine(
                    "Second factor",
                    if (vm.biometricEnabled) "Fingerprint (Android BiometricPrompt)" else "Backup passphrase", true
                )
                StatusLine("Encryption", "AES-256-GCM, streaming", true)
                StatusLine("Master key", if (hardware) "Hardware-backed Keystore" else "Software Keystore", hardware)
                StatusLine("Auto-lock", "After ${vm.autoLockMs / 1000}s idle and on background", true)
                StatusLine("Screenshots", "Blocked", true)
            }
        }
        item {
            SectionTitle("Vault overview")
            val docs = files.count { it.kind == FileKind.PDF || it.kind == FileKind.DOCX || it.kind == FileKind.TEXT }
            val tiles = listOf(
                Triple("Encrypted files", files.size.toString(), Icons.Filled.Lock),
                Triple("Storage used", formatSize(vm.storage.vaultBytes), Icons.Filled.Storage),
                Triple("Photos", files.count { it.kind == FileKind.PHOTO }.toString(), Icons.Filled.Image),
                Triple("Videos", files.count { it.kind == FileKind.VIDEO }.toString(), Icons.Filled.Movie),
                Triple("Documents", docs.toString(), Icons.Filled.Description),
                Triple("APKs", files.count { it.kind == FileKind.APK }.toString(), Icons.Filled.Android),
                Triple("Audio", files.count { it.kind == FileKind.AUDIO }.toString(), Icons.Filled.Audiotrack),
                Triple("Free space", formatSize(vm.storage.freeBytes), Icons.Filled.Backup)
            )
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                tiles.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { (label, value, icon) -> StatTile(label, value, icon, Modifier.weight(1f)) }
                    }
                }
            }
        }
        item {
            SectionTitle("Quick import")
            val buttons = listOf(
                Triple("Photos", Icons.Filled.Image, MIME_PHOTOS),
                Triple("Videos", Icons.Filled.Movie, MIME_VIDEOS),
                Triple("Audio", Icons.Filled.Audiotrack, MIME_AUDIO),
                Triple("Docs", Icons.Filled.Description, MIME_DOCS),
                Triple("APK", Icons.Filled.Android, MIME_APK),
                Triple("Any file", Icons.Filled.Upload, MIME_ANY)
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                buttons.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { (label, icon, mimes) ->
                            FilledTonalButton(
                                onClick = { actions.importFiles(mimes) },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 10.dp)
                            ) {
                                Icon(icon, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(label, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
        item { SectionTitle("Recent files") }
        if (recent.isEmpty()) {
            item { EmptyState("Your vault is empty. Use the import buttons above.") }
        } else {
            items(recent, key = { it.id }) { f -> FileRow(f, onClick = { vm.open(f) }) }
        }
    }
}

@Composable
private fun StatusLine(label: String, value: String, ok: Boolean) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            if (ok) Icons.Filled.Check else Icons.Filled.Warning, null,
            tint = if (ok) Good else Danger, modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(label, color = TextMuted, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
        Text(value, color = TextPrimary, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun StatTile(label: String, value: String, icon: ImageVector, modifier: Modifier) {
    Column(modifier.glass().padding(14.dp)) {
        Icon(icon, null, tint = Cyan, modifier = Modifier.size(20.dp))
        Spacer(Modifier.height(6.dp))
        Text(value, color = TextPrimary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
        Text(label, color = TextMuted, style = MaterialTheme.typography.bodySmall)
    }
}
