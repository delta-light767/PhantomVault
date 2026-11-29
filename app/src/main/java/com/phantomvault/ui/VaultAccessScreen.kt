package com.phantomvault.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import com.phantomvault.authentication.*
import com.phantomvault.security.SessionManager
import kotlinx.coroutines.launch

/**
 * Separate pattern page, shown only after the user taps the fingerprint control in CODING PLUS
 * and the Android biometric prompt succeeds. No face scan or automatic prompt on app launch.
 */
@Composable
fun VaultAccessScreen(
    vm: MainViewModel,
    onUnlocked: () -> Unit,
    onCancel: () -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val scope = rememberCoroutineScope()
    var biometricPassed by remember { mutableStateOf(false) }
    var fallbackRequired by remember { mutableStateOf(false) }
    var fallbackPassphrase by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var clearSignal by remember { mutableIntStateOf(0) }
    var lockMs by remember { mutableLongStateOf(vm.auth.lockRemainingMs()) }

    BackHandler { onCancel() }

    LaunchedEffect(Unit) {
        if (!vm.biometricEnabled || !BiometricHelper.isAvailable(context)) {
            fallbackRequired = true
        } else {
            BiometricHelper.promptForVaultEntry(activity, "Fingerprint verification", "Touch your enrolled biometric sensor") { result ->
                when (result) {
                    is BioResult.Success -> {
                        biometricPassed = true
                        error = null
                    }
                    is BioResult.UseBackup -> fallbackRequired = true
                    is BioResult.Error -> {
                        error = result.message
                        onCancel()
                    }
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            lockMs = vm.auth.lockRemainingMs()
            kotlinx.coroutines.delay(500)
        }
    }

    if (biometricPassed) {
        GestureCapture(
            title = "PHANTOM VAULT",
            hint = "Tap anywhere for 0; press and hold anywhere for 1. Position, direction and orientation do not matter.",
            submitLabel = "UNLOCK",
            busy = busy,
            error = if (lockMs > 0) "Temporarily locked. Try again in ${formatCountdown(lockMs)}." else error,
            clearSignal = clearSignal,
            onSubmit = { tokens ->
                if (lockMs > 0) {
                    clearSignal++
                } else {
                    scope.launch {
                        busy = true
                        val result = vm.auth.verifyGesture(tokens)
                        busy = false
                        when (result) {
                            is AuthResult.Success -> {
                                error = null
                                SessionManager.unlock()
                                onUnlocked()
                            }
                            is AuthResult.Wrong -> {
                                error = "Incorrect code. ${result.attemptsLeft} attempt(s) left."
                                clearSignal++
                            }
                            is AuthResult.Locked -> {
                                lockMs = result.remainingMs
                                error = "Too many attempts. Please wait."
                                clearSignal++
                            }
                        }
                    }
                }
            }
        )
    } else if (fallbackRequired) {
        Column(
            Modifier.fillMaxSize().systemBarsPadding().padding(24.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text("Backup authentication", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
            Text("Fingerprint authentication is unavailable. Enter your backup passphrase to continue to the pattern page.", color = TextMuted)
            Spacer(Modifier.height(16.dp))
            PasswordField(fallbackPassphrase, { fallbackPassphrase = it }, "Backup passphrase")
            error?.let { Text(it, color = Danger, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(12.dp))
            Button(
                enabled = fallbackPassphrase.isNotBlank() && !busy && lockMs <= 0,
                onClick = {
                    scope.launch {
                        busy = true
                        when (val result = vm.auth.verifyPassphrase(fallbackPassphrase)) {
                            is AuthResult.Success -> { fallbackPassphrase = ""; error = null; biometricPassed = true }
                            is AuthResult.Wrong -> error = "Incorrect passphrase."
                            is AuthResult.Locked -> { lockMs = result.remainingMs; error = "Too many attempts. Please wait." }
                        }
                        busy = false
                    }
                }
            ) { Text(if (busy) "Checking…" else "Continue") }
            TextButton(onClick = onCancel) { Text("Back to CODING PLUS") }
        }
    } else {
        // Android's system biometric prompt is the only biometric UI.
        Box(Modifier.fillMaxSize())
    }
}
