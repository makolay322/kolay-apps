package io.github.makolay322.toolbox.updater

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PicksTest {
    private fun v(href: String, badge: String, arch: String, dpi: String) = Picks.Variant(href, badge, arch, dpi)
    private val abis = arrayOf("arm64-v8a", "armeabi-v7a")

    @Test fun prefersPhoneArchitectureOverUniversal() {
        val rows = listOf(
            v("univ", "APK", "universal", "nodpi"),
            v("arm64", "APK", "arm64-v8a", "nodpi"),
        )
        assertEquals("arm64", Picks.pickVariant(rows, abis))
    }

    @Test fun prefersPlainApkOverBundle() {
        val rows = listOf(
            v("bundle", "BUNDLE", "arm64-v8a", "nodpi"),
            v("apk", "APK", "arm64-v8a", "480dpi"),
        )
        assertEquals("apk", Picks.pickVariant(rows, abis))
    }

    @Test fun skipsOtherProcessors() {
        val rows = listOf(v("x86", "APK", "x86_64", "nodpi"))
        assertNull(Picks.pickVariant(rows, abis))
        assertNull(Picks.pickVariant(emptyList(), abis))
        assertNull(Picks.pickVariant(null, abis))
    }

    @Test fun emptyArchitectureIsAccepted() {
        assertEquals("a", Picks.pickVariant(listOf(v("a", "APK", "", "")), abis))
    }

    @Test fun releasesAreGroupedByAppAndTestBuildsDropped() {
        val results = listOf(
            arrayOf("Foo 2.0 beta", "https://www.apkmirror.com/apk/dev/foo/foo-2-0-beta-release/"),
            arrayOf("Foo 1.9", "https://www.apkmirror.com/apk/dev/foo/foo-1-9-release/"),
            arrayOf("Foo 1.8", "https://www.apkmirror.com/apk/dev/foo/foo-1-8-release/"),
            arrayOf("Bar 3.0", "https://www.apkmirror.com/apk/other/bar/bar-3-0-release/"),
            arrayOf("Broken", "https://www.apkmirror.com/short/"),
        )
        val stable = Picks.selectReleases(results, false)
        assertEquals(listOf("Foo 1.9", "Bar 3.0"), stable.map { it[0] })
        val beta = Picks.selectReleases(results, true)
        assertEquals(listOf("Foo 2.0 beta", "Bar 3.0"), beta.map { it[0] })
    }
}
