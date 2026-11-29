@file:OptIn(ExperimentalMaterial3Api::class)

package com.phantomvault.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.phantomvault.vault.SortMode
import com.phantomvault.vault.VaultFile
import com.phantomvault.vault.VaultFolder

private sealed interface FDialog {
    object NewFolder : FDialog
    class RenameFile(val f: VaultFile) : FDialog
    class RenameFolder(val f: VaultFolder) : FDialog
    class DeleteFile(val f: VaultFile) : FDialog
    class DeleteFolder(val f: VaultFolder) : FDialog
    class Move(val f: VaultFile) : FDialog
}

@Composable
fun FilesScreen(vm: MainViewModel, actions: UiActions) {
    var dialog by remember { mutableStateOf<FDialog?>(null) }
    var sortMenu by remember { mutableStateOf(false) }
    val q = vm.query.trim()

    BackHandler(enabled = vm.currentFolder != null || q.isNotEmpty()) {
        if (q.isNotEmpty()) vm.query = ""
        else vm.currentFolder = vm.folders.firstOrNull { it.id == vm.currentFolder }?.parentId
    }

    val visibleFolders = (if (q.isEmpty()) vm.folders.filter { it.parentId == vm.currentFolder }
    else vm.folders.filter { it.name.contains(q, true) }).sortedBy { it.name.lowercase() }

    val comparator: Comparator<VaultFile> = when (vm.sort) {
        SortMode.NAME -> compareBy<VaultFile> { it.name.lowercase() }
        SortMode.DATE -> compareByDescending<VaultFile> { it.addedAt }
        SortMode.TYPE -> compareBy<VaultFile>({ it.kind.ordinal }, { it.name.lowercase() })
    }
    val visibleFiles = (if (q.isEmpty()) vm.files.filter { it.folderId == vm.currentFolder }
    else vm.files.filter { it.name.contains(q, true) }).sortedWith(comparator)

    val total = vm.storage.vaultBytes + vm.storage.freeBytes
    val fraction = if (total > 0) vm.storage.vaultBytes.toFloat() / total else 0f

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        OutlinedTextField(
            value = vm.query, onValueChange = { vm.query = it },
            placeholder = { Text("Search all files") }, singleLine = true,
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            trailingIcon = { if (q.isNotEmpty()) IconButton(onClick = { vm.query = "" }) { Icon(Icons.Filled.Close, "Clear") } },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (vm.currentFolder != null) {
                IconButton(onClick = {
                    vm.currentFolder = vm.folders.firstOrNull { it.id == vm.currentFolder }?.parentId
                }) { Icon(Icons.Filled.ArrowBack, "Up", tint = Cyan) }
            }
            Text(
                vm.folderPath(vm.currentFolder), color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium
            )
            Box {
                IconButton(onClick = { sortMenu = true }) { Icon(Icons.Filled.Sort, "Sort", tint = Cyan) }
                DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                    SortMode.values().forEach { m ->
                        DropdownMenuItem(
                            text = { Text("Sort by ${m.label}" + if (m == vm.sort) "  ✓" else "") },
                            onClick = { vm.sort = m; sortMenu = false }
                        )
                    }
                }
            }
            IconButton(onClick = { dialog = FDialog.NewFolder }) { Icon(Icons.Filled.CreateNewFolder, "New folder", tint = Cyan) }
            IconButton(onClick = { actions.importFiles(MIME_ANY) }) { Icon(Icons.Filled.Upload, "Import", tint = Cyan) }
        }
        LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth(), color = Cyan, trackColor = androidx.compose.ui.graphics.Color(0x3300E5FF))
        Text(
            "Vault ${formatSize(vm.storage.vaultBytes)} • Free ${formatSize(vm.storage.freeBytes)}",
            color = TextMuted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 4.dp)
        )

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 12.dp)) {
            if (visibleFolders.isEmpty() && visibleFiles.isEmpty()) {
                item { EmptyState(if (q.isEmpty()) "This folder is empty." else "No matches.") }
            }
            items(visibleFolders, key = { "d" + it.id }) { fo ->
                var menu by remember { mutableStateOf(false) }
                Row(
                    Modifier.fillMaxWidth().glass(RoundedCornerShape(16.dp)).clickable { vm.currentFolder = fo.id; vm.query = "" }
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Folder, null, tint = Cyan, modifier = Modifier.size(28.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(fo.name, color = TextPrimary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "Folder options", tint = TextMuted) }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("Rename") }, onClick = { menu = false; dialog = FDialog.RenameFolder(fo) })
                            DropdownMenuItem(text = { Text("Delete folder") }, onClick = { menu = false; dialog = FDialog.DeleteFolder(fo) })
                        }
                    }
                }
            }
            items(visibleFiles, key = { it.id }) { f ->
                var menu by remember { mutableStateOf(false) }
                FileRow(f, onClick = { vm.open(f) }) {
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "File options", tint = TextMuted) }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("Open") }, onClick = { menu = false; vm.open(f) })
                            DropdownMenuItem(text = { Text("Rename") }, onClick = { menu = false; dialog = FDialog.RenameFile(f) })
                            DropdownMenuItem(text = { Text("Move to folder") }, onClick = { menu = false; dialog = FDialog.Move(f) })
                            DropdownMenuItem(text = { Text("Export decrypted copy") }, onClick = { menu = false; actions.exportFile(f) })
                            DropdownMenuItem(text = { Text("Delete") }, onClick = { menu = false; dialog = FDialog.DeleteFile(f) })
                        }
                    }
                }
            }
        }
    }

    when (val d = dialog) {
        null -> {}
        is FDialog.NewFolder -> PromptDialog("New folder", "Folder name", confirm = "Create", onDismiss = { dialog = null }) {
            vm.createFolder(it); dialog = null
        }
        is FDialog.RenameFile -> PromptDialog("Rename file", "Name", d.f.name, "Rename", { dialog = null }) {
            vm.renameFile(d.f, it); dialog = null
        }
        is FDialog.RenameFolder -> PromptDialog("Rename folder", "Name", d.f.name, "Rename", { dialog = null }) {
            vm.renameFolder(d.f, it); dialog = null
        }
        is FDialog.DeleteFile -> ConfirmDialog(
            "Delete file?", "\"${d.f.name}\" will be permanently removed from the vault.", "Delete",
            { dialog = null }) { vm.deleteFile(d.f); dialog = null }
        is FDialog.DeleteFolder -> ConfirmDialog(
            "Delete folder?", "\"${d.f.name}\" and everything inside it will be permanently removed.", "Delete",
            { dialog = null }) { vm.deleteFolder(d.f); dialog = null }
        is FDialog.Move -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Move to") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    TextButton(onClick = { vm.moveFile(d.f, null); dialog = null }) { Text("Vault (root)") }
                    vm.folders.sortedBy { it.name.lowercase() }.forEach { fo ->
                        TextButton(onClick = { vm.moveFile(d.f, fo.id); dialog = null }) {
                            Text(vm.folderPath(fo.id).removePrefix("Vault / "), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { dialog = null }) { Text("Cancel") } }
        )
    }
}
