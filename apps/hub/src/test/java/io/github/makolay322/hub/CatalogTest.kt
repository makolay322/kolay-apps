package io.github.makolay322.hub

import io.github.makolay322.core.update.UpdateVerifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64

class CatalogTest {
    private val goodKey: String = run {
        val kp = KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()
        Base64.getEncoder().encodeToString(kp.public.encoded)
    }

    private fun app(
        id: String = "qr",
        pkg: String = "io.github.makolay322.qr",
        repo: String = "makolay322/kolay-apps",
        manifest: String = "https://github.com/makolay322/kolay-apps/releases/download/qr-latest/manifest.json",
        key: String = goodKey,
        code: Long = 2,
    ) = """{"id":"$id","name":"QR","package":"$pkg","repo":"$repo","description":"d","versionName":"1.0.1","versionCode":$code,"manifestUrl":"$manifest","pubkey":"$key","extra":1}"""

    private fun catalog(vararg apps: String, schema: Int = 1) = """{"schema":$schema,"generatedAt":"x","apps":[${apps.joinToString(",")}]}"""

    @Test
    fun parsesValidEntriesAndIgnoresUnknownFields() {
        val parsed = Catalog.parse(catalog(app(), app(id = "scan", pkg = "io.github.makolay322.scan")))
        assertEquals(2, parsed.apps.size)
        assertEquals(0, parsed.skipped)
        assertEquals("https://github.com/makolay322/kolay-apps", parsed.apps[0].repoBase)
    }

    @Test
    fun dropsInvalidEntries() {
        val parsed = Catalog.parse(
            catalog(
                app(),
                app(id = "a", pkg = "not a package"),
                app(id = "b", pkg = "io.x.b", manifest = "https://evil.example/manifest.json"),
                app(id = "c", pkg = "io.x.c", manifest = "https://github.com/other/repo/releases/latest/download/manifest.json"),
                app(id = "d", pkg = "io.x.d", key = "AAAA"),
                app(id = "e", pkg = "io.x.e", code = 0),
                app(id = "f", pkg = "io.x.f", repo = "bad repo"),
            ),
        )
        assertEquals(listOf("qr"), parsed.apps.map { it.id })
        assertEquals(6, parsed.skipped)
    }

    @Test
    fun dropsDuplicatePackages() {
        assertEquals(1, Catalog.parse(catalog(app(), app(id = "qr2"))).apps.size)
    }

    @Test
    fun rejectsWrongSchemaAndGarbage() {
        assertThrows(IllegalArgumentException::class.java) { Catalog.parse(catalog(app(), schema = 2)) }
        assertThrows(Exception::class.java) { Catalog.parse("not json") }
    }

    @Test
    fun versionComparison() {
        assertEquals(AppStatus.NOT_INSTALLED, Catalog.status(null, 5))
        assertEquals(AppStatus.UP_TO_DATE, Catalog.status(5, 5))
        assertEquals(AppStatus.UP_TO_DATE, Catalog.status(6, 5))
        assertEquals(AppStatus.UPDATE_AVAILABLE, Catalog.status(4, 5))
    }

    @Test
    fun calendarVersionNamesAreComparedByVersionCodeOnly() {
        // 2026.12 switch: versionName becomes YYYY.MM.NN, versionCode keeps counting up (1.0.2/vc3 -> 2026.12.01/vc4).
        val kp = KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()
        val pub = Base64.getEncoder().encodeToString(kp.public.encoded)
        val entry = """{"id":"qr","name":"Kolay QR","package":"io.github.makolay322.qr","repo":"makolay322/kolay-apps","versionName":"2026.12.01","versionCode":4,"manifestUrl":"https://github.com/makolay322/kolay-apps/releases/download/qr-latest/manifest.json","pubkey":"$pub"}"""
        val qr = Catalog.parse(catalog(entry)).apps.single()
        assertEquals("2026.12.01", qr.versionName)
        assertEquals(AppStatus.UPDATE_AVAILABLE, Catalog.status(3, qr.versionCode)) // installed 1.0.2
        assertEquals(AppStatus.UP_TO_DATE, Catalog.status(4, qr.versionCode))
        // A smaller-looking name with a lower code is never offered over a newer install.
        assertEquals(AppStatus.UP_TO_DATE, Catalog.status(5, 4))

        val apk = File.createTempFile("kolay-qr", ".apk").apply { writeBytes(ByteArray(4096) { (it * 7).toByte() }); deleteOnExit() }
        val sig = Signature.getInstance("SHA256withECDSA").apply { initSign(kp.private); update(apk.readBytes()) }.sign()
        val prefix = io.github.makolay322.core.update.RemoteInstaller.allowedPrefix(qr.repoBase)
        val raw = """{"versionCode":4,"versionName":"2026.12.01","size":${apk.length()},"sha256":"${UpdateVerifier.sha256(apk)}",""" +
            """"signature":"${Base64.getEncoder().encodeToString(sig)}","url":"${prefix}qr-v2026.12.01/Kolay-QR.apk"}"""
        val mf = UpdateVerifier.parseAndValidateManifest(raw, prefix)
        assertEquals(4L, mf.versionCode)
        assertTrue(UpdateVerifier.isUpdateNewer(mf.versionCode, 3))
        assertFalse(UpdateVerifier.isUpdateNewer(mf.versionCode, 4))
        assertTrue(UpdateVerifier.verifySignature(apk, UpdateVerifier.decodeBase64(mf.signature), listOf(qr.pubkey)))
    }

    @Test
    fun manifestSignatureAndDigestVerification() {
        val kp = KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()
        val pub = Base64.getEncoder().encodeToString(kp.public.encoded)
        val apk = File.createTempFile("hub", ".apk").apply { writeBytes(ByteArray(2048) { it.toByte() }); deleteOnExit() }
        val sig = Signature.getInstance("SHA256withECDSA").apply {
            initSign(kp.private); update(apk.readBytes())
        }.sign()
        assertTrue(UpdateVerifier.verifySignature(apk, sig, listOf(pub)))
        // Wrong pinned key must fail.
        assertFalse(UpdateVerifier.verifySignature(apk, sig, listOf(goodKey)))
        // Tampered file must fail.
        apk.appendBytes(byteArrayOf(1))
        assertFalse(UpdateVerifier.verifySignature(apk, sig, listOf(pub)))
        assertEquals(64, UpdateVerifier.sha256(apk).length)
    }

    @Test
    fun manifestMustPointInsideTheRepoReleases() {
        val prefix = io.github.makolay322.core.update.RemoteInstaller.allowedPrefix("https://github.com/makolay322/kolay-apps")
        val sha = "a".repeat(64)
        fun mf(url: String) = """{"versionCode":2,"versionName":"1.0.1","size":100,"sha256":"$sha","signature":"AAAA","url":"$url"}"""
        UpdateVerifier.parseAndValidateManifest(mf("${prefix}qr-v1.0.1/Kolay-QR.apk"), prefix)
        assertThrows(SecurityException::class.java) {
            UpdateVerifier.parseAndValidateManifest(mf("https://github.com/other/repo/releases/download/x/a.apk"), prefix)
        }
        assertNull(null)
    }

    @Test
    fun iconFieldIsOptionalAndOnlyRawGithubUrlsAreUsed() {
        val withIcon = app().replace("\"extra\":1", "\"icon\":\"https://raw.githubusercontent.com/makolay322/makolay322/main/assets/icons/qr.png\"")
        val evil = app().replace("\"extra\":1", "\"icon\":\"https://example.com/x.png\"")
        val parsed = Catalog.parse(catalog(withIcon, evil.replace("\"qr\"", "\"scan\"").replace("qr\"", "scan\"")))
        assertEquals("https://raw.githubusercontent.com/makolay322/makolay322/main/assets/icons/qr.png", parsed.apps[0].iconUrl)
        assertNull(Catalog.parse(catalog(app())).apps[0].iconUrl)
        assertNull(CatalogApp("a", "A", "a.b", "o/r", "", "1", 1, "https://github.com/o/r/releases/x", "k", 1, "https://example.com/x.png").iconUrl)
    }

    @Test
    fun autoUpdateChecksAtMostEverySixHours() {
        val h = 60L * 60 * 1000
        assertTrue(AutoUpdatePolicy.due(10 * h, 0))
        assertFalse(AutoUpdatePolicy.due(10 * h, 5 * h))
        assertTrue(AutoUpdatePolicy.due(11 * h, 5 * h))
        assertTrue(AutoUpdatePolicy.due(1 * h, 5 * h)) // clock moved backwards
    }
}
