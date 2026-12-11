package io.github.makolay322.scan.netscan

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.security.GeneralSecurityException
import java.util.Locale
import javax.net.ssl.SSLSocket

/**
 * Minimal HTTP/1.1 client over raw sockets (plain or TLS with per-scanner TOFU).
 * Keeps Android's `usesCleartextTraffic=false` intact for the rest of the app while allowing
 * strictly LAN-verified plain HTTP fallback for legacy scanners without HTTPS.
 */
class ScannerHttpClient(private val tofu: TofuTrustManager?) {
    data class Endpoint(
        val addr: InetAddress,
        val port: Int,
        val tls: Boolean,
        val host: String,
    ) {
        fun hostHeader(): String {
            val h = if (':' in host) {
                val z = host.indexOf('%')
                "[${if (z >= 0) host.substring(0, z) else host}]"
            } else {
                host
            }
            val defaultPort = if (tls) 443 else 80
            return if (port == defaultPort) h else "$h:$port"
        }
    }

    data class Response(
        val code: Int,
        val headers: Map<String, String>,
        val body: ByteArray?,
    ) {
        fun header(name: String): String? = headers[name.lowercase(Locale.ROOT)]
    }

    fun interface Sink {
        @Throws(IOException::class)
        fun open(code: Int, contentType: String?): OutputStream?
    }

    class AbortedException : IOException("Cancelled")

    @Volatile private var active: Socket? = null
    @Volatile private var aborted: Boolean = false

    fun isAborted(): Boolean = aborted
    fun reset() { aborted = false }

    fun abort() {
        aborted = true
        runCatching { active?.close() }
    }

    @Throws(IOException::class)
    fun exchange(
        endpoint: Endpoint,
        method: String,
        path: String,
        contentType: String?,
        body: ByteArray?,
        readMs: Int,
        sink: Sink?,
        maxBytes: Long,
    ): Response {
        if (aborted) throw AbortedException()
        val raw = Socket()
        active = raw
        var sock: Socket = raw
        try {
            if (aborted) throw AbortedException()
            raw.connect(InetSocketAddress(endpoint.addr, endpoint.port), CONNECT_MS)
            raw.soTimeout = readMs
            if (endpoint.tls) {
                val tm = tofu ?: throw IOException("No TLS trust manager")
                val ss = try {
                    tm.socketFactory().createSocket(
                        raw,
                        if (endpoint.addr is Inet6Address) endpoint.addr.hostAddress else endpoint.host,
                        endpoint.port,
                        true,
                    ) as SSLSocket
                } catch (e: GeneralSecurityException) {
                    throw IOException(e)
                }
                active = ss
                sock = ss
                if (aborted) throw AbortedException()
                ss.startHandshake()
            }
            val hdr = StringBuilder(256)
                .append(method).append(' ').append(path).append(" HTTP/1.1\r\n")
                .append("Host: ").append(endpoint.hostHeader()).append("\r\n")
                .append("User-Agent: KolayScan\r\nAccept: */*\r\nConnection: close\r\n")
            if (body != null) {
                hdr.append("Content-Type: ").append(contentType ?: "application/octet-stream").append("\r\n")
                    .append("Content-Length: ").append(body.size).append("\r\n")
            }
            hdr.append("\r\n")
            val out = BufferedOutputStream(sock.getOutputStream(), 8192)
            out.write(hdr.toString().toByteArray(StandardCharsets.ISO_8859_1))
            if (body != null) out.write(body)
            out.flush()
            return readResponse(BufferedInputStream(sock.getInputStream(), 65536), method, sink, maxBytes)
        } catch (e: IOException) {
            if (aborted && e !is AbortedException) throw AbortedException()
            throw e
        } finally {
            runCatching { sock.close() }
            if (sock !== raw) runCatching { raw.close() }
            active = null
        }
    }

    companion object {
        const val CONNECT_MS = 5_000
        const val SMALL_LIMIT = 1L shl 20
        private const val MAX_LINE = 8192
        private const val MAX_HEADERS = 100

        @Throws(IOException::class)
        internal fun readResponse(
            input: InputStream,
            method: String,
            sink: Sink?,
            maxBytes: Long,
        ): Response {
            var code: Int
            var headers: Map<String, String>
            do {
                val status = readLine(input) ?: throw EOFException("No response")
                val parts = status.split(" ", limit = 3)
                if (parts.size < 2 || !parts[0].startsWith("HTTP/")) throw IOException("Malformed status line")
                code = parts[1].trim().toIntOrNull() ?: throw IOException("Malformed status code")
                headers = readHeaders(input)
            } while (code in 100..199)

            if (method == "HEAD" || code == 204 || code == 304) {
                return Response(code, headers, ByteArray(0))
            }
            val sinkOut = sink?.open(code, headers["content-type"])
            val mem = if (sinkOut == null) ByteArrayOutputStream() else null
            val dst = sinkOut ?: mem!!
            val limit = if (sinkOut == null) minOf(maxBytes, SMALL_LIMIT) else maxBytes
            val te = headers["transfer-encoding"]
            val cl = headers["content-length"]
            when {
                te != null && te.lowercase(Locale.ROOT).contains("chunked") -> dechunk(input, dst, limit)
                cl != null -> {
                    val len = cl.trim().toLongOrNull() ?: throw IOException("Bad Content-Length")
                    if (len < 0L || len > limit) throw IOException("Response exceeds size limit")
                    copyBytes(input, dst, len, exact = true)
                }
                else -> copyBytes(input, dst, limit, exact = false)
            }
            dst.flush()
            return Response(code, headers, mem?.toByteArray())
        }

        private fun readHeaders(input: InputStream): Map<String, String> {
            val map = LinkedHashMap<String, String>()
            var count = 0
            while (true) {
                val line = readLine(input) ?: throw EOFException("Headers truncated")
                if (line.isEmpty()) return map
                if (++count > MAX_HEADERS) throw IOException("Too many headers")
                val colon = line.indexOf(':')
                if (colon <= 0) continue
                val k = line.substring(0, colon).trim().lowercase(Locale.ROOT)
                val v = line.substring(colon + 1).trim()
                map[k] = map[k]?.let { "$it, $v" } ?: v
            }
        }

        private fun readLine(input: InputStream): String? {
            val sb = StringBuilder()
            var ch: Int
            while (input.read().also { ch = it } >= 0) {
                if (ch == '\n'.code) break
                if (sb.length >= MAX_LINE) throw IOException("Header line too long")
                sb.append(ch.toChar())
            }
            if (ch < 0 && sb.isEmpty()) return null
            if (sb.isNotEmpty() && sb[sb.length - 1] == '\r') sb.setLength(sb.length - 1)
            return sb.toString()
        }

        private fun dechunk(input: InputStream, out: OutputStream, limit: Long) {
            var total = 0L
            while (true) {
                val line = readLine(input) ?: throw EOFException("Chunk truncated")
                val semi = line.indexOf(';')
                val hex = (if (semi >= 0) line.substring(0, semi) else line).trim()
                val n = hex.toLongOrNull(16) ?: throw IOException("Bad chunk size")
                if (n < 0L) throw IOException("Bad chunk size")
                if (n == 0L) {
                    while (true) {
                        val t = readLine(input) ?: break
                        if (t.isEmpty()) break
                    }
                    return
                }
                total += n
                if (total > limit) throw IOException("Chunked body exceeds size limit")
                copyBytes(input, out, n, exact = true)
                val end = readLine(input)
                if (end == null || end.isNotEmpty()) throw IOException("Bad chunk delimiter")
            }
        }

        private fun copyBytes(input: InputStream, out: OutputStream, n: Long, exact: Boolean) {
            val buf = ByteArray(65536)
            var left = n
            while (true) {
                val want = if (exact) minOf(buf.size.toLong(), left).toInt() else buf.size
                if (exact && want == 0) return
                val r = input.read(buf, 0, want)
                if (r < 0) {
                    if (exact) throw EOFException("Body truncated")
                    return
                }
                if (!exact && r > left) throw IOException("Body exceeds size limit")
                out.write(buf, 0, r)
                left -= r
            }
        }
    }
}
