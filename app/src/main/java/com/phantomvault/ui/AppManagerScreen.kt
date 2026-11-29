@file:OptIn(ExperimentalMaterial3Api::class)

package com.phantomvault.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.phantomvault.appmanager.ApkInstaller
import com.phantomvault.appmanager.InstalledApp
import com.phantomvault.appmanager.InstalledApps
import com.phantomvault.vault.FileKind
import com.phantomvault.vault.VaultFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun AppManagerScreen(vm: MainViewModel, actions: UiActions) {
    var sub by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        Text(
            "APP MANAGER", style = MaterialTheme.typography.titleLarge, color = Cyan,
            modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 8.dp)
        )
        TabRow(selectedTabIndex = sub, containerColor = androidx.compose.ui.graphics.Color.Transparent, contentColor = Cyan) {
            Tab(selected = sub == 0, onClick = { sub = 0 }, text = { Text("VAULT APKS") })
            Tab(selected = sub == 1, onClick = { sub = 1 }, text = { Text("INSTALLED") })
        }
        if (sub == 0) VaultApks(vm, actions) else InstalledList(vm, actions)
    }
}

@Composable
private fun VaultApks(vm: MainViewModel, actions: UiActions) {
    val apks = vm.files.filter { it.kind == FileKind.APK }.sortedByDescending { it.addedAt }
    var deleting by remember { mutableStateOf<VaultFile?>(null) }
    LazyColumn(
        Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { PrivateSpaceSetupCard() }
        item {
            GlassCard {
                Text(
                    "Imported APKs remain encrypted inside this vault and do not appear in Android's Installed apps list. " +
                        "The Android private-profile setup above creates a separate work profile. The current APK install action below installs into the normal phone profile; it does not silently place APKs in the work profile.",
                    color = TextMuted, style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(10.dp))
                Button(onClick = { actions.importFiles(MIME_APK) }) {
                    Icon(Icons.Filled.Upload, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Import APK")
                }
            }
        }
        if (apks.isEmpty()) item { EmptyState("No APKs in the vault yet.") }
        items(apks, key = { it.id }) { f ->
            val icon by produceState<ImageBitmap?>(null, f.id) { value = vm.thumbs.icon(f.id)?.asImageBitmap() }
            Row(Modifier.fillMaxWidth().glass().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                val ic = icon
                if (ic != null) Image(ic, null, Modifier.size(48.dp))
                else Icon(Icons.Filled.Android, null, tint = Cyan, modifier = Modifier.size(48.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(f.meta?.label?.ifBlank { null } ?: f.name, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(f.name, color = TextMuted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    f.meta?.let {
                        Text(it.packageName, color = Cyan, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("v${it.versionName} (${it.versionCode}) • ${formatSize(f.size)}", color = TextMuted, style = MaterialTheme.typography.bodySmall)
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Button(onClick = { vm.prepareInstall(f) }, contentPadding = PaddingValues(horizontal = 12.dp)) { Text("Install on Android") }
                    IconButton(onClick = { deleting = f }) { Icon(Icons.Filled.Delete, "Delete", tint = TextMuted) }
                }
            }
        }
    }
    deleting?.let { f ->
        ConfirmDialog("Delete APK?", "\" ${f.name}\" will be removed from the vault.", "Delete", { deleting = null }) {
            vm.deleteFile(f); deleting = null
        }
    }
}

@Composable
private fun InstalledList(vm: MainViewModel, actions: UiActions) {
    val ctx = LocalContext.current
    var showSystem by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf("") }
    val apps by produceState<List<InstalledApp>?>(null, showSystem, vm.installedRefresh) {
        value = withContext(Dispatchers.Default) { InstalledApps.load(ctx, showSystem) }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        OutlinedTextField(
            value = filter, onValueChange = { filter = it }, singleLine = true,
            placeholder = { Text("Filter installed apps") },
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
        )
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
            Text("Show system apps", color = TextMuted, modifier = Modifier.weight(1f))
            Switch(checked = showSystem, onCheckedChange = { showSystem = it })
        }
        val list = apps
        if (list == null) {
            Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Cyan) }
        } else {
            val shown = list.filter {
                filter.isBlank() || it.label.contains(filter, true) || it.packageName.contains(filter, true)
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 12.dp)) {
                items(shown, key = { it.packageName }) { a ->
                    Row(Modifier.fillMaxWidth().glass().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (a.icon != null) Image(a.icon, null, Modifier.size(40.dp))
                        else Icon(Icons.Filled.Android, null, tint = Cyan, modifier = Modifier.size(40.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(a.label, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(a.packageName, color = Cyan, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("v${a.versionName} (${a.versionCode})", color = TextMuted, style = MaterialTheme.typography.bodySmall)
                        }
                        if (a.launchable) {
                            IconButton(onClick = {
                                val i = ctx.packageManager.getLaunchIntentForPackage(a.packageName)
                                if (i != null) actions.startIntent(i) else vm.toast("This app cannot be launched.")
                            }) { Icon(Icons.Filled.Launch, "Launch", tint = Cyan) }
                        }
                        IconButton(onClick = {
                            actions.startIntent(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${a.packageName}")))
                        }) { Icon(Icons.Filled.Settings, "App settings", tint = TextMuted) }
                    }
                }
            }
        }
    }
}

@Composable
fun InstallDialog(vm: MainViewModel, actions: UiActions) {
    val ctx = LocalContext.current
    val p = vm.installPrompt ?: return
    val v = p.validation
    val icon by produceState<ImageBitmap?>(null, p.file.id) { value = vm.thumbs.icon(p.file.id)?.asImageBitmap() }
    AlertDialog(
        onDismissRequest = { vm.cancelInstall() },
        title = { Text(v.meta?.label?.ifBlank { null } ?: p.file.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                icon?.let { Image(it, null, Modifier.size(56.dp)) }
                v.meta?.let {
                    Text(it.packageName, fontFamily = FontFamily.Monospace, color = Cyan, style = MaterialTheme.typography.bodySmall)
                    Text("Version ${it.versionName} (${it.versionCode})", color = TextPrimary)
                }
                v.errors.forEach { Text("✖ $it", color = Danger, style = MaterialTheme.typography.bodySmall) }
                v.warnings.forEach { Text("⚠ $it", color = TextMuted, style = MaterialTheme.typography.bodySmall) }
                if (v.ok) Text(
                    "Validation passed. Android will now show its own installer and ask for your confirmation. " +
                        "The temporary decrypted copy is deleted right after it is handed over.",
                    style = MaterialTheme.typography.bodySmall, color = Good
                )
            }
        },
        confirmButton = {
            if (v.ok) TextButton(onClick = {
                vm.confirmInstall { actions.startIntent(ApkInstaller.permissionIntent(ctx)) }
            }) { Text("Install") }
        },
        dismissButton = { TextButton(onClick = { vm.cancelInstall() }) { Text(if (v.ok) "Cancel" else "Close") } }
    )
}
