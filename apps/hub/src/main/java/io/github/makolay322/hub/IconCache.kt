package io.github.makolay322.hub

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import io.github.makolay322.core.update.AppUpdater
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Downloads app icons once and keeps them on disk (cacheDir/icons) plus a small memory cache. */
object IconCache {
    private const val MAX_BYTES = 512 shl 10
    private const val MAX_AGE_MS = 7L * 24 * 60 * 60 * 1000
    private const val TARGET_PX = 192
    private val memory = LruCache<String, Bitmap>(32)

    fun peek(app: CatalogApp): Bitmap? = app.iconUrl?.let { memory.get(it) }

    /** Memory, then fresh disk copy, then network (falling back to a stale disk copy). Null if none. */
    suspend fun load(ctx: Context, app: CatalogApp): Bitmap? {
        val url = app.iconUrl ?: return null
        memory.get(url)?.let { return it }
        return withContext(Dispatchers.IO) {
            val file = fileFor(ctx, app.id, url)
            val fresh = file.isFile && System.currentTimeMillis() - file.lastModified() < MAX_AGE_MS
            val bmp = (if (fresh) decode(file.readBytes()) else null)
                ?: download(url)?.also { (bytes, _) -> writeAtomically(file, bytes) }?.second
                ?: if (file.isFile) decode(file.readBytes()) else null
            bmp?.also { memory.put(url, it) }
        }
    }

    private fun download(url: String): Pair<ByteArray, Bitmap>? = runCatching {
        val bytes = AppUpdater.fetch(url, "kolay-hub", MAX_BYTES)
        decode(bytes)?.let { bytes to it }
    }.getOrNull()

    private fun writeAtomically(file: File, bytes: ByteArray) {
        runCatching {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeBytes(bytes)
            if (!tmp.renameTo(file)) tmp.delete()
        }
    }

    internal fun decode(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0 || bounds.outWidth > 2048 || bounds.outHeight > 2048) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= TARGET_PX) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }

    private fun fileFor(ctx: Context, id: String, url: String): File {
        val h = MessageDigest.getInstance("SHA-256").digest(url.toByteArray()).take(4).joinToString("") { "%02x".format(it) }
        return File(File(ctx.cacheDir, "icons"), "$id-$h.png")
    }
}

/** Throttle for the background self-update check. */
object AutoUpdatePolicy {
    const val INTERVAL_MS = 6L * 60 * 60 * 1000

    fun due(now: Long, lastCheck: Long, intervalMs: Long = INTERVAL_MS): Boolean =
        lastCheck <= 0L || now < lastCheck || now - lastCheck >= intervalMs
}
