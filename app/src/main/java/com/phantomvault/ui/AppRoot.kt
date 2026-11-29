@file:OptIn(ExperimentalMaterial3Api::class)

package com.phantomvault.ui

import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.phantomvault.security.SessionManager
import com.phantomvault.security.SoundProfile
import com.phantomvault.vault.VaultFile
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Multi-select picker that also requests write access so the original can be removed after import (if the user opts in). */
class OpenDocsContract : ActivityResultContracts.OpenMultipleDocuments() {
    override fun createIntent(context: Context, input: Array<String>): Intent =
        super.createIntent(context, input).addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
}

class UiActions(
    val importFiles: (Array<String>) -> Unit,
    val exportFile: (VaultFile) -> Unit,
    val createBackup: () -> Unit,
    val pickRestore: () -> Unit,
    val startIntent: (Intent) -> Unit
)

@Composable
fun AppRoot(vm: MainViewModel = viewModel()) {
    val ctx = LocalContext.current
    val unlocked by SessionManager.unlocked.collectAsStateWithLifecycle()
    var vaultAuthenticationRequested by remember { mutableStateOf(false) }
    val snack = remember { SnackbarHostState() }

    LaunchedEffect(Unit) { vm.messages.collect { snack.showSnackbar(it) } }
    LaunchedEffect(unlocked) {
        if (unlocked) {
            vaultAuthenticationRequested = false
            if (SoundProfile.isEnabled(ctx)) SoundProfile.saveCurrent(ctx)
        }
    }
    LaunchedEffect(unlocked, vm.autoLockMs) {
        while (unlocked) {
            delay(1000)
            if (SessionManager.isTimedOut(vm.autoLockMs)) SessionManager.lock(ctx)
        }
    }

    val importLauncher = rememberLauncherForActivityResult(OpenDocsContract()) { uris -> vm.importUris(uris) }
    val exportFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri -> vm.finishExportFile(uri) }
    val backupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri -> vm.finishExportBackup(uri) }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        vm.beginRestore(uri)
    }

    val actions = remember {
        UiActions(
            importFiles = { mimes -> SessionManager.beginExternalUi(); importLauncher.launch(mimes) },
            exportFile = { f ->
                vm.pendingExportId = f.id
                SessionManager.beginExternalUi()
                exportFileLauncher.launch(f.name)
            },
            createBackup = {
                SessionManager.beginExternalUi()
                backupLauncher.launch("phantomvault-" + SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date()) + ".pvbackup")
            },
            pickRestore = { SessionManager.beginExternalUi(); restoreLauncher.launch(arrayOf("*/*")) },
            startIntent = { i -> ctx.startActivity(i) }
        )
    }

    CyberBackground {
        when {
            unlocked -> UnlockedHost(vm, actions) { vaultAuthenticationRequested = true }
            vaultAuthenticationRequested && !vm.setUp -> SetupScreen(vm)
            vaultAuthenticationRequested -> VaultAccessScreen(
                vm,
                onUnlocked = { vaultAuthenticationRequested = false },
                onCancel = { vaultAuthenticationRequested = false }
            )
            else -> CodingPlusScreen(onFingerprintTap = { vaultAuthenticationRequested = true })
        }
        SnackbarHost(
            snack,
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = if (unlocked && vm.viewer == null) 80.dp else 16.dp)
        )
        vm.busy?.let { BusyOverlay(it) }
    }
}

@Composable
private fun UnlockedHost(vm: MainViewModel, actions: UiActions, onFingerprintTap: () -> Unit) {
    val ctx = LocalContext.current
    val tabs = listOf(
        "CODING+" to Icons.Filled.Code,
        "HOME" to Icons.Filled.Home,
        "FILES" to Icons.Filled.Folder,
        "GALLERY" to Icons.Filled.PhotoLibrary,
        "APP MANAGER" to Icons.Filled.Apps,
        "BROWSER" to Icons.Filled.Language,
        "SETTINGS" to Icons.Filled.Settings
    )

    val viewer = vm.viewer
    if (vm.showChangeGesture) {
        BackHandler { vm.showChangeGesture = false }
        ChangeGestureScreen(vm) { vm.showChangeGesture = false }
        return
    }
    if (viewer != null) {
        ViewerScreen(viewer, onClose = { vm.closeViewer() }, onExport = { actions.exportFile(viewer.file) })
        return
    }

    BackHandler(enabled = vm.tab != TAB_CODING_PLUS && !(vm.tab == TAB_FILES && (vm.currentFolder != null || vm.query.isNotEmpty()))) {
        vm.tab = TAB_CODING_PLUS
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.Security, null, tint = Cyan, modifier = Modifier.size(26.dp))
                Spacer(Modifier.width(10.dp))
                Text("PHANTOM VAULT", style = MaterialTheme.typography.titleMedium, color = TextPrimary, modifier = Modifier.weight(1f))
                IconButton(onClick = { SessionManager.lock(ctx); onFingerprintTap() }) {
                    Icon(Icons.Filled.Fingerprint, contentDescription = "Authenticate again", tint = Cyan)
                }
            }
        },
        bottomBar = {
            NavigationBar(containerColor = Color(0xE6050A14)) {
                tabs.forEachIndexed { i, (label, icon) ->
                    NavigationBarItem(
                        selected = vm.tab == i,
                        onClick = { vm.tab = i },
                        icon = { Icon(icon, contentDescription = label) },
                        label = { Text(label, fontSize = 9.sp, maxLines = 1, softWrap = false) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Color.Black, selectedTextColor = Cyan, indicatorColor = Cyan,
                            unselectedIconColor = TextMuted, unselectedTextColor = TextMuted
                        )
                    )
                }
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (vm.tab) {
                TAB_CODING_PLUS -> CodingPlusScreen(onFingerprintTap = { SessionManager.lock(ctx); onFingerprintTap() })
                TAB_HOME -> HomeScreen(vm, actions)
                TAB_FILES -> FilesScreen(vm, actions)
                TAB_GALLERY -> GalleryScreen(vm, actions)
                TAB_APPS -> AppManagerScreen(vm, actions)
                TAB_BROWSER -> BrowserScreen(actions)
                else -> SettingsScreen(vm, actions)
            }
        }
    }
    InstallDialog(vm, actions)
}
