package com.phantomvault.gallery

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import com.phantomvault.vault.VaultRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/** In-memory only: thumbnails are decrypted straight into RAM and never written to disk. */
class ThumbnailLoader(private val repo: VaultRepository) {
    private val cache = object : LruCache<String, Bitmap>(((Runtime.getRuntime().maxMemory() / 1024) / 8).toInt()) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }
    private val icons = LruCache<String, Bitmap>(64)
    private val gate = Semaphore(3)

    suspend fun thumb(id: String, px: Int): Bitmap? {
        cache.get(id)?.let { return it }
        val bmp = gate.withPermit {
            withContext(Dispatchers.IO) { runCatching { repo.decodeBitmap(id, px) }.getOrNull() }
        }
        if (bmp != null) cache.put(id, bmp)
        return bmp
    }

    suspend fun icon(id: String): Bitmap? {
        icons.get(id)?.let { return it }
        val bmp = withContext(Dispatchers.IO) {
            repo.iconBytes(id)?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
        }
        if (bmp != null) icons.put(id, bmp)
        return bmp
    }

    fun clear() {
        cache.evictAll()
        icons.evictAll()
    }
}
