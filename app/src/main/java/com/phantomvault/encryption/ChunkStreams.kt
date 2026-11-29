package com.phantomvault.encryption

import java.io.DataOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.GeneralSecurityException
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

class CorruptedFileException(message: String, cause: Throwable? = null) : IOException(message, cause)

const val CHUNK_SIZE = 64 * 1024
private const val TAG_BYTES = 16

private fun chunkIv(prefix: ByteArray, counter: Long): ByteArray {
    val iv = ByteArray(12)
    System.arraycopy(prefix, 0, iv, 0, 4)
    for (i in 0 until 8) iv[4 + i] = (counter ushr (56 - 8 * i)).toByte()
    return iv
}

/** PBKDF2-HMAC-SHA256 -> AES-256 key (used for backup files). */
fun deriveKey(password: CharArray, salt: ByteArray, iterations: Int): SecretKey {
    val spec = PBEKeySpec(password, salt, iterations, 256)
    try {
        val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return SecretKeySpec(bytes, "AES")
    } finally {
        spec.clearPassword()
    }
}

/**
 * Streaming AES-256-GCM. The plaintext is split in 64 KiB chunks; every chunk is authenticated with a
 * unique IV (4-byte random prefix + 8-byte counter) and a "last chunk" flag as AAD, so reordering,
 * dropping or truncating chunks is detected.
 */
class ChunkEncryptOutputStream(
    private val key: SecretKey,
    private val prefix: ByteArray,
    private val out: OutputStream
) : OutputStream() {
    private val buf = ByteArray(CHUNK_SIZE)
    private var len = 0
    private var counter = 0L
    private var closed = false
    private val data = DataOutputStream(out)

    override fun write(b: Int) { write(byteArrayOf(b.toByte()), 0, 1) }

    override fun write(b: ByteArray, off: Int, n: Int) {
        var o = off
        var remaining = n
        while (remaining > 0) {
            if (len == CHUNK_SIZE) flushChunk(false)
            val c = minOf(remaining, CHUNK_SIZE - len)
            System.arraycopy(b, o, buf, len, c)
            len += c; o += c; remaining -= c
        }
    }

    private fun flushChunk(last: Boolean) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, chunkIv(prefix, counter)))
        cipher.updateAAD(byteArrayOf(if (last) 1 else 0))
        val ct = cipher.doFinal(buf, 0, len)
        data.writeInt(ct.size)
        data.write(ct)
        counter++
        len = 0
    }

    override fun flush() { out.flush() }

    override fun close() {
        if (closed) return
        closed = true
        try {
            flushChunk(true)
            data.flush()
        } finally {
            out.close()
        }
    }
}

class ChunkDecryptInputStream(
    private val key: SecretKey,
    private val prefix: ByteArray,
    private val src: InputStream
) : InputStream() {
    private var buf = ByteArray(0)
    private var pos = 0
    private var counter = 0L
    private var finished = false
    private var nextLen: Int = readLen()
    private val one = ByteArray(1)

    private fun readLen(): Int {
        val b = ByteArray(4)
        var got = 0
        while (got < 4) {
            val r = src.read(b, got, 4 - got)
            if (r < 0) {
                if (got == 0) return -1
                throw CorruptedFileException("Truncated encrypted data")
            }
            got += r
        }
        return ((b[0].toInt() and 0xFF) shl 24) or ((b[1].toInt() and 0xFF) shl 16) or
            ((b[2].toInt() and 0xFF) shl 8) or (b[3].toInt() and 0xFF)
    }

    private fun fill(): Boolean {
        if (finished) return false
        val len = nextLen
        if (len < TAG_BYTES || len > CHUNK_SIZE + TAG_BYTES) throw CorruptedFileException("Invalid chunk length")
        val ct = ByteArray(len)
        var got = 0
        while (got < len) {
            val r = src.read(ct, got, len - got)
            if (r < 0) throw CorruptedFileException("Truncated encrypted data")
            got += r
        }
        nextLen = readLen()
        val last = nextLen < 0
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, chunkIv(prefix, counter)))
            cipher.updateAAD(byteArrayOf(if (last) 1 else 0))
            buf = cipher.doFinal(ct)
        } catch (e: GeneralSecurityException) {
            throw CorruptedFileException("Authentication failed (wrong key or modified data)", e)
        }
        pos = 0
        counter++
        if (last) finished = true
        return true
    }

    override fun read(): Int = if (read(one, 0, 1) < 0) -1 else one[0].toInt() and 0xFF

    override fun read(b: ByteArray, off: Int, n: Int): Int {
        if (n == 0) return 0
        while (pos >= buf.size) {
            if (!fill()) return -1
        }
        val c = minOf(n, buf.size - pos)
        System.arraycopy(buf, pos, b, off, c)
        pos += c
        return c
    }

    override fun close() { src.close() }
}

/** Reads at most [remaining] bytes from [src]; does not close it. */
class BoundedInputStream(private val src: InputStream, private var remaining: Long) : InputStream() {
    override fun read(): Int {
        if (remaining <= 0) return -1
        val r = src.read()
        if (r < 0) throw EOFException("Unexpected end of stream")
        remaining--
        return r
    }

    override fun read(b: ByteArray, off: Int, n: Int): Int {
        if (remaining <= 0) return -1
        val r = src.read(b, off, minOf(n.toLong(), remaining).toInt())
        if (r < 0) throw EOFException("Unexpected end of stream")
        remaining -= r
        return r
    }

    fun drain() {
        val buf = ByteArray(8192)
        while (read(buf, 0, buf.size) >= 0) { /* discard */ }
    }

    override fun close() { /* leave the underlying stream open */ }
}
