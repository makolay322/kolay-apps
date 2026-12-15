package io.github.makolay322.scan.ocr

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale

/**
 * Manages on-demand Tesseract fast language models in `filesDir/tesseract/tessdata/`.
 * No traineddata is bundled in the APK. Downloads are verified against pinned SHA-256 digests
 * before being committed atomically.
 */
class TessDataManager(private val baseDir: File) {

    constructor(context: Context) : this(File(context.applicationContext.filesDir, "tesseract"))

    val tessDataParent: File get() = baseDir
    val tessDataDir: File get() = File(baseDir, "tessdata")

    fun fileFor(code: String): File = File(tessDataDir, "$code.traineddata")

    fun isInstalled(code: String): Boolean {
        val f = fileFor(code)
        return f.isFile && f.length() > 0L
    }

    fun installedCodes(): List<String> =
        OcrLanguage.catalog.filter { isInstalled(it.code) }.map { it.code }

    fun delete(code: String): Boolean {
        val f = fileFor(code)
        return !f.exists() || f.delete()
    }

    fun totalInstalledBytes(): Long =
        OcrLanguage.catalog.sumOf { lang ->
            val f = fileFor(lang.code)
            if (f.isFile) f.length() else 0L
        }

    suspend fun download(
        lang: OcrLanguage,
        onProgress: (Float) -> Unit = {},
    ): Result<File> = withContext(Dispatchers.IO) {
        tessDataDir.mkdirs()
        val tmp = File(tessDataDir, "${lang.code}.traineddata.part")
        val target = fileFor(lang.code)
        try {
            currentCoroutineContext().ensureActive()
            val actualSha = streamAndHash(lang.downloadUrl, lang.sizeBytes, tmp, onProgress)
            if (!verifySha256(actualSha, lang.sha256)) {
                throw IOException("SHA-256 mismatch for ${lang.code}")
            }
            if (target.exists() && !target.delete()) {
                throw IOException("Cannot replace existing traineddata")
            }
            if (!tmp.renameTo(target)) {
                throw IOException("Cannot finalize traineddata")
            }
            onProgress(1f)
            Result.success(target)
        } catch (ce: CancellationException) {
            tmp.delete()
            throw ce
        } catch (t: Throwable) {
            tmp.delete()
            Result.failure(t)
        }
    }

    private suspend fun streamAndHash(
        startUrl: String,
        expectedSize: Long,
        outFile: File,
        onProgress: (Float) -> Unit,
    ): String {
        var currentUrl = startUrl
        var redirects = 0
        while (true) {
            currentCoroutineContext().ensureActive()
            val url = URL(currentUrl)
            require(url.protocol.equals("https", ignoreCase = true)) { "HTTPS required" }
            require(isAllowedHost(url.host)) { "Disallowed host: ${url.host}" }

            val conn = (url.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "kolay-scan")
            }
            try {
                val code = conn.responseCode
                if (code in 301..308) {
                    val loc = conn.getHeaderField("Location")
                        ?: throw IOException("Redirect without Location")
                    if (++redirects > 5) throw IOException("Too many redirects")
                    currentUrl = URL(url, loc).toString()
                    continue
                }
                if (code != HttpURLConnection.HTTP_OK) {
                    throw IOException("HTTP $code")
                }
                val total = conn.contentLengthLong.takeIf { it > 0L } ?: expectedSize
                val md = MessageDigest.getInstance("SHA-256")
                var readTotal = 0L
                val buf = ByteArray(16_384)
                conn.inputStream.use { input ->
                    FileOutputStream(outFile).use { output ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val n = input.read(buf)
                            if (n < 0) break
                            md.update(buf, 0, n)
                            output.write(buf, 0, n)
                            readTotal += n
                            if (readTotal > MAX_MODEL_BYTES) {
                                throw IOException("Traineddata exceeds size limit")
                            }
                            if (total > 0L) {
                                onProgress((readTotal.toFloat() / total.toFloat()).coerceIn(0f, 0.99f))
                            }
                        }
                        output.flush()
                    }
                }
                return md.digest().joinToString("") { "%02x".format(Locale.ROOT, it) }
            } finally {
                conn.disconnect()
            }
        }
    }

    companion object {
        private const val MAX_MODEL_BYTES = 64L * 1024L * 1024L
        private val ALLOWED_HOSTS = setOf(
            "raw.githubusercontent.com",
            "github.com",
            "objects.githubusercontent.com",
            "release-assets.githubusercontent.com",
        )

        fun isAllowedHost(host: String?): Boolean {
            if (host.isNullOrBlank()) return false
            return host.lowercase(Locale.ROOT) in ALLOWED_HOSTS
        }

        fun verifySha256(actualHex: String, expectedHex: String): Boolean {
            val a = actualHex.trim().lowercase(Locale.ROOT)
            val e = expectedHex.trim().lowercase(Locale.ROOT)
            if (a.length != 64 || e.length != 64) return false
            var diff = 0
            for (i in 0 until 64) {
                diff = diff or (a[i].code xor e[i].code)
            }
            return diff == 0
        }

        fun sha256OfFile(file: File): String {
            val md = MessageDigest.getInstance("SHA-256")
            val buf = ByteArray(16_384)
            file.inputStream().use { input ->
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    md.update(buf, 0, n)
                }
            }
            return md.digest().joinToString("") { "%02x".format(Locale.ROOT, it) }
        }
    }
}
