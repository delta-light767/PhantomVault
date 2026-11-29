
@file:OptIn(ExperimentalMaterial3Api::class)

package com.phantomvault.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.phantomvault.authentication.AuthRepository
import com.phantomvault.authentication.AuthResult
import com.phantomvault.authentication.BioResult
import com.phantomvault.authentication.BiometricHelper
import com.phantomvault.settings.AppSettings
import kotlinx.coroutines.launch

private sealed interface SDialog {
    object ChangePass : SDialog
    object DisableBio : SDialog
    object BackupPw : SDialog
}

@Composable
fun SettingsScreen(vm: MainViewModel, actions: UiActions) {
    val ctx = LocalContext.current
    val activity = remember { ctx.findActivity() }
    val scope = rememberCoroutineScope()

    var dialog by remember { mutableStateOf<SDialog?>(null) }
    var lockMenu by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // AUTHENTICATION
        item {
            GlassCard {
                SectionTitle("Authentication")

                Row2(
                    "Change gesture password",
                    "Verify the current gesture, then record a new one",
                    Icons.Filled.Lock
                ) {
                    vm.showChangeGesture = true
                }

                Row2(
                    "Change backup authentication",
                    "Backup passphrase used for recovery and as second factor",
                    Icons.Filled.Edit
                ) {
                    dialog = SDialog.ChangePass
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Fingerprint, null, tint = Cyan)

                    Spacer(Modifier.width(12.dp))

                    Column(Modifier.weight(1f)) {
                        Text("Fingerprint authentication", color = TextPrimary)

                        Text(
                            if (BiometricHelper.isAvailable(ctx))
                                "Required after the gesture"
                            else
                                "No strong biometric enrolled on this device",
                            color = TextMuted,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    Switch(
                        checked = vm.biometricEnabled,
                        onCheckedChange = { want ->
                            if (want) {
                                if (!BiometricHelper.isAvailable(ctx)) {
                                    vm.toast(
                                        "Enroll a fingerprint in Android settings first."
                                    )
                                } else {
                                    BiometricHelper.prompt(
                                        activity,
                                        "Enable fingerprint",
                                        "Confirm your fingerprint"
                                    ) { result ->
                                        when (result) {
                                            is BioResult.Success ->
                                                vm.setBiometric(true)

                                            is BioResult.UseBackup ->
                                                vm.toast("Fingerprint not enabled.")

                                            is BioResult.Error ->
                                                vm.toast(result.message)
                                        }
                                    }
                                }
                            } else {
                                dialog = SDialog.DisableBio
                            }
                        }
                    )
                }

                Box {
                    Row2(
                        "Auto-lock timeout",
                        AppSettings.AUTO_LOCK_OPTIONS
                            .firstOrNull { it.first == vm.autoLockMs }
                            ?.second ?: "${vm.autoLockMs / 1000} seconds",
                        Icons.Filled.Security
                    ) {
                        lockMenu = true
                    }

                    DropdownMenu(
                        expanded = lockMenu,
                        onDismissRequest = { lockMenu = false }
                    ) {
                        AppSettings.AUTO_LOCK_OPTIONS.forEach { (ms, label) ->
                            DropdownMenuItem(
                                text = { Text(label) },
                                onClick = {
                                    vm.setAutoLock(ms)
                                    lockMenu = false
                                }
                            )
                        }
                    }
                }
            }
        }

        // STORAGE
        item {
            GlassCard {
                SectionTitle("Storage")

                Text(
                    "Encrypted vault: ${formatSize(vm.storage.vaultBytes)}",
                    color = TextPrimary
                )

                Text(
                    "Free on device: ${formatSize(vm.storage.freeBytes)} of ${formatSize(vm.storage.totalBytes)}",
                    color = TextPrimary
                )

                Text(
                    "Temporary files: ${formatSize(vm.storage.tempBytes)}",
                    color = TextPrimary
                )

                Spacer(Modifier.height(8.dp))

                OutlinedButton(onClick = { vm.clearTemp() }) {
                    Icon(
                        Icons.Filled.DeleteSweep,
                        null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Clear temporary files")
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Delete originals after import",
                            color = TextPrimary
                        )

                        Text(
                            "Asks the source app to delete the plaintext original, when it allows it",
                            color = TextMuted,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    Switch(
                        checked = vm.deleteOriginals,
                        onCheckedChange = { value ->
                            vm.updateDeleteOriginals(value)
                        }
                    )
                }
            }
        }

        // BACKUP AND RESTORE
        item {
            GlassCard {
                SectionTitle("Backup & restore")

                Text(
                    "Backups are encrypted with a password you choose, so they can be restored on a new phone or after reinstalling. Without that password they cannot be opened.",
                    color = TextMuted,
                    style = MaterialTheme.typography.bodySmall
                )

                Spacer(Modifier.height(8.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { dialog = SDialog.BackupPw },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            Icons.Filled.Backup,
                            null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Export")
                    }

                    OutlinedButton(
                        onClick = { actions.pickRestore() },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            Icons.Filled.Restore,
                            null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Restore")
                    }
                }
            }
        }

        // SECURITY INFORMATION
        item {
            GlassCard {
                SectionTitle("Security information")

                Text(
                    "• Files: AES-256-GCM, streamed in 64 KiB authenticated chunks, one random key per file.\n" +
                    "• Keys: per-file keys are wrapped by a non-exportable Android Keystore key.\n" +
                    "• Gesture and passphrase: only salted PBKDF2-HMAC-SHA256 verifiers are stored.\n" +
                    "• Failed attempts trigger growing lock-outs (30 s, 1 min, 2 min … up to 1 h).\n" +
                    "• The vault locks when the app leaves the foreground, on idle timeout, or manually.\n" +
                    "• Screenshots and recent-apps previews are blocked. The app writes nothing to logs.\n" +
                    "• Vault files stay local. The built-in browser uses internet for websites and downloads; there is no cloud sync, and vault data is excluded from Android backup.\n" +
                    "• The app never writes to the clipboard, and password fields block copying.",
                    color = TextMuted,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        item { SoundRestoreCard() }

        item { LauncherBrandingCard() }

        // ABOUT
        item {
            GlassCard {
                SectionTitle("About")

                Text("Phantom Vault 1.0.0", color = TextPrimary)

                Text(
                    "On-device encrypted vault, Python workspace, browser, private media viewer and APK manager.",
                    color = TextMuted,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }

    // DIALOGS
    when (dialog) {
        null -> Unit

        SDialog.ChangePass -> {
            SecretsDialog(
                "Change backup passphrase",
                null,
                listOf(
                    "Current passphrase",
                    "New passphrase",
                    "Repeat new passphrase"
                ),
                "Change",
                { dialog = null }
            ) { values ->
                val problem = vm.auth.validatePassphrase(values[1])

                when {
                    problem != null -> vm.toast(problem)

                    values[1] != values[2] ->
                        vm.toast("New passphrases do not match.")

                    else -> scope.launch {
                        when (
                            val result = vm.auth.changePassphrase(
                                values[0],
                                values[1]
                            )
                        ) {
                            is AuthResult.Success ->
                                vm.toast("Backup passphrase changed.")

                            is AuthResult.Wrong ->
                                vm.toast("Current passphrase is incorrect.")

                            is AuthResult.Locked ->
                                vm.toast(
                                    "Too many attempts. Try again in ${formatCountdown(result.remainingMs)}."
                                )
                        }
                    }
                }

                dialog = null
            }
        }

        SDialog.DisableBio -> {
            SecretsDialog(
                "Disable fingerprint",
                "Enter your backup passphrase to confirm. The passphrase becomes your second factor.",
                listOf("Backup passphrase"),
                "Disable",
                { dialog = null }
            ) { values ->
                scope.launch {
                    when (
                        val result = vm.auth.verifyPassphrase(values[0])
                    ) {
                        is AuthResult.Success -> {
                            vm.setBiometric(false)
                            vm.toast("Fingerprint disabled.")
                        }

                        is AuthResult.Wrong ->
                            vm.toast("Incorrect passphrase.")

                        is AuthResult.Locked ->
                            vm.toast(
                                "Too many attempts. Try again in ${formatCountdown(result.remainingMs)}."
                            )
                    }
                }

                dialog = null
            }
        }

        SDialog.BackupPw -> {
            SecretsDialog(
                "Backup password",
                "Choose a password for this backup file (minimum ${AuthRepository.MIN_PASSPHRASE} characters). It cannot be recovered.",
                listOf("Backup password", "Repeat password"),
                "Choose location",
                { dialog = null }
            ) { values ->
                when {
                    values[0].length < AuthRepository.MIN_PASSPHRASE ->
                        vm.toast(
                            "Password must be at least ${AuthRepository.MIN_PASSPHRASE} characters."
                        )

                    values[0] != values[1] ->
                        vm.toast("Passwords do not match.")

                    else -> {
                        vm.pendingBackupPassword = values[0].toCharArray()
                        actions.createBackup()
                    }
                }

                dialog = null
            }
        }
    }

    // RESTORE PASSWORD DIALOG
    vm.restoreUri?.let {
        SecretsDialog(
            "Restore backup",
            "Enter the password that was used when the backup was created. Existing files are kept.",
            listOf("Backup password"),
            "Restore",
            { vm.restoreUri = null }
        ) { values ->
            vm.restore(values[0].toCharArray())
        }
    }
}

@Composable
private fun Row2(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = Cyan)

        Spacer(Modifier.width(12.dp))

        Column(Modifier.weight(1f)) {
            Text(title, color = TextPrimary)

            Text(
                subtitle,
                color = TextMuted,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
