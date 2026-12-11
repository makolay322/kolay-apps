package io.github.makolay322.scan.netscan

import java.net.URI
import java.util.Locale

data class ScannerDevice(
    val key: String,
    val name: String,
    val host: String,
    val httpPort: Int = 0,
    val httpsPort: Int = 0,
    val rs: String = "eSCL",
    val manual: Boolean = false,
) {
    fun root(): String = if (rs.isEmpty()) "" else "/$rs"

    fun spec(): String = formatSpec(host, httpPort, rs)

    companion object {
        private val RS_REGEX = Regex("[A-Za-z0-9._~/-]{0,64}")
        private val HOST_REGEX = Regex("[A-Za-z0-9.:%_-]+")

        fun cleanRs(raw: String?): String {
            if (raw == null) return "eSCL"
            val s = raw.trim().trim('/')
            return if (RS_REGEX.matches(s)) s else "eSCL"
        }

        fun parseManual(input: String?): ScannerDevice? {
            var s = input?.trim().orEmpty()
            if (s.isEmpty() || s.length > 200) return null
            val low = s.lowercase(Locale.ROOT)
            if (low.startsWith("http://")) s = s.substring(7)
            else if (low.startsWith("https://")) s = s.substring(8)
            val uri = try {
                URI("http://$s")
            } catch (_: Exception) {
                return null
            }
            var h = uri.host ?: return null
            if (h.isEmpty() || uri.rawQuery != null || uri.rawFragment != null || uri.rawUserInfo != null) return null
            if (h.startsWith("[") && h.endsWith("]")) h = h.substring(1, h.length - 1)
            if (!HOST_REGEX.matches(h)) return null
            val port = uri.port
            if (port == 0 || port > 65535) return null
            val path = uri.rawPath?.trim('/').orEmpty()
            val rs = if (path.isEmpty()) "eSCL" else cleanRs(path)
            val spec = formatSpec(h, port, rs)
            val p = if (port > 0) port else 0
            return ScannerDevice(
                key = "host:${spec.lowercase(Locale.ROOT)}",
                name = h,
                host = h,
                httpPort = p,
                httpsPort = p,
                rs = rs,
                manual = true,
            )
        }

        private fun formatSpec(host: String, port: Int, rs: String): String {
            val h = if (':' in host) "[$host]" else host
            val p = if (port > 0) ":$port" else ""
            val r = if (rs == "eSCL") "" else "/$rs"
            return "$h$p$r"
        }
    }
}
