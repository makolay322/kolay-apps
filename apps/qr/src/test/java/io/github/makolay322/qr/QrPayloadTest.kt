package io.github.makolay322.qr

import io.github.makolay322.qr.domain.QrPayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QrPayloadTest {

    @Test
    fun `wifi payload escapes special characters and handles hidden flag`() {
        val out = QrPayload.wifi(
            ssid = "Cafe;Wi:Fi,1",
            password = """p\a"s;s:1""",
            security = QrPayload.WifiSecurity.WPA,
            hidden = true,
        )
        assertEquals("""WIFI:T:WPA;S:Cafe\;Wi\:Fi\,1;P:p\\a\"s\;s\:1;H:true;;""", out)
    }

    @Test
    fun `wifi open network uses nopass and omits password`() {
        val out = QrPayload.wifi(
            ssid = "GuestNet",
            password = "ignored",
            security = QrPayload.WifiSecurity.OPEN,
            hidden = false,
        )
        assertEquals("WIFI:T:nopass;S:GuestNet;;", out)
    }

    @Test
    fun `vcard builds valid 3_0 card and escapes delimiters`() {
        val out = QrPayload.vcard(
            name = "Ada Lovelace",
            phone = "+44 (0) 20-1234 5678",
            email = "ada@example.org",
            org = "Engines, Ltd; UK",
        )
        assertTrue(out.startsWith("BEGIN:VCARD\r\nVERSION:3.0\r\n"))
        assertTrue(out.contains("N:Lovelace;Ada;;;\r\n"))
        assertTrue(out.contains("FN:Ada Lovelace\r\n"))
        assertTrue(out.contains("ORG:Engines\\, Ltd\\; UK\r\n"))
        assertTrue(out.contains("TEL;TYPE=CELL:+4402012345678\r\n"))
        assertTrue(out.contains("EMAIL:ada@example.org\r\n"))
        assertTrue(out.endsWith("END:VCARD"))
    }

    @Test
    fun `vcard omits empty optional fields`() {
        val out = QrPayload.vcard(name = "Single", phone = "", email = " ", org = "")
        assertTrue(out.contains("N:;Single;;;\r\n"))
        assertFalse(out.contains("TEL"))
        assertFalse(out.contains("EMAIL"))
        assertFalse(out.contains("ORG"))
    }

    @Test
    fun onlyPlatformAcceptedNetworksAreSuggested() {
        assertTrue(QrPayload.canSuggestWifi(QrPayload.WifiSecurity.OPEN, ""))
        assertTrue(QrPayload.canSuggestWifi(QrPayload.WifiSecurity.WPA, "password1"))
        assertFalse(QrPayload.canSuggestWifi(QrPayload.WifiSecurity.WPA, "\u015fifre-123"))
        assertFalse(QrPayload.canSuggestWifi(QrPayload.WifiSecurity.WPA, "short"))
        assertFalse(QrPayload.canSuggestWifi(QrPayload.WifiSecurity.WEP, "password1"))
    }
}
