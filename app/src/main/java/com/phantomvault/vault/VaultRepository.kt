package com.phantomvault.vault

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.exifinterface.media.ExifInterface
import com.phantomvault.appmanager.ApkManager
import com.phantomvault.database.FolderEntity
import com.phantomvault.database.ItemEntity
import com.phantomvault.database.VaultDao
import com.phantomvault.encryption.FileCrypto
import com.phantomvault.encryption.KeyStoreManager
import com.phantomvault.security.TempFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class ImportOutcome(val name: String, val originalDeleted: Boolean?)

class VaultRepository(private val ctx: Context, private val dao: VaultDao) {
    private val vaultDir = File(ctx.filesDir, "vault").apply { mkdirs() }
    private val cache = ConcurrentHashMap<String, Pair<ItemEntity, VaultFile>>()

    fun dataFile(id: String) = File(vaultDir, "$id.pvf")
    private fun iconFile(id: String) = File(vaultDir, "$id.pvi")

    val files: Flow<List<VaultFile>> =
        dao.observeItems().map { list -> list.map { toModel(it) } }.flowOn(Dispatchers.Default)

    val folders: Flow<List<VaultFolder>> =
        dao.observeFolders().map { list ->
            list.map { VaultFolder(it.id, safe(it.encName, "Unreadable folder"), it.parentId) }
        }.flowOn(Dispatchers.Default)

    fun clearCache() = cache.clear()

    private fun safe(enc: String, fallback: String): String =
        runCatching { KeyStoreManager.decryptString(enc) }.getOrDefault(fallback)

    private fun toModel(e: ItemEntity): VaultFile {
        cache[e.id]?.let { if (it.first == e) return it.second }
        val meta = e.encMeta?.let { runCatching { ApkMeta.fromJson(KeyStoreManager.decryptString(it)) }.getOrNull() }
        val f = VaultFile(
            id = e.id,
            name = safe(e.encName, "Unreadable item"),
            mime = safe(e.encMime, "application/octet-stream"),
            kind = runCatching { FileKind.valueOf(e.kind) }.getOrDefault(FileKind.OTHER),
            size = e.size, addedAt = e.addedAt, folderId = e.folderId, meta = meta, hasIcon = e.hasIcon
        )
        cache[e.id] = e to f
        return f
    }

    suspend fun import(uri: Uri, folderId: String?, deleteOriginal: Boolean): ImportOutcome =
        withContext(Dispatchers.IO) {
            val cr = ctx.contentResolver
            var name = "file"
            var size = -1L
            cr.query(uri, null, null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (ni >= 0) c.getString(ni)?.let { name = it }
                    val si = c.getColumnIndex(OpenableColumns.SIZE)
                    if (si >= 0 && !c.isNull(si)) size = c.getLong(si)
                }
            }
            val ext = name.substringAfterLast('.', "").lowercase()
            val mime = cr.getType(uri)?.takeIf { it != "application/octet-stream" }
                ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                ?: "application/octet-stream"
            val kind = detectKind(name, mime)

            val needed = if (kind == FileKind.APK) size * 2 else size
            if (size > 0 && ctx.filesDir.usableSpace < needed + 8L * 1024 * 1024) {
                throw VaultException("Not enough free storage to import \"$name\". Free up space and try again.")
            }

            val id = UUID.randomUUID().toString()
            val target = dataFile(id)
            var meta: ApkMeta? = null
            var icon: ByteArray? = null
            var plainSize = 0L
            try {
                if (kind == FileKind.APK) {
                    val tmp = TempFiles.newFile(ctx, ".apk")
                    try {
                        val digest = MessageDigest.getInstance("SHA-256")
                        (cr.openInputStream(uri) ?: throw VaultException("Cannot open \"$name\"."))
                            .use { ins ->
                                FileOutputStream(tmp).use { o ->
                                    val buf = ByteArray(64 * 1024)
                                    while (true) {
                                        val r = ins.read(buf)
                                        if (r < 0) break
                                        digest.update(buf, 0, r)
                                        o.write(buf, 0, r)
                                    }
                                }
                            }
                        val parsed = ApkManager.parse(ctx, tmp)
                            ?: throw VaultException(
                                "\"$name\" is not a valid, installable APK (split/bundle packages such as .apks or .xapk are not supported)."
                            )
                        meta = parsed.meta.copy(sha256 = ApkManager.hex(digest.digest()))
                        icon = parsed.icon
                        plainSize = FileInputStream(tmp).use { FileCrypto.encrypt(it, target) }
                    } finally {
                        tmp.delete()
                    }
                } else {
                    val ins = cr.openInputStream(uri) ?: throw VaultException("Cannot open \"$name\".")
                    plainSize = ins.use { FileCrypto.encrypt(it, target) }
                }

                if (icon != null) FileCrypto.encrypt(ByteArrayInputStream(icon), iconFile(id))
                dao.putItem(
                    ItemEntity(
                        id = id,
                        encName = KeyStoreManager.encryptString(name),
                        encMime = KeyStoreManager.encryptString(mime),
                        kind = kind.name,
                        size = plainSize,
                        addedAt = System.currentTimeMillis(),
                        folderId = folderId,
                        encMeta = meta?.let { KeyStoreManager.encryptString(it.toJson()) },
                        hasIcon = icon != null
                    )
                )
            } catch (e: IOException) {
                target.delete(); iconFile(id).delete()
                if (e.message?.contains("ENOSPC", true) == true || e.message?.contains("No space", true) == true) {
                    throw VaultException("Storage is full. \"$name\" was not imported.")
                }
                throw e
            } catch (e: Exception) {
                target.delete(); iconFile(id).delete()
                throw e
            }

            val deleted: Boolean? = if (deleteOriginal) {
                runCatching { DocumentsContract.isDocumentUri(ctx, uri) && DocumentsContract.deleteDocument(cr, uri) }
                    .getOrDefault(false)
            } else null
            ImportOutcome(name, deleted)
        }

    suspend fun createFolder(name: String, parentId: String?) {
        dao.putFolder(FolderEntity(UUID.randomUUID().toString(), KeyStoreManager.encryptString(name), parentId, System.currentTimeMillis()))
    }

    suspend fun renameFile(id: String, newName: String) {
        val e = dao.item(id) ?: throw VaultException("Item no longer exists.")
        dao.putItem(e.copy(encName = KeyStoreManager.encryptString(newName)))
    }

    suspend fun renameFolder(id: String, newName: String) {
        val f = dao.allFolders().firstOrNull { it.id == id } ?: throw VaultException("Folder no longer exists.")
        dao.putFolder(f.copy(encName = KeyStoreManager.encryptString(newName)))
    }

    suspend fun moveFile(id: String, folderId: String?) {
        val e = dao.item(id) ?: throw VaultException("Item no longer exists.")
        dao.putItem(e.copy(folderId = folderId))
    }

    suspend fun deleteFile(id: String) = withContext(Dispatchers.IO) {
        dataFile(id).delete(); iconFile(id).delete()
        dao.deleteItem(id); cache.remove(id)
        Unit
    }

    suspend fun deleteFolderTree(id: String) = withContext(Dispatchers.IO) {
        val all = dao.allFolders()
        val ids = mutableSetOf(id)
        var grew = true
        while (grew) {
            grew = false
            all.filter { it.parentId in ids && it.id !in ids }.forEach { ids += it.id; grew = true }
        }
        dao.allItems().filter { it.folderId in ids }.forEach { deleteFile(it.id) }
        ids.forEach { dao.deleteFolder(it) }
    }

    fun openStream(id: String): InputStream = FileCrypto.openDecrypted(dataFile(id))

    fun iconBytes(id: String): ByteArray? = runCatching {
        FileCrypto.openDecrypted(iconFile(id)).use { it.readBytes() }
    }.getOrNull()

    /** Writes a decrypted copy into the private temp dir. Caller must delete it. */
    suspend fun decryptToTemp(id: String, suffix: String): File = withContext(Dispatchers.IO) {
        val item = dao.item(id) ?: throw VaultException("Item no longer exists.")
        if (ctx.cacheDir.usableSpace < item.size + 8L * 1024 * 1024) {
            throw VaultException("Not enough free storage to open this file temporarily.")
        }
        val tmp = TempFiles.newFile(ctx, suffix)
        try {
            openStream(id).use { ins -> FileOutputStream(tmp).use { ins.copyTo(it) } }
            tmp
        } catch (e: Throwable) {
            tmp.delete()
            throw e
        }
    }

    suspend fun exportTo(id: String, target: Uri) = withContext(Dispatchers.IO) {
        val out = ctx.contentResolver.openOutputStream(target, "wt") ?: throw VaultException("Cannot write to the chosen location.")
        out.use { o -> openStream(id).use { it.copyTo(o) } }
    }

    fun decodeBitmap(id: String, maxPx: Int): Bitmap? {
        if (dataFile(id).length() > 64L * 1024 * 1024) return null
        val bytes = ByteArrayOutputStream().also { bos -> openStream(id).use { it.copyTo(bos) } }.toByteArray()
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxPx) sample *= 2
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return null
        val rotation = runCatching {
            when (ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        }.getOrDefault(0f)
        return if (rotation != 0f) {
            Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(rotation) }, true)
        } else bmp
    }

    fun vaultBytes(): Long = vaultDir.listFiles()?.sumOf { it.length() } ?: 0L
}
