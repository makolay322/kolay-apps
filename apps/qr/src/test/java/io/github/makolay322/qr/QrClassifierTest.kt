package io.github.makolay322.qr

import io.github.makolay322.qr.domain.QrClassifier
import io.github.makolay322.qr.domain.QrContent
import io.github.makolay322.qr.domain.QrPayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QrClassifierTest {

    @Test
    fun `classifies standard https link`() {
        val res = QrClassifier.classify("https://example.org/docs?a=1")
        assertTrue(res is QrContent.WebLink)
        val link = res as QrContent.WebLink
        assertEquals("example.org", link.host)
        assertEquals("https://example.org/docs?a=1", link.url)
    }

    @Test
    fun `classifies play store url and market uri as AppLink with package`() {
        val play = QrClassifier.classify("https://play.google.com/store/apps/details?id=org.example.app&hl=en")
        assertTrue(play is QrContent.AppLink)
        play as QrContent.AppLink
        assertEquals("org.example.app", play.packageName)
        assertTrue(play.isPlayStoreLink)

        val market = QrClassifier.classify("market://details?id=org.example.app")
        assertTrue(market is QrContent.AppLink)
        market as QrContent.AppLink
        assertEquals("org.example.app", market.packageName)
        assertTrue(market.isPlayStoreLink)
    }

    @Test
    fun `blocks dangerous schemes directly and with leading control chars`() {
        val cases = listOf(
            "file:///etc/passwd" to "file",
            "content://com.android.contacts/data/1" to "content",
            "javascript:alert(1)" to "javascript",
            "DATA:text/html,<script>alert(1)</script>" to "data",
            "\u0007javascript:evil()" to "javascript",
        )
        for ((input, expectedScheme) in cases) {
            val res = QrClassifier.classify(input)
            assertTrue("Expected BlockedLink for $input, got $res", res is QrContent.BlockedLink)
            assertEquals(expectedScheme, (res as QrContent.BlockedLink).scheme)
        }
    }

    @Test
    fun `sanitizes intent uri by stripping component selector and flags`() {
        val malicious = "intent://scan/#Intent;" +
            "scheme=myapp;" +
            "package=com.example.shop;" +
            "component=com.example.shop/.SecretActivity;" +
            "launchFlags=0x10000000;" +
            "action=android.intent.action.DELETE;" +
            "SEL;component=com.evil/.Hijack;end;" +
            "S.browser_fallback_url=https%3A%2F%2Fexample.org%2Fshop;" +
            "end"
        val res = QrClassifier.classify(malicious)
        assertTrue(res is QrContent.AppLink)
        res as QrContent.AppLink
        assertEquals("myapp://scan/", res.destinationUri)
        assertEquals("com.example.shop", res.packageName)
        assertEquals("https://example.org/shop", res.browserFallbackUrl)
        assertTrue(res.isSanitizedIntent)
    }

    @Test
    fun `blocks intent uri with dangerous inner scheme or dangerous fallback`() {
        val badInner = "intent:///etc/hosts#Intent;scheme=file;package=com.example.app;end"
        assertTrue(QrClassifier.classify(badInner) is QrContent.BlockedLink)

        val badFallback = "intent://open#Intent;scheme=https;S.browser_fallback_url=javascript%3Aalert(1);end"
        assertTrue(QrClassifier.classify(badFallback) is QrContent.BlockedLink)
    }

    @Test
    fun `classifies custom scheme as AppLink`() {
        val res = QrClassifier.classify("spotify://track/12345")
        assertTrue(res is QrContent.AppLink)
        res as QrContent.AppLink
        assertEquals("spotify://track/12345", res.destinationUri)
        assertNull(res.packageName)
    }

    @Test
    fun `round-trips wifi and vcard classification`() {
        val wifiRaw = QrPayload.wifi("Studio;5G", "sec:ret", QrPayload.WifiSecurity.WPA, true)
        val wifi = QrClassifier.classify(wifiRaw) as QrContent.Wifi
        assertEquals("Studio;5G", wifi.ssid)
        assertEquals("sec:ret", wifi.password)
        assertEquals(QrPayload.WifiSecurity.WPA, wifi.security)
        assertTrue(wifi.hidden)

        val cardRaw = QrPayload.vcard("Ali Veli", "+90 555 111 2233", "ali@example.org", "Studio")
        val contact = QrClassifier.classify(cardRaw) as QrContent.Contact
        assertEquals("Ali Veli", contact.name)
        assertEquals("+905551112233", contact.phone)
        assertEquals("ali@example.org", contact.email)
        assertEquals("Studio", contact.org)
    }

    @Test
    fun `classifies tel mailto and plain text`() {
        val phone = QrClassifier.classify("tel:+491234567") as QrContent.Phone
        assertEquals("+491234567", phone.number)

        val email = QrClassifier.classify("mailto:info@example.org?subject=Hello") as QrContent.Email
        assertEquals("info@example.org", email.address)
        assertEquals("Hello", email.subject)

        val plain = QrClassifier.classify("Just a plain note")
        assertTrue(plain is QrContent.PlainText)
    }

    @Test
    fun shownHostIsTheOneABrowserOpens() {
        fun host(url: String) = (QrClassifier.classify(url) as QrContent.WebLink).host
        assertEquals("evil.example", host("https://evil.example\\@bank.example/login"))
        assertEquals("evil.example", host("https://a@bank.example@evil.example/"))
        assertEquals("[::1]", host("http://[::1]:8080/"))
    }
}
