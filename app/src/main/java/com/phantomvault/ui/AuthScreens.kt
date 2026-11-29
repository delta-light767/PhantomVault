@file:OptIn(ExperimentalMaterial3Api::class)

package com.phantomvault.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.phantomvault.authentication.*
import com.phantomvault.security.SessionManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Raw touch surface. Emits symbolic tokens (see GestureTokenizer); coordinates are never kept. */
@Composable
fun GesturePad(modifier: Modifier = Modifier, resetKey: Int, onTokens: (List<String>) -> Unit) {
    val tokenizer = remember { GestureTokenizer() }
    val latest by rememberUpdatedState(onTokens)
    var trail by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var touching by remember { mutableStateOf(false) }

    Box(
        modifier
            .glass(RoundedCornerShape(24.dp))
            .pointerInput(resetKey) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val downTime = down.uptimeMillis
                    val start = down.position
                    var pos = start
                    var prev = start
                    var path = 0f
                    var turn = 0f
                    var lastSeg: Offset? = null
                    var maxPtr = 1
                    var upTime = downTime
                    val points = mutableListOf(start)
                    touching = true
                    trail = listOf(start)
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.count { it.pressed }
                        if (pressed > maxPtr) maxPtr = pressed
                        val primary = event.changes.firstOrNull { it.id == down.id }
                        if (primary != null) {
                            val p = primary.position
                            val seg = p - prev
                            val d = seg.getDistance()
                            if (d > 0f) {
                                path += d
                                lastSeg?.let { turn += it.x * seg.y - it.y * seg.x }
                                lastSeg = seg
                                prev = p
                                pos = p
                                points.add(p)
                                trail = points.toList()
                            }
                        }
                        event.changes.forEach { it.consume() }
                        upTime = event.changes.maxOf { it.uptimeMillis }
                        if (event.changes.none { it.pressed }) break
                    }
                    touching = false
                    val d = pos - start
                    latest(tokenizer.process(RawGesture(downTime, upTime, d.x, d.y, path, turn, maxPtr), viewConfiguration.touchSlop))
                    trail = emptyList()
                }
            }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            if (trail.size > 1) {
                val p = Path().apply {
                    moveTo(trail[0].x, trail[0].y)
                    for (i in 1 until trail.size) lineTo(trail[i].x, trail[i].y)
                }
                drawPath(p, color = Cyan, style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            if (touching && trail.isNotEmpty()) drawCircle(Cyan.copy(alpha = 0.35f), radius = 28.dp.toPx(), center = trail.last())
        }
    }
}

@Composable
fun GestureCapture(
    title: String,
    hint: String,
    submitLabel: String,
    busy: Boolean,
    error: String?,
    clearSignal: Int,
    onSubmit: (List<String>) -> Unit,
    footer: @Composable ColumnScope.() -> Unit = {}
) {
    var tokens by remember { mutableStateOf<List<String>>(emptyList()) }
    var resetKey by remember { mutableIntStateOf(0) }
    LaunchedEffect(clearSignal) { tokens = emptyList(); resetKey++ }

    Column(
        Modifier.fillMaxSize().systemBarsPadding().padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Filled.Security, contentDescription = null, tint = Cyan, modifier = Modifier.size(40.dp))
        Spacer(Modifier.height(8.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, color = TextPrimary, textAlign = TextAlign.Center)
        Text(hint, color = TextMuted, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(12.dp))
        GesturePad(Modifier.weight(1f).fillMaxWidth(), resetKey) { tokens = tokens + it }
        Spacer(Modifier.height(10.dp))
        Text(
            text = if (tokens.isEmpty()) "CODE: —" else "CODE: " + tokens.joinToString(""),
            color = Cyan,
            style = MaterialTheme.typography.titleMedium,
            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
        )
        if (error != null) Text(error, color = Danger, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = { tokens = emptyList(); resetKey++ }, modifier = Modifier.weight(1f)) { Text("Clear") }
            Button(
                onClick = { onSubmit(tokens) },
                enabled = tokens.isNotEmpty() && !busy,
                modifier = Modifier.weight(1f)
            ) { Text(if (busy) "Checking…" else submitLabel) }
        }
        footer()
    }
}

// ------------------------------------------------------------------------------------------------
// First-run setup
// ------------------------------------------------------------------------------------------------
@Composable
fun SetupScreen(vm: MainViewModel) {
    val ctx = LocalContext.current
    val activity = remember { ctx.findActivity() }
    val scope = rememberCoroutineScope()
    var step by remember { mutableIntStateOf(0) }
    var first by remember { mutableStateOf<List<String>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var clear by remember { mutableIntStateOf(0) }
    var pass by remember { mutableStateOf("") }
    var pass2 by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val bioAvailable = remember { BiometricHelper.isAvailable(ctx) }

    fun finish() {
        vm.setUp = true
        SessionManager.unlock()
    }

    when (step) {
        0 -> Column(
            Modifier.fillMaxSize().systemBarsPadding().padding(28.dp),
            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(Icons.Filled.Security, null, tint = Cyan, modifier = Modifier.size(72.dp))
            Spacer(Modifier.height(16.dp))
            Text("PHANTOM VAULT", style = MaterialTheme.typography.titleLarge, color = Cyan)
            Spacer(Modifier.height(12.dp))
            Text(
                "Your files are encrypted on this device with AES-256-GCM and protected by a keystore key. " +
                    "Setup takes three steps: a custom gesture, a backup passphrase, and (optionally) your fingerprint.",
                color = TextMuted, textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(24.dp))
            Button(onClick = { step = 1 }) { Text("Begin setup") }
        }

        1 -> GestureCapture(
            title = "Create your gesture",
            hint = "Tap once to make a dot (0). Drag once to draw a line (1), in any direction and any length. Example: dot → line → line → dot = 0110. Use at least ${AuthRepository.MIN_STEPS} gestures.",
            submitLabel = "Continue", busy = false, error = error, clearSignal = clear,
            onSubmit = { t ->
                val problem = vm.auth.validateGesture(t)
                if (problem != null) { error = problem; clear++ } else { first = t; error = null; clear++; step = 2 }
            }
        )

        2 -> GestureCapture(
            title = "Confirm your gesture", hint = "Repeat the exact same sequence.",
            submitLabel = "Confirm", busy = false, error = error, clearSignal = clear,
            onSubmit = { t ->
                if (t == first) { error = null; step = 3 } else { error = "That did not match. Try again."; clear++ }
            },
            footer = { TextButton(onClick = { step = 1; error = null; clear++ }) { Text("Start over") } }
        )

        3 -> Column(
            Modifier.fillMaxSize().systemBarsPadding().padding(24.dp),
            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Backup passphrase", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
            Spacer(Modifier.height(8.dp))
            Text(
                "Used if your fingerprint is unavailable and to reset a forgotten gesture. Write it down and keep it safe — " +
                    "it cannot be recovered. Minimum ${AuthRepository.MIN_PASSPHRASE} characters.",
                color = TextMuted, textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(16.dp))
            PasswordField(pass, { pass = it }, "Passphrase")
            Spacer(Modifier.height(8.dp))
            PasswordField(pass2, { pass2 = it }, "Repeat passphrase")
            error?.let { Text(it, color = Danger, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(16.dp))
            Button(
                enabled = !busy,
                onClick = {
                    val problem = vm.auth.validatePassphrase(pass)
                    when {
                        problem != null -> error = problem
                        pass != pass2 -> error = "Passphrases do not match."
                        else -> scope.launch {
                            busy = true
                            vm.auth.setGesture(first)
                            vm.auth.setPassphrase(pass)
                            busy = false
                            error = null
                            step = 4
                        }
                    }
                }
            ) { Text(if (busy) "Securing…" else "Continue") }
        }

        else -> Column(
            Modifier.fillMaxSize().systemBarsPadding().padding(28.dp),
            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(Icons.Filled.Fingerprint, null, tint = Cyan, modifier = Modifier.size(72.dp))
            Spacer(Modifier.height(12.dp))
            Text("Fingerprint verification", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
            Spacer(Modifier.height(8.dp))
            Text(
                if (bioAvailable) "After the gesture, Android's fingerprint prompt will confirm it is you."
                else "No strong biometric is enrolled on this device. The backup passphrase will be your second factor. You can enable fingerprint later in Settings.",
                color = TextMuted, textAlign = TextAlign.Center
            )
            error?.let { Text(it, color = Danger, modifier = Modifier.padding(top = 8.dp), textAlign = TextAlign.Center) }
            Spacer(Modifier.height(20.dp))
            if (bioAvailable) {
                Button(onClick = {
                    BiometricHelper.prompt(activity, "Enable fingerprint", "Confirm your fingerprint") { r ->
                        when (r) {
                            is BioResult.Success -> { vm.setBiometric(true); finish() }
                            is BioResult.UseBackup -> error = "Fingerprint not enabled."
                            is BioResult.Error -> error = r.message
                        }
                    }
                }) { Text("Enable fingerprint") }
                TextButton(onClick = { finish() }) { Text("Skip for now") }
            } else {
                Button(onClick = { finish() }) { Text("Finish") }
            }
        }
    }
}

// ------------------------------------------------------------------------------------------------
// Unlock: gesture -> fingerprint (or backup passphrase)
// ------------------------------------------------------------------------------------------------
private enum class Phase { GESTURE, BIO, PASS, FORGOT, NEW_GESTURE, NEW_CONFIRM }

@Composable
fun UnlockScreen(vm: MainViewModel) {
    val ctx = LocalContext.current
    val activity = remember { ctx.findActivity() }
    val scope = rememberCoroutineScope()
    var phase by remember { mutableStateOf(Phase.GESTURE) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var clear by remember { mutableIntStateOf(0) }
    var lockMs by remember { mutableLongStateOf(vm.auth.lockRemainingMs()) }
    var firstNew by remember { mutableStateOf<List<String>>(emptyList()) }
    var pass by remember { mutableStateOf("") }

    LaunchedEffect(Unit) { while (true) { lockMs = vm.auth.lockRemainingMs(); delay(500) } }

    fun nextFactor() {
        error = null
        phase = if (vm.biometricEnabled && BiometricHelper.isAvailable(ctx)) Phase.BIO else Phase.PASS
        if (phase == Phase.PASS) { pass = "" }
    }

    fun handle(r: AuthResult, onOk: () -> Unit) {
        when (r) {
            is AuthResult.Success -> { error = null; onOk() }
            is AuthResult.Wrong -> { error = "Incorrect. ${r.attemptsLeft} attempt(s) left before a temporary lock."; clear++ }
            is AuthResult.Locked -> { error = null; lockMs = r.remainingMs; clear++ }
        }
    }

    val startBio: () -> Unit = {
        BiometricHelper.prompt(activity, "Phantom Vault", "Verify your fingerprint to open the vault") { r ->
            when (r) {
                is BioResult.Success -> SessionManager.unlock()
                is BioResult.UseBackup -> { pass = ""; error = null; phase = Phase.PASS }
                is BioResult.Error -> error = r.message
            }
        }
    }
    LaunchedEffect(phase) { if (phase == Phase.BIO) startBio() }

    val lockedText = if (lockMs > 0) "Too many attempts. Try again in ${formatCountdown(lockMs)}." else null

    when (phase) {
        Phase.GESTURE -> GestureCapture(
            title = "PHANTOM VAULT", hint = "Enter your gesture", submitLabel = "Unlock",
            busy = busy, error = lockedText ?: error, clearSignal = clear,
            onSubmit = { t ->
                if (lockMs > 0) { clear++ } else scope.launch {
                    busy = true
                    val r = vm.auth.verifyGesture(t)
                    busy = false
                    handle(r) { nextFactor() }
                }
            },
            footer = { TextButton(onClick = { pass = ""; error = null; phase = Phase.FORGOT }) { Text("Forgot gesture?") } }
        )

        Phase.BIO -> Column(
            Modifier.fillMaxSize().systemBarsPadding().padding(28.dp),
            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(Icons.Filled.Fingerprint, null, tint = Cyan, modifier = Modifier.size(88.dp))
            Spacer(Modifier.height(12.dp))
            Text("Touch the fingerprint sensor", color = TextPrimary, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            error?.let { Text(it, color = Danger, modifier = Modifier.padding(top = 8.dp), textAlign = TextAlign.Center) }
            Spacer(Modifier.height(20.dp))
            Button(onClick = { error = null; startBio() }) { Text("Try fingerprint again") }
            TextButton(onClick = { pass = ""; error = null; phase = Phase.PASS }) { Text("Use backup passphrase") }
        }

        Phase.PASS, Phase.FORGOT -> Column(
            Modifier.fillMaxSize().systemBarsPadding().padding(24.dp),
            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(Icons.Filled.Lock, null, tint = Cyan, modifier = Modifier.size(56.dp))
            Spacer(Modifier.height(8.dp))
            Text(
                if (phase == Phase.FORGOT) "Reset gesture" else "Backup passphrase",
                style = MaterialTheme.typography.titleLarge, color = TextPrimary
            )
            Text(
                if (phase == Phase.FORGOT) "Enter your backup passphrase to create a new gesture. Your files are not affected."
                else "Enter your backup passphrase to continue.",
                color = TextMuted, textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 8.dp)
            )
            PasswordField(pass, { pass = it }, "Passphrase")
            (lockedText ?: error)?.let { Text(it, color = Danger, modifier = Modifier.padding(top = 8.dp), textAlign = TextAlign.Center) }
            Spacer(Modifier.height(16.dp))
            Button(enabled = !busy && pass.isNotEmpty() && lockMs == 0L, onClick = {
                scope.launch {
                    busy = true
                    val r = vm.auth.verifyPassphrase(pass)
                    busy = false
                    handle(r) {
                        pass = ""
                        if (phase == Phase.FORGOT) { phase = Phase.NEW_GESTURE; clear++ } else SessionManager.unlock()
                    }
                }
            }) { Text(if (busy) "Checking…" else "Continue") }
            TextButton(onClick = { pass = ""; error = null; phase = Phase.GESTURE; clear++ }) { Text("Back") }
        }

        Phase.NEW_GESTURE -> GestureCapture(
            title = "New gesture", hint = "Create a dot/line sequence (minimum ${AuthRepository.MIN_STEPS} gestures).",
            submitLabel = "Continue", busy = false, error = error, clearSignal = clear,
            onSubmit = { t ->
                val problem = vm.auth.validateGesture(t)
                if (problem != null) { error = problem; clear++ } else { firstNew = t; error = null; clear++; phase = Phase.NEW_CONFIRM }
            }
        )

        Phase.NEW_CONFIRM -> GestureCapture(
            title = "Confirm new gesture", hint = "Repeat the new sequence.",
            submitLabel = "Save", busy = busy, error = error, clearSignal = clear,
            onSubmit = { t ->
                if (t != firstNew) { error = "That did not match. Try again."; clear++ } else scope.launch {
                    busy = true
                    vm.auth.setGesture(t)
                    busy = false
                    vm.toast("Gesture updated.")
                    nextFactor()
                }
            },
            footer = { TextButton(onClick = { phase = Phase.NEW_GESTURE; error = null; clear++ }) { Text("Start over") } }
        )
    }
}

/** Settings flow: verify current gesture, then set and confirm a new one. */
@Composable
fun ChangeGestureScreen(vm: MainViewModel, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    var step by remember { mutableIntStateOf(0) }
    var first by remember { mutableStateOf<List<String>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var clear by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var lockMs by remember { mutableLongStateOf(vm.auth.lockRemainingMs()) }
    LaunchedEffect(Unit) { while (true) { lockMs = vm.auth.lockRemainingMs(); delay(500) } }

    CyberBackground {
        when (step) {
            0 -> GestureCapture(
                title = "Current gesture", hint = "Verify your current gesture first.", submitLabel = "Verify",
                busy = busy, error = if (lockMs > 0) "Locked. Try again in ${formatCountdown(lockMs)}." else error, clearSignal = clear,
                onSubmit = { t ->
                    scope.launch {
                        busy = true
                        val r = vm.auth.verifyGesture(t)
                        busy = false
                        when (r) {
                            is AuthResult.Success -> { error = null; clear++; step = 1 }
                            is AuthResult.Wrong -> { error = "Incorrect. ${r.attemptsLeft} attempt(s) left."; clear++ }
                            is AuthResult.Locked -> { lockMs = r.remainingMs; clear++ }
                        }
                    }
                },
                footer = { TextButton(onClick = onDone) { Text("Cancel") } }
            )
            1 -> GestureCapture(
                title = "New gesture", hint = "Create a dot/line sequence (minimum ${AuthRepository.MIN_STEPS} gestures).",
                submitLabel = "Continue", busy = false, error = error, clearSignal = clear,
                onSubmit = { t ->
                    val p = vm.auth.validateGesture(t)
                    if (p != null) { error = p; clear++ } else { first = t; error = null; clear++; step = 2 }
                },
                footer = { TextButton(onClick = onDone) { Text("Cancel") } }
            )
            else -> GestureCapture(
                title = "Confirm new gesture", hint = "Repeat the new sequence.", submitLabel = "Save",
                busy = busy, error = error, clearSignal = clear,
                onSubmit = { t ->
                    if (t != first) { error = "That did not match."; clear++ } else scope.launch {
                        busy = true
                        vm.auth.setGesture(t)
                        busy = false
                        vm.toast("Gesture password changed.")
                        onDone()
                    }
                },
                footer = { TextButton(onClick = onDone) { Text("Cancel") } }
            )
        }
    }
}
