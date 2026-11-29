package com.phantomvault.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import com.phantomvault.authentication.*
import com.phantomvault.security.SessionManager
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay

/** Explicitly user-started biometric verification, followed by the vault's existing gesture sequence. */
@Composable
fun VaultAccessScreen(vm: MainViewModel, onCancel: () -> Unit, onUnlocked: () -> Unit) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val scope = rememberCoroutineScope()
    var biometricPassed by remember { mutableStateOf(false) }
    var promptStarted by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var clearSignal by remember { mutableIntStateOf(0) }
    var lockMs by remember { mutableLongStateOf(vm.auth.lockRemainingMs()) }

    LaunchedEffect(Unit) {
        while (true) {
            lockMs = vm.auth.lockRemainingMs()
            delay(500)
        }
    }

    fun requestBiometric() {
        if (!BiometricHelper.isAvailable(context)) {
            error = "No strong biometric is enrolled. Enrol a supported biometric in Android Settings, then try again."
            return
        }
        promptStarted = true
        error = null
        BiometricHelper.promptForVaultEntry(activity, "PHANTOM VAULT", "Verify with your device biometric") { result ->
            when (result) {
                is BioResult.Success -> { biometricPassed = true; error = null }
                is BioResult.UseBackup -> { error = "Verification cancelled. Tap Retry to try again." }
                is BioResult.Error -> { error = result.message; promptStarted = false }
            }
        }
    }

    LaunchedEffect(Unit) {
        // The user has just tapped OPEN PHANTOM VAULT; show the system prompt.
        requestBiometric()
    }

    if (!biometricPassed) {
        Column(
            Modifier.fillMaxSize().systemBarsPadding().padding(28.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(Icons.Filled.Fingerprint, null, tint = Cyan, modifier = Modifier.size(84.dp))
            Spacer(Modifier.height(16.dp))
            Text("BIOMETRIC VERIFICATION", color = TextPrimary, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            Text(
                "Complete the Android biometric prompt. Your existing gesture pattern comes next.",
                color = TextMuted, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp)
            )
            error?.let { Text(it, color = Danger, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp)) }
            Spacer(Modifier.height(20.dp))
            Button(onClick = { requestBiometric() }) { Text("RETRY BIOMETRIC") }
            TextButton(onClick = onCancel) { Text("Back to CODING PLUS") }
        }
    } else {
        GestureCapture(
            title = "PHANTOM VAULT",
            hint = "Draw your existing dot-and-line gesture to continue.",
            submitLabel = "OPEN VAULT",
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
                                error = "Incorrect gesture. ${result.attemptsLeft} attempt(s) left."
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
            },
            footer = {
                TextButton(onClick = onCancel) { Text("Cancel") }
            }
        )
    }
}
