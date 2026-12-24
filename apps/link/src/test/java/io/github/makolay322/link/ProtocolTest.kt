package io.github.makolay322.link

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** Vectors from docs/link/PROTOCOL.md section 8. */
class ProtocolTest {
    private val phone = Protocol.sha("phone-certificate".toByteArray())
    private val desktop = Protocol.sha("desktop-certificate".toByteArray())
    private val noncePhone = ByteArray(32) { it.toByte() }
    private val nonceDesktop = ByteArray(32) { (it + 32).toByte() }

    @Test fun vectors() {
        assertEquals(
            "4d4fa41bfee572e7cb02e41c0e3341e93f41daf1da908cb68097fd8a6a68a3ed",
            Protocol.hex(Protocol.commit(phone, desktop, noncePhone)),
        )
        assertEquals("592454", Protocol.code(phone, desktop, noncePhone, nonceDesktop))
    }

    @Test fun depthAndComments() {
        Protocol.checkDepth("""{"a":["[[[[[[","\"{{{{"]}""")
        assertThrows(Protocol.Failure::class.java) { Protocol.checkDepth("[".repeat(100_000)) }
        assertThrows(Protocol.Failure::class.java) { Protocol.checkDepth("""{/*"*/"a":1}""") }
    }

    @Test fun addresses() {
        assertEquals(Address("desk.example", DEFAULT_PORT), Address.parse(" desk.example "))
        assertEquals(Address("::1", 5), Address.parse("[::1]:5"))
        assertEquals(Address("fe80::1", DEFAULT_PORT), Address.parse("fe80::1"))
        assertEquals(null, Address.parse("host:99999"))
    }
}
