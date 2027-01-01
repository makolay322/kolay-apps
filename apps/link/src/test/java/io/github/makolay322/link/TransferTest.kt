package io.github.makolay322.link

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayOutputStream

class TransferTest {
    @Test fun metadata() {
        for (name in listOf("", ".", "..", ".x", " x", "x.", "x ", "/abs", "a/b", "a\\b",
            "x:y", "a\u0000", "a\u202Eb", "\uD800", "ü".repeat(91))) {
            assertThrows(Protocol.Failure::class.java) { Files.validate(name, 0) }
        }
        for (size in listOf(null, "4", 1.0, -1, Files.LIMIT + 1, Long.MAX_VALUE)) {
            assertThrows(Protocol.Failure::class.java) { Files.validate("a", size) }
        }
        assertEquals(Files.LIMIT, Files.validate("ü".repeat(90), Files.LIMIT))
        assertEquals(0, Files.validate("a.txt", 0))
    }

    @Test fun exactLength() {
        val out = ByteArrayOutputStream()
        val input = "data!".byteInputStream()
        Files.copy(input, out, 4, false)
        assertEquals("data", out.toString())
        assertEquals('!'.code, input.read())
        for (size in listOf(0, 3, 5)) {
            assertThrows(Protocol.Failure::class.java) { Files.copy("data".byteInputStream(), out, size, true) }
        }
    }

    @Test fun notificationFilter() {
        assertEquals(true, Notifications.eligible(false, 3, 0))
        assertEquals(false, Notifications.eligible(true, 4, 0))
        assertEquals(false, Notifications.eligible(false, 2, 0))
        assertEquals(false, Notifications.eligible(false, 3, android.app.Notification.FLAG_GROUP_SUMMARY))
    }
}
