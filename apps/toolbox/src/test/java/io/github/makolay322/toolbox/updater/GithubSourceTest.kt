package io.github.makolay322.toolbox.updater

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GithubSourceTest {
    private val good = "https://github.com/makolay322/kolay-apps/releases/download/files-latest/manifest.json"

    private fun catalog(vararg rows: String) = """{"schema":1,"apps":[${rows.joinToString(",")}]}"""
    private fun row(pkg: String, vc: Long, url: String, name: String = "Kolay Files") =
        """{"id":"x","name":"$name","package":"$pkg","versionName":"2026.12.01","versionCode":$vc,"manifestUrl":"$url","pubkey":"EVIL","extra":1}"""

    @Test fun parsesRowsAndIgnoresNetworkKey() {
        val apps = GithubSource.parseCatalog(catalog(row("io.github.makolay322.dosyalar", 9, good, "Kolay Files")))
        assertEquals(1, apps.size)
        assertEquals("io.github.makolay322.dosyalar", apps[0].pkg)
        assertEquals(9L, apps[0].versionCode)
        assertEquals("files", apps[0].tagPrefix)
        assertEquals("Files", apps[0].displayLabel)
    }

    @Test fun displayNameStripsKolayPrefix() {
        assertEquals("Files", GithubSource.displayName("Kolay Files"))
        assertEquals("Portal", GithubSource.displayName("Kolay-Portal"))
        assertEquals("QR", GithubSource.displayName("kolay QR"))
        assertEquals("Tarama", GithubSource.displayName("Tarama"))
        assertEquals("Kolay", GithubSource.displayName("Kolay"))
    }

    @Test fun dropsBadRows() {
        val apps = GithubSource.parseCatalog(
            catalog(
                row("a.b", 0, good),
                row("", 3, good),
                row("c.d", 3, "https://evil.example/makolay322/kolay-apps/releases/download/x-latest/manifest.json"),
                row("e.f", 3, "http://github.com/makolay322/kolay-apps/releases/download/x-latest/manifest.json"),
                row("g.h", 3, "https://github.com/other/kolay-apps/releases/download/x-latest/manifest.json"),
                row("i.j", 3, good),
            ),
        )
        assertEquals(listOf("i.j"), apps.map { it.pkg })
    }

    @Test fun rejectsWrongSchemaAndGarbage() {
        for (bad in listOf("""{"schema":2,"apps":[]}""", """{"apps":[]}""", "not json", """{"schema":1}""", "[]")) {
            try {
                GithubSource.parseCatalog(bad)
                throw AssertionError("accepted: $bad")
            } catch (_: IllegalArgumentException) {
            }
        }
    }

    @Test fun manifestTagIsStrict() {
        assertEquals("qr", GithubSource.manifestTag("https://github.com/makolay322/kolay-apps/releases/download/qr-latest/manifest.json"))
        assertNull(GithubSource.manifestTag("https://github.com/makolay322/kolay-apps/releases/download/qr-latest/manifest.json?x=1"))
        assertNull(GithubSource.manifestTag("https://github.com/makolay322/kolay-apps/releases/download/qr-v1/manifest.json"))
        assertNull(GithubSource.manifestTag("https://github.com.evil.com/makolay322/kolay-apps/releases/download/qr-latest/manifest.json"))
        assertNull(GithubSource.manifestTag(null))
        assertEquals(
            "https://github.com/makolay322/kolay-apps/releases/download/files-",
            GithubSource.downloadPrefix(good),
        )
    }

    @Test fun hostList() {
        assertTrue(GithubSource.trustedHost("github.com"))
        assertTrue(GithubSource.trustedHost("RAW.githubusercontent.com"))
        assertTrue(GithubSource.trustedHost("objects.githubusercontent.com"))
        assertFalse(GithubSource.trustedHost("evilgithub.com"))
        assertFalse(GithubSource.trustedHost("github.com.evil.com"))
        assertFalse(GithubSource.trustedHost(null))
    }

    @Test fun versionCodeComparison() {
        assertTrue(GithubSource.isNewer(10, 9))
        assertFalse(GithubSource.isNewer(9, 9))
        assertFalse(GithubSource.isNewer(8, 9))
    }

    @Test fun kolayPackages() {
        assertTrue(GithubSource.isKolayPackage("io.github.makolay322.qr"))
        assertTrue(GithubSource.isKolayPackage("app.kolay.panel"))
        assertFalse(GithubSource.isKolayPackage("org.telegram.messenger"))
        assertFalse(GithubSource.isKolayPackage("io.github.makolay3220.x"))
        assertNotNull(GithubSource.find(GithubSource.parseCatalog(catalog(row("i.j", 3, good))), "i.j"))
        assertNull(GithubSource.find(emptyList(), "i.j"))
    }
}
