package io.github.makolay322.toolbox.ui

import androidx.compose.ui.text.font.FontWeight
import org.junit.Assert.*
import org.junit.Test
import java.util.Locale

class ToolsTest {
    @Test fun links() {
        val id = "aBcd_1234-Z"
        for (link in listOf(
            " $id ", "Title https://youtu.be/$id?t=3", "www.youtube.com/watch?x=3&v=$id&list=a",
            "m.youtube.com/shorts/$id", "youtube.com/embed/$id", "youtube.com/live/$id",
            "https://music.youtube.com/watch?v=$id", "youtube.com/v/$id",
        )) assertEquals(link, id, videoId(link))
        for (link in listOf("notyoutube.com/watch?v=$id", "youtu.be/${id}z", "youtube.com/watch?v=short", "")) {
            assertNull(videoId(link))
        }
    }

    @Test fun captions() {
        assertEquals("One & two it's fine", parseCaptions(
            "<text start=\"1\">One &amp;amp; two</text><p><s>it&amp;#39;s</s>\n<s>fine</s></p><p> </p>",
        ))
        assertEquals("", parseCaptions("<transcript/>"))
    }

    @Test fun markup() {
        val summary = renderSummary("## Title\n- A **bold** word\n* Next\n## End")
        assertEquals("Title\n• A bold word\n• Next\n\nEnd", summary.text)
        val bold = summary.spanStyles.filter { it.item.fontWeight == FontWeight.Bold }
        assertEquals(listOf("Title", "bold", "End"), bold.map { summary.text.substring(it.start, it.end) })
    }

    @Test fun sizes() {
        val units = arrayOf("B", "KB", "MB")
        assertEquals("—", formatSize(null, units))
        assertEquals("1023 B", formatSize(1023, units))
        assertEquals(String.format(Locale.getDefault(), "%.1f KB", 1.5), formatSize(1536, units))
        assertEquals(String.format(Locale.getDefault(), "%.1f MB", 1.0), formatSize(1048576, units))
    }
}
