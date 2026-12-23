package io.github.makolay322.haber

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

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
        val rfcUtc = xml.replace("GMT", "Z")
        assertEquals(item.time, parseFeed(sources.first(), rfcUtc).single().time)
    }

    @Test fun catalogIntegrityAndDefaults() {
        assertTrue("Expected 60+ feeds, got ${sources.size}", sources.size >= 60)
        val urls = sources.map { it.url }
        assertEquals("Duplicate feed URLs found", urls.size, urls.toSet().size)
        assertEquals("Cache hashCode collision", urls.size, urls.map { it.hashCode() }.toSet().size)
        assertTrue(urls.all { it.startsWith("https://") })
        assertTrue(sources.all { it.topic.isNotBlank() && it.name.isNotBlank() })

        val expectedDefaults = setOf(
            "https://www.trthaber.com/gundem_articles.rss",
            "https://www.ntv.com.tr/turkiye.rss",
            "https://rss.dw.com/rdf/rss-tur-all",
            "https://feeds.bbci.co.uk/turkce/rss.xml",
            "https://www.trthaber.com/dunya_articles.rss",
            "https://www.bloomberght.com/rss/tum-haberler.xml",
            "https://www.dunya.com/rss",
            "https://www.trthaber.com/ekonomi_articles.rss",
            "https://shiftdelete.net/yapay-zeka/feed",
            "https://webrazzi.com/kategori/yapay-zeka/feed/",
            "https://www.merlininkazani.com/feed",
            "https://www.oyungunlugu.com/feed/",
            "https://shiftdelete.net/oyun/feed",
            "https://www.donanimhaber.com/rss/tum/",
            "https://shiftdelete.net/feed",
        )
        val actualDefaults = sources.filter { it.defaultEnabled }.map { it.url }.toSet()
        assertEquals(expectedDefaults, actualDefaults)
        assertTrue(sources.filterNot { it.url in expectedDefaults }.none { it.defaultEnabled })
    }

    @Test fun togglePersistenceOverridesDefaults() {
        val defaultOn = sources.first { it.defaultEnabled }
        val defaultOff = sources.first { !it.defaultEnabled }
        assertTrue(isSourceEnabled(defaultOn, emptyMap()))
        assertFalse(isSourceEnabled(defaultOff, emptyMap()))
        assertFalse(isSourceEnabled(defaultOn, mapOf(defaultOn.url to false)))
        assertTrue(isSourceEnabled(defaultOff, mapOf(defaultOff.url to true)))
    }

    @Test fun boundedRefreshIsolatesFailures() = runBlocking {
        val limit = 4
        val active = AtomicInteger(0)
        val peak = AtomicInteger(0)
        val results = mutableMapOf<Int, String>()
        runBounded(
            items = (1..20).toList(),
            concurrency = limit,
            dispatcher = Dispatchers.IO,
            onResult = { id, value -> results[id] = value },
            fetch = { id ->
                val cur = active.incrementAndGet()
                peak.accumulateAndGet(cur, ::maxOf)
                try {
                    delay(15)
                    if (id % 5 == 0) error("bad feed $id")
                    "ok-$id"
                } finally {
                    active.decrementAndGet()
                }
            },
        )
        assertEquals(16, results.size)
        assertTrue("Expected bounded concurrency <= $limit, saw ${peak.get()}", peak.get() <= limit)
        assertFalse(5 in results)
        assertEquals("ok-1", results[1])
    }
}
