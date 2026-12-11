package io.github.makolay322.core.ui.settings

import org.junit.Assert.assertTrue
import org.junit.Test

class BugReportTest {
    @Test
    fun urlPrefillsEncodedAppAndDeviceInfo() {
        val url = BugReport.url("QR 1.0.1 (2)", "Android 14; A&B Phone; tr-TR")
        assertTrue(url.startsWith("https://docs.google.com/forms/"))
        assertTrue(url.contains("entry.1445376830=QR+1.0.1+%282%29"))
        assertTrue(url.endsWith("entry.519069592=Android+14%3B+A%26B+Phone%3B+tr-TR"))
    }
}
