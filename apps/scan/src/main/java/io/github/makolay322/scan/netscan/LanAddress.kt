package io.github.makolay322.scan.netscan

import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress

/**
 * Restricts network scanner traffic strictly to private LAN / link-local addresses:
 * IPv4 10/8, 172.16/12, 192.168/16, 169.254/16; IPv6 fc00::/7 and fe80::/10.
 * IPv4-mapped IPv6 addresses are judged by their IPv4 part.
 * Loopback, CGNAT (100.64/10), multicast, and all public addresses are rejected.
 */
object LanAddress {
    class NotLanException : IOException("Address is not on the local network")

    fun isLan(addr: InetAddress): Boolean {
        var b = addr.address
        if (b.size == 16 && isIpv4Mapped(b)) {
            b = byteArrayOf(b[12], b[13], b[14], b[15])
        }
        val x = b[0].toInt() and 0xFF
        val y = b[1].toInt() and 0xFF
        if (b.size == 4) {
            return x == 10 ||
                (x == 172 && y in 16..31) ||
                (x == 192 && y == 168) ||
                (x == 169 && y == 254)
        }
        return (x and 0xFE) == 0xFC || (x == 0xFE && (y and 0xC0) == 0x80)
    }

    private fun isIpv4Mapped(b: ByteArray): Boolean {
        for (i in 0 until 10) if (b[i] != 0.toByte()) return false
        return b[10] == 0xFF.toByte() && b[11] == 0xFF.toByte()
    }

    @Throws(IOException::class)
    fun resolve(host: String, allowed: (InetAddress) -> Boolean = ::isLan): InetAddress {
        val all = InetAddress.getAllByName(host)
        var v6: InetAddress? = null
        for (a in all) {
            if (!allowed(a)) continue
            if (a is Inet4Address) return a
            if (v6 == null) v6 = a
        }
        return v6 ?: throw NotLanException()
    }
}
