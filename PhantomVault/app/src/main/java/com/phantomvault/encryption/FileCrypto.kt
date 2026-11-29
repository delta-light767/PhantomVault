package com.phantomvault.encryption

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.security.SecureRandom
import javax.crypto.spec.SecretKeySpec

/**
 * Vault file format:  "PVF1" | int wrappedLen | wrappedDataKey | 4-byte IV prefix | chunks...
 * Each file gets its own random AES-256 data key. The data key is wrapped (AES-GCM) by the
 * Keystore master key, which never leaves secure hardware / the Keystore.
 */
object FileCrypto {
    private val MAGIC = byteArrayOf('P'.code.toByte(), 'V'.code.toByte(), 'F'.code.toByte(), '1'.code.toByte())
    private val random = SecureRandom()

    /** Streams [input] into [target]. Returns the number of plaintext bytes processed. */
    fun encrypt(input: InputStream, target: File): Long {
        val dataKey = ByteArray(32).also { random.nextBytes(it) }
        val prefix = ByteArray(4).also { random.nextBytes(it) }
        val wrapped = KeyStoreManager.encrypt(dataKey)
        var total = 0L
        try {
            val out = BufferedOutputStream(FileOutputStream(target), 64 * 1024)
            try {
                val header = DataOutputStream(out)
                header.write(MAGIC)
                header.writeInt(wrapped.size)
                header.write(wrapped)
                header.write(prefix)
                header.flush()
                val enc = ChunkEncryptOutputStream(SecretKeySpec(dataKey, "AES"), prefix, out)
                val buf = ByteArray(32 * 1024)
                while (true) {
                    val r = input.read(buf)
                    if (r < 0) break
                    enc.write(buf, 0, r)
                    total += r
                }
                enc.close()
            } finally {
                runCatching { out.close() }
            }
        } catch (e: Throwable) {
            target.delete()
            throw e
        } finally {
            dataKey.fill(0)
        }
        return total
    }

    /** Opens a decrypting stream. Throws [CorruptedFileException] for damaged files. */
    fun openDecrypted(file: File): InputStream {
        val fis = FileInputStream(file)
        try {
            val input = BufferedInputStream(fis, 64 * 1024)
            val dis = DataInputStream(input)
            val magic = ByteArray(4)
            dis.readFully(magic)
            if (!magic.contentEquals(MAGIC)) throw CorruptedFileException("Not a Phantom Vault file")
            val wrapLen = dis.readInt()
            if (wrapLen !in 28..256) throw CorruptedFileException("Invalid file header")
            val wrapped = ByteArray(wrapLen)
            dis.readFully(wrapped)
            val prefix = ByteArray(4)
            dis.readFully(prefix)
            val dataKey = try {
                KeyStoreManager.decrypt(wrapped)
            } catch (e: Exception) {
                throw CorruptedFileException("File key cannot be unlocked on this device", e)
            }
            return ChunkDecryptInputStream(SecretKeySpec(dataKey, "AES"), prefix, input)
        } catch (e: Throwable) {
            runCatching { fis.close() }
            throw if (e is EOFException) CorruptedFileException("Truncated file", e) else e
        }
    }
}
