package com.phantomvault.vault

import android.content.Context
import android.net.Uri
import com.phantomvault.database.FolderEntity
import com.phantomvault.database.ItemEntity
import com.phantomvault.database.VaultDao
import com.phantomvault.encryption.BoundedInputStream
import com.phantomvault.encryption.ChunkDecryptInputStream
import com.phantomvault.encryption.ChunkEncryptOutputStream
import com.phantomvault.encryption.CorruptedFileException
import com.phantomvault.encryption.FileCrypto
import com.phantomvault.encryption.KeyStoreManager
import com.phantomvault.encryption.deriveKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.security.SecureRandom

data class RestoreResult(val restored: Int, val skipped: Int, val folders: Int)

/**
 * Portable encrypted backup ("*.pvbackup"). The Keystore key cannot leave the device, so the backup is
 * protected by a key derived (PBKDF2-HMAC-SHA256, 210k iterations) from a password the user chooses.
 * Restoring re-encrypts every file under the new device's Keystore key.
 */
class BackupManager(private val ctx: Context, private val repo: VaultRepository, private val dao: VaultDao) {
    private val magic = "PVB1".toByteArray()
    private val iterations = 210_000
    private val random = SecureRandom()

    private fun dec(s: String) = KeyStoreManager.decryptString(s)

    private fun writeOpt(o: DataOutputStream, s: String?) {
        o.writeBoolean(s != null)
        if (s != null) o.writeUTF(s)
    }

    private fun readOpt(i: DataInputStream): String? = if (i.readBoolean()) i.readUTF() else null

    suspend fun export(target: Uri, password: CharArray): Int = withContext(Dispatchers.IO) {
        val salt = ByteArray(16).also { random.nextBytes(it) }
        val prefix = ByteArray(4).also { random.nextBytes(it) }
        val key = deriveKey(password, salt, iterations)
        val items = dao.allItems()
        val folders = dao.allFolders()
        val raw = ctx.contentResolver.openOutputStream(target, "wt")
            ?: throw VaultException("Cannot write to the chosen backup location.")
        raw.use {
            val bos = BufferedOutputStream(it, 64 * 1024)
            val header = DataOutputStream(bos)
            header.write(magic); header.write(salt); header.writeInt(iterations); header.write(prefix)
            header.flush()
            val enc = ChunkEncryptOutputStream(key, prefix, bos)
            val out = DataOutputStream(enc)
            out.writeInt(1)
            out.writeInt(folders.size)
            folders.forEach { f ->
                out.writeUTF(f.id); out.writeUTF(dec(f.encName)); writeOpt(out, f.parentId); out.writeLong(f.createdAt)
            }
            out.writeInt(items.size)
            items.forEach { e ->
                val name = dec(e.encName)
                out.writeUTF(e.id); out.writeUTF(name); out.writeUTF(dec(e.encMime)); out.writeUTF(e.kind)
                out.writeLong(e.size); out.writeLong(e.addedAt); writeOpt(out, e.folderId)
                writeOpt(out, e.encMeta?.let { m -> dec(m) })
                val icon = if (e.hasIcon) repo.iconBytes(e.id) else null
                out.writeInt(icon?.size ?: 0)
                if (icon != null) out.write(icon)
                val copied = try {
                    repo.openStream(e.id).use { ins -> ins.copyTo(out) }
                } catch (ex: CorruptedFileException) {
                    throw VaultException("\"$name\" is damaged and cannot be included. Delete or re-import it, then retry.")
                }
                if (copied != e.size) throw VaultException("\"$name\" has an inconsistent size and cannot be backed up.")
            }
            out.flush()
            enc.close()
        }
        items.size
    }

    suspend fun restore(source: Uri, password: CharArray): RestoreResult = withContext(Dispatchers.IO) {
        val raw = ctx.contentResolver.openInputStream(source) ?: throw VaultException("Cannot open the backup file.")
        try {
            raw.use {
                val bis = BufferedInputStream(it, 64 * 1024)
                val header = DataInputStream(bis)
                val m = ByteArray(4); header.readFully(m)
                if (!m.contentEquals(magic)) throw VaultException("This is not a Phantom Vault backup file.")
                val salt = ByteArray(16); header.readFully(salt)
                val iter = header.readInt()
                if (iter !in 10_000..2_000_000) throw VaultException("Backup header is damaged.")
                val prefix = ByteArray(4); header.readFully(prefix)
                val key = deriveKey(password, salt, iter)
                val inp = DataInputStream(BufferedInputStream(ChunkDecryptInputStream(key, prefix, bis), 64 * 1024))

                if (inp.readInt() != 1) throw VaultException("Unsupported backup version.")
                val folderCount = inp.readInt()
                repeat(folderCount) {
                    val id = inp.readUTF(); val name = inp.readUTF(); val parent = readOpt(inp); val created = inp.readLong()
                    dao.putFolder(FolderEntity(id, KeyStoreManager.encryptString(name), parent, created))
                }
                val existing = dao.allItems().map { e -> e.id }.toSet()
                var restored = 0
                var skipped = 0
                val itemCount = inp.readInt()
                repeat(itemCount) {
                    val id = inp.readUTF(); val name = inp.readUTF(); val mime = inp.readUTF(); val kind = inp.readUTF()
                    val size = inp.readLong(); val added = inp.readLong(); val folder = readOpt(inp); val meta = readOpt(inp)
                    val iconLen = inp.readInt()
                    val icon = if (iconLen > 0) ByteArray(iconLen).also { b -> inp.readFully(b) } else null
                    val bounded = BoundedInputStream(inp, size)
                    if (id in existing) {
                        bounded.drain(); skipped++
                    } else {
                        val target = repo.dataFile(id)
                        val written = FileCrypto.encrypt(bounded, target)
                        if (written != size) { target.delete(); throw CorruptedFileException("Backup entry is incomplete") }
                        if (icon != null) {
                            FileCrypto.encrypt(ByteArrayInputStream(icon), java.io.File(target.parentFile, "$id.pvi"))
                        }
                        dao.putItem(
                            ItemEntity(
                                id, KeyStoreManager.encryptString(name), KeyStoreManager.encryptString(mime), kind, size, added,
                                folder, meta?.let { s -> KeyStoreManager.encryptString(s) }, icon != null
                            )
                        )
                        restored++
                    }
                }
                RestoreResult(restored, skipped, folderCount)
            }
        } catch (e: CorruptedFileException) {
            throw VaultException("Wrong password, or the backup file is damaged.")
        } catch (e: EOFException) {
            throw VaultException("The backup file is incomplete or damaged.")
        }
    }
}
