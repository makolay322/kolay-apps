package io.github.makolay322.scan.netscan

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.URI
import java.nio.charset.StandardCharsets

/**
 * eSCL network scanner client:
 * - Connects only to private LAN addresses ([LanAddress.isLan]).
 * - Tries HTTPS first with per-device TOFU certificate pinning.
 * - Falls back to plain HTTP ONLY when no certificate has been pinned for this scanner yet.
 * - A pinned scanner is never silently downgraded to HTTP.
 */
class EsclClient(
    val device: ScannerDevice,
    private val pins: PinStore,
    private val allowed: (InetAddress) -> Boolean = LanAddress::isLan,
) {
    interface PinStore {
        fun get(key: String): String?
        fun put(key: String, fingerprint: String)
        fun clear(key: String)
    }

    interface PageSink {
        @Throws(IOException::class)
        fun createFile(): File

        @Throws(IOException::class)
        fun onDocument(file: File, contentType: String?)
    }

    class TrustProblemException(
        val mismatch: Boolean,
        val seenFingerprint: String? = null,
    ) : IOException(if (mismatch) "Scanner certificate changed" else "HTTPS unavailable for pinned scanner")

    class ScannerBusyException : IOException("Scanner is busy")

    private val tofu = TofuTrustManager(null)
    private val http = ScannerHttpClient(tofu)
    private var endpoint: ScannerHttpClient.Endpoint? = null

    @Volatile var firstPin: String? = null
        private set

    fun isSecure(): Boolean = endpoint?.tls == true

    fun cancel() = http.abort()

    @Throws(IOException::class)
    fun connect(): EsclProtocol.Capabilities {
        http.reset()
        val addr = LanAddress.resolve(device.host, allowed)
        val pin = pins.get(device.key)
        tofu.pinned = pin
        val attempts = mutableListOf(
            ScannerHttpClient.Endpoint(addr, if (device.httpsPort > 0) device.httpsPort else 443, true, device.host),
        )
        if (pin == null) {
            attempts.add(
                ScannerHttpClient.Endpoint(addr, if (device.httpPort > 0) device.httpPort else 80, false, device.host),
            )
        }
        var lastErr: IOException? = null
        for (ep in attempts) {
            tofu.seen = null
            tofu.mismatch = false
            try {
                val resp = http.exchange(
                    ep,
                    "GET",
                    "${device.root()}/ScannerCapabilities",
                    null,
                    null,
                    READ_MS,
                    null,
                    ScannerHttpClient.SMALL_LIMIT,
                )
                if (resp.code != 200) throw IOException("Scanner HTTP ${resp.code}")
                val caps = EsclProtocol.parseCapabilities(resp.body ?: ByteArray(0))
                endpoint = ep
                val seen = tofu.seen
                if (ep.tls && pin == null && seen != null) {
                    pins.put(device.key, seen)
                    tofu.pinned = seen
                    firstPin = seen
                }
                return caps
            } catch (a: ScannerHttpClient.AbortedException) {
                throw a
            } catch (io: IOException) {
                if (tofu.mismatch) throw TrustProblemException(mismatch = true, seenFingerprint = tofu.seen)
                lastErr = io
            }
        }
        if (pin != null) throw TrustProblemException(mismatch = false)
        throw lastErr ?: IOException("Unable to connect to scanner")
    }

    @Throws(IOException::class)
    fun status(): EsclProtocol.Status {
        val resp = call(http, "GET", "${device.root()}/ScannerStatus", null, READ_MS, null, ScannerHttpClient.SMALL_LIMIT)
        if (resp.code != 200) throw IOException("Status HTTP ${resp.code}")
        return EsclProtocol.parseStatus(resp.body ?: ByteArray(0))
    }

    @Throws(IOException::class)
    fun scan(settingsXml: String, feeder: Boolean, sink: PageSink): Int {
        http.reset()
        val jobPath = startJob(settingsXml)
        return try {
            val count = fetchPages(jobPath, feeder, sink)
            if (!feeder) closePlaten(jobPath)
            count
        } finally {
            runCatching {
                call(ScannerHttpClient(tofu), "DELETE", jobPath, null, DELETE_MS, null, ScannerHttpClient.SMALL_LIMIT)
            }
        }
    }

    @Throws(IOException::class)
    private fun startJob(xml: String): String {
        val body = xml.toByteArray(StandardCharsets.UTF_8)
        var attempt = 0
        while (true) {
            val resp = call(http, "POST", "${device.root()}/ScanJobs", body, POST_MS, null, ScannerHttpClient.SMALL_LIMIT)
            if (resp.code in 200..299) {
                val loc = resp.header("location")
                if (loc.isNullOrBlank()) throw IOException("Missing Location header")
                return sanitizeJobPath("${device.root()}/ScanJobs", loc)
            }
            if (resp.code == 503 && attempt++ < POST_RETRIES) {
                pause(1000L)
                continue
            }
            if (resp.code == 409 || resp.code == 503) throw ScannerBusyException()
            throw IOException("Scan job rejected (HTTP ${resp.code})")
        }
    }

    @Throws(IOException::class)
    private fun fetchPages(jobPath: String, feeder: Boolean, sink: PageSink): Int {
        var count = 0
        var waits = 0
        var timeouts = 0
        while (true) {
            if (http.isAborted()) throw ScannerHttpClient.AbortedException()
            val file = sink.createFile()
            var outStream: OutputStream? = null
            val resp = try {
                call(
                    http,
                    "GET",
                    "$jobPath/NextDocument",
                    null,
                    DOC_MS,
                    ScannerHttpClient.Sink { code, _ ->
                        if (code == 200) FileOutputStream(file).also { outStream = it } else null
                    },
                    MAX_DOC_BYTES,
                )
            } catch (_: SocketTimeoutException) {
                file.delete()
                if (++timeouts > MAX_TIMEOUTS) throw IOException("Scanner timed out")
                continue
            } catch (io: IOException) {
                file.delete()
                throw io
            } finally {
                runCatching { outStream?.close() }
            }
            if (resp.code == 200) {
                sink.onDocument(file, resp.header("content-type"))
                count++
                waits = 0
                timeouts = 0
                if (!feeder) return count
                continue
            }
            file.delete()
            if (resp.code == 404 || resp.code == 410) return count
            if (resp.code == 503 && ++waits <= MAX_WAITS) {
                pause(1000L)
                continue
            }
            if (resp.code == 409 || resp.code == 503) throw ScannerBusyException()
            throw IOException("Document fetch failed (HTTP ${resp.code})")
        }
    }

    private fun closePlaten(jobPath: String) {
        if (http.isAborted()) return
        runCatching {
            call(http, "GET", "$jobPath/NextDocument", null, CLOSE_MS, null, ScannerHttpClient.SMALL_LIMIT)
        }
    }

    @Throws(IOException::class)
    private fun call(
        client: ScannerHttpClient,
        method: String,
        path: String,
        body: ByteArray?,
        readMs: Int,
        sink: ScannerHttpClient.Sink?,
        maxBytes: Long,
    ): ScannerHttpClient.Response {
        val ep = endpoint ?: throw IOException("Not connected")
        return try {
            client.exchange(ep, method, path, "text/xml", body, readMs, sink, maxBytes)
        } catch (io: IOException) {
            if (tofu.mismatch) throw TrustProblemException(mismatch = true, seenFingerprint = tofu.seen)
            throw io
        }
    }

    @Throws(IOException::class)
    private fun pause(ms: Long) {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) {
            if (http.isAborted()) throw ScannerHttpClient.AbortedException()
            try {
                Thread.sleep(100L)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                throw ScannerHttpClient.AbortedException()
            }
        }
    }

    companion object {
        private const val READ_MS = 15_000
        private const val POST_MS = 30_000
        private const val DOC_MS = 60_000
        private const val DELETE_MS = 5_000
        private const val CLOSE_MS = 5_000
        private const val MAX_DOC_BYTES = 300L shl 20
        private const val MAX_WAITS = 60
        private const val MAX_TIMEOUTS = 2
        private const val POST_RETRIES = 5
        private val PATH_REGEX = Regex("[A-Za-z0-9._~%!$&'()*+,;=:@/-]+")

        @Throws(IOException::class)
        fun sanitizeJobPath(requestPath: String, location: String): String {
            var p = try {
                URI.create("http://scanner$requestPath").resolve(location.trim()).rawPath
            } catch (e: IllegalArgumentException) {
                throw IOException("Invalid Location header", e)
            } ?: throw IOException("Invalid Location header")
            while (p.endsWith("/")) p = p.dropLast(1)
            if (p.isEmpty() || !p.startsWith("/") || !PATH_REGEX.matches(p)) {
                throw IOException("Invalid Location path")
            }
            return p
        }
    }
}
