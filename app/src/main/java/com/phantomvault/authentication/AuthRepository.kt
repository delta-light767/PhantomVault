package com.phantomvault.authentication

import android.content.Context
import android.util.Base64
import com.phantomvault.encryption.KeyStoreManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

sealed interface AuthResult {
    object Success : AuthResult
    data class Wrong(val attemptsLeft: Int) : AuthResult
    data class Locked(val remainingMs: Long) : AuthResult
}

/**
 * Stores only salted PBKDF2-HMAC-SHA256 verifiers (additionally wrapped by the Keystore key) for the
 * gesture sequence and the backup passphrase. The original gesture is never stored.
 */
class AuthRepository(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("pv_auth", Context.MODE_PRIVATE)

    companion object {
        const val FREE_ATTEMPTS = 5
        const val MIN_STEPS = 4
        const val MIN_PASSPHRASE = 8
        private const val ITERATIONS = 150_000
        private const val K_GESTURE = "g"
        private const val K_PASS = "p"
        private const val K_BIO = "bio"
        private const val K_FAILS = "fails"
        private const val K_LOCK_UNTIL = "lock_until"
        private val random = SecureRandom()
    }

    fun isSetUp(): Boolean = prefs.contains(K_GESTURE) && prefs.contains(K_PASS)

    var biometricEnabled: Boolean
        get() = prefs.getBoolean(K_BIO, false)
        set(v) { prefs.edit().putBoolean(K_BIO, v).apply() }

    fun lockRemainingMs(): Long =
        (prefs.getLong(K_LOCK_UNTIL, 0L) - System.currentTimeMillis()).coerceAtLeast(0L)

    fun validateGesture(tokens: List<String>): String? = when {
        tokens.size < MIN_STEPS -> "Use at least $MIN_STEPS steps so the gesture cannot be unlocked by accident."
        tokens.toSet().size < 2 -> "Use at least two different kinds of steps (for example a line and a tap)."
        else -> null
    }

    fun validatePassphrase(p: String): String? =
        if (p.length < MIN_PASSPHRASE) "Backup passphrase must be at least $MIN_PASSPHRASE characters." else null

    private fun derive(secret: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(secret.toCharArray(), salt, ITERATIONS, 256)
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun store(key: String, secret: String) {
        val salt = ByteArray(16).also { random.nextBytes(it) }
        val hash = derive(secret, salt)
        val blob = Base64.encodeToString(salt, Base64.NO_WRAP) + ":" + Base64.encodeToString(hash, Base64.NO_WRAP)
        prefs.edit().putString(key, KeyStoreManager.encryptString(blob)).apply()
    }

    private fun matches(key: String, secret: String): Boolean {
        val enc = prefs.getString(key, null) ?: return false
        val blob = try { KeyStoreManager.decryptString(enc) } catch (e: Exception) { return false }
        val parts = blob.split(":")
        if (parts.size != 2) return false
        val salt = Base64.decode(parts[0], Base64.NO_WRAP)
        val expected = Base64.decode(parts[1], Base64.NO_WRAP)
        return MessageDigest.isEqual(derive(secret, salt), expected)
    }

    suspend fun setGesture(tokens: List<String>) = withContext(Dispatchers.Default) {
        store(K_GESTURE, tokens.joinToString("|"))
    }

    suspend fun setPassphrase(passphrase: String) = withContext(Dispatchers.Default) {
        store(K_PASS, passphrase)
    }

    suspend fun verifyGesture(tokens: List<String>): AuthResult = verify(K_GESTURE, tokens.joinToString("|"))

    suspend fun verifyPassphrase(passphrase: String): AuthResult = verify(K_PASS, passphrase)

    suspend fun changePassphrase(old: String, new: String): AuthResult {
        val r = verifyPassphrase(old)
        if (r is AuthResult.Success) setPassphrase(new)
        return r
    }

    private suspend fun verify(key: String, secret: String): AuthResult = withContext(Dispatchers.Default) {
        val remaining = lockRemainingMs()
        if (remaining > 0) return@withContext AuthResult.Locked(remaining)
        if (matches(key, secret)) {
            prefs.edit().putInt(K_FAILS, 0).putLong(K_LOCK_UNTIL, 0L).apply()
            AuthResult.Success
        } else registerFailure()
    }

    /** After [FREE_ATTEMPTS] failures: 30 s, 60 s, 2 min, ... doubling up to 1 hour. */
    private fun registerFailure(): AuthResult {
        val n = prefs.getInt(K_FAILS, 0) + 1
        val editor = prefs.edit().putInt(K_FAILS, n)
        if (n < FREE_ATTEMPTS) {
            editor.apply()
            return AuthResult.Wrong(FREE_ATTEMPTS - n)
        }
        val delay = minOf(30_000L shl minOf(n - FREE_ATTEMPTS, 7), 3_600_000L)
        editor.putLong(K_LOCK_UNTIL, System.currentTimeMillis() + delay).apply()
        return AuthResult.Locked(delay)
    }
}
