package com.phantomvault.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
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
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var clearSignal by remember { mutableIntStateOf(0) }
    var lockMs by remember { mutableLongStateOf(vm.auth.lockRemainingMs()) }

    BackHandler { onCancel() }

    LaunchedEffect(Unit) {
        if (!BiometricHelper.isAvailable(context)) {
            error = "No supported strong biometric is enrolled. Set one up in Android Settings."
            onCancel()
        } else {
            BiometricHelper.promptForVaultEntry(activity, "Fingerprint verification", "Touch your enrolled biometric sensor") { result ->
                when (result) {
                    is BioResult.Success -> {
                        biometricPassed = true
                        error = null
                    }
                    is BioResult.UseBackup -> onCancel()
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
    } else {
        // The OS biometric prompt is the only biometric UI. No duplicate in-app instruction page.
        Box(Modifier.fillMaxSize())
    }
}
