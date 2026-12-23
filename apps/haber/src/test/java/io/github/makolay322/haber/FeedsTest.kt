package io.github.makolay322.haber

import org.junit.Assert.*
import org.junit.Test

class FeedsTest {
    private fun story(title: String, i: Int) =
        Story(sources[i], "https://example.org/$i", title, "", null, 0)

    @Test fun trackingAndFragments() {
        val url = "https://example.org/a?id=12"
        assertEquals(url, cleanUrl("$url&utm_source=x&fbclid=1#story"))
        assertNotEquals(url, cleanUrl("https://example.org/a?id=13"))
        assertNull(cleanUrl("javascript:alert(1)"))
        val item = story("Başlık", 0)
        assertEquals(1, distinctStories(listOf(item, item.copy(title = "Yeni başlık"))).size)
    }

    @Test fun turkishAndSimilarHeadlines() {
        val title = "İSTANBUL’DA KIŞ NEDENİYLE 12 İLÇEDE OKULLAR TATİL EDİLDİ"
        val other = "İstanbul'da kış nedeniyle 12 ilçede bugün okullar tatil edildi!"
        assertEquals(1, distinctStories(listOf(story(title, 0), story(other, 1))).size)
        for (different in listOf(other.replace("12", "13"), other.replace("edildi", "edilmedi"),
            other.replace("okullar", "üniversiteler"))) {
            assertEquals(2, distinctStories(listOf(story(title, 0), story(different, 1))).size)
        }
    }

    @Test fun preserveCurrentAcrossRefresh() {
        val current = story("İstanbul için yeni kar uyarısı geldi", 0)
        val newer = story("Yeni haber", 1).copy(time = 2)
        val duplicate = current.copy(url = "https://example.org/2", time = 1)
        assertEquals(listOf(newer, current), timeline(listOf(newer, duplicate), current))
        assertEquals(listOf(newer, duplicate), timeline(listOf(duplicate, newer), null))
    }

    @Test fun rssAndAtom() {
        val xml = """<rss><channel><item><title>A &amp; B</title><link>https://example.org</link>
            <description><![CDATA[<b>Özet</b>]]></description><pubDate>Wed, 23 Dec 2026 19:56:06 GMT</pubDate>
            <media:thumbnail url="https://example.org/a.jpg"/></item></channel></rss>"""
        val item = parseFeed(sources.first(), xml).single()
        assertEquals("Özet", item.summary)
        assertEquals("https://example.org/a.jpg", item.image)
        assertTrue(item.time > 0)
        val atom = """<feed><entry><title>Başlık</title><link rel="alternate" href="https://example.org"/>
            <published>2026-12-23T19:56:06Z</published></entry></feed>"""
        assertEquals(item.time, parseFeed(sources.first(), atom).single().time)
    }
}
