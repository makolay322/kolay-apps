package io.github.makolay322.toolbox.updater

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VerTest {
    @Test fun cleanPrefersDottedNumber() {
        assertEquals("11.2.0", Ver.clean("V 11.2.0 (Premium)"))
        assertEquals("2024.12.1", Ver.clean("Version: 2024.12.1-beta"))
        assertEquals("7", Ver.clean("build 7"))
        assertEquals("", Ver.clean("no digits"))
        assertEquals("", Ver.clean(null))
    }

    @Test fun fromTitleTakesLastDottedNumber() {
        assertEquals("13.1.1", Ver.fromTitle("Telegram 13.1.1"))
        assertEquals("5.0.2", Ver.fromTitle("App 2 for Android 5.0.2"))
        assertEquals("9", Ver.fromTitle("Game 9"))
    }

    @Test fun compareIsNumericPerPart() {
        assertTrue(Ver.compare("1.10", "1.9") > 0)
        assertTrue(Ver.compare("2.0", "10.0") < 0)
        assertEquals(0, Ver.compare("1.2", "1.2.0"))
        assertEquals(0, Ver.compare("v1.2.0", "1.2"))
        assertTrue(Ver.compare("1.2.1", "1.2") > 0)
        assertTrue(Ver.compare("", "1.0") < 0)
    }

    @Test fun detectsTestBuilds() {
        assertTrue(Ver.isPre("Foo 3.1 beta 2"))
        assertTrue(Ver.isPre("Foo Nightly 12"))
        assertFalse(Ver.isPre("Foo 3.1"))
        assertFalse(Ver.isPre("Alphabet 1.0"))
        assertFalse(Ver.isPre(null))
    }
}
