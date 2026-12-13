package io.github.makolay322.haber

import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

internal fun Request.reply(status: Int, body: String) = Response.Builder().request(this)
    .protocol(Protocol.HTTP_1_1).code(status).message("test").body(body.toResponseBody())

class FeedTest {
    private val url = "https://example.org/rss".toHttpUrl()
    private fun parse(xml: String) = parseFeed(xml.byteInputStream(), url)
    private val rss = """
        <rss><channel><item>
          <title><![CDATA[<em>Başlık</em> &amp; haber]]></title>
          <link>https://www.example.org/news/?utm_campaign=x&amp;story=1#test</link>
          <pubDate>Tue, 03 Jun 2008 11:05:30 GMT</pubDate>
          <description><![CDATA[<script>skip</script><p>Özet</p>]]></description>
          <guid>one</guid>
        </item><item><title>X</title><link>javascript:void(0)</link></item></channel></rss>
    """

    @Test fun rssAndAtomHaveSameCanonicalLink() {
        val first = parse(rss).single()
        assertEquals("Başlık & haber", first.title)
        assertEquals("Özet", first.excerpt)
        assertEquals("one", first.guid)
        assertEquals("https://example.org/news?story=1", first.canonical)
        assertEquals(Instant.parse("2008-06-03T11:05:30Z").toEpochMilli(), first.published)
        val atom = parse("""
            <feed xmlns="http://www.w3.org/2005/Atom"><entry>
                <title>Title</title><id>tag:1</id>
                <link rel="self" href="/self"/><link rel="alternate" href="/news?story=1"/>
                <updated>2008-06-03T13:05:30+02:00</updated>
                <summary type="html">&lt;b&gt;Summary&lt;/b&gt;</summary>
            </entry></feed>
        """).single()
        assertEquals("Summary", atom.excerpt)
        assertEquals("tag:1", atom.guid)
        assertEquals(first.canonical, atom.canonical)
        assertEquals(first.published, atom.published)
    }

    @Test fun publisherTimeZones() {
        for (date in listOf(
            "Fri, 11 Dec 2026 15:30:00 +03",
            "Fri, 11 Dec 2026 12:30:00 Z",
            "2026-12-11T15:30:00+03:00",
            "2026-12-11T07:30:00-05:00",
        )) {
            val item = parse(rss.replace("Tue, 03 Jun 2008 11:05:30 GMT", date)).single()
            assertEquals(date, Instant.parse("2026-12-11T12:30:00Z").toEpochMilli(), item.published)
        }
    }

    @Test fun rdfAndEmptyFeed() {
        assertTrue(parse("<rss><channel/></rss>").isEmpty())
        val item = parse("<rdf:RDF><item><title>News</title><link>/article</link></item></rdf:RDF>").single()
        assertEquals("https://example.org/article", item.link)
        assertNull(item.published)
    }

    @Test fun rejectsHtmlAndNonWebLinks() {
        assertThrows(IllegalArgumentException::class.java) {
            parse("<feed><entry><title>Bad</title><link href='file:///test'/></entry></feed>")
        }
        assertThrows(IllegalStateException::class.java) { parse("<html><body>Offline</body></html>") }
    }

    @Test fun retriesTransientFailureOnlyOnce() = runBlocking {
        val source = Source(url.toString(), url.host, "group")
        val codes = ArrayDeque(listOf(503, 200, 404, 502, 502))
        val client = FeedClient(OkHttpClient.Builder().addInterceptor {
            it.request().reply(codes.removeFirst(), rss).build()
        }.build())
        assertEquals(1, client.fetch(source).entries.size)
        assertTrue(runCatching { client.fetch(source) }.exceptionOrNull() is java.io.IOException)
        assertEquals(2, codes.size)
        assertTrue(runCatching { client.fetch(source) }.exceptionOrNull() is java.io.IOException)
        assertTrue(codes.isEmpty())
    }

    @Test fun conditionalHeadersAndNotModified() = runBlocking {
        val requests = mutableListOf<Request>()
        val client = FeedClient(OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            requests.add(request)
            if (requests.size == 1) request.reply(200, rss).header("ETag", "v1")
                .header("Last-Modified", "Tue, 03 Jun 2008 11:05:30 GMT").build()
            else request.reply(304, "").build()
        }.build())
        val source = Source(url.toString(), url.host, "group")
        val batch = client.fetch(source)
        assertEquals(1, batch.entries.size)
        val unchanged = client.fetch(source.copy(etag = batch.etag, modified = batch.modified))
        assertTrue(unchanged.entries.isEmpty())
        assertNull(requests.first().header("If-None-Match"))
        assertEquals("v1", requests.last().header("If-None-Match"))
        assertEquals(batch.modified, requests.last().header("If-Modified-Since"))
        assertEquals("v1", unchanged.etag)
        assertEquals(batch.modified, unchanged.modified)
    }

    @Test fun rejectsOversizeBodyAndUnsolicitedNotModified() = runBlocking {
        val source = Source(url.toString(), url.host, "group")
        val client = FeedClient(OkHttpClient.Builder().addInterceptor {
            it.request().reply(200, rss + " ".repeat(3 * 1024 * 1024)).build()
        }.build())
        assertTrue(runCatching { client.fetch(source) }.exceptionOrNull() is IllegalArgumentException)
        val invalid = FeedClient(OkHttpClient.Builder().addInterceptor {
            it.request().reply(304, "").build()
        }.build())
        assertTrue(runCatching { invalid.fetch(source) }.exceptionOrNull() is IllegalArgumentException)
    }

    @Test fun thumbnailPriorityAndUnsafeOrMissingImages() {
        fun image(xml: String) = parse("<feed><entry><title>T</title><link href='/a'/>$xml</entry></feed>").single().image
        assertEquals("https://example.org/s.jpg", image("""
            <media:content type="image/jpeg" url="/big.jpg"/>
            <media:thumbnail url="/s.jpg"/>
        """))
        assertEquals("https://example.org/a.jpg", image("<enclosure type='image/jpeg' url='/a.jpg'/>"))
        assertEquals("https://example.org/b.jpg", image("<summary><![CDATA[<img src='/b.jpg'>]]></summary>"))
        assertEquals("https://example.org/c.jpg", image("<image>https://example.org/c.jpg</image>"))
        assertNull(image("<media:content type='video/mp4' url='/movie.mp4'/>"))
        assertNull(image("<media:thumbnail url='http://example.org/a.jpg'/>"))
        assertNull(image("<enclosure type='image/jpeg' url='https://user@example.org/a.jpg'/>"))
        assertNull(image("<summary><![CDATA[<img width='1' src='/pixel'>]]></summary>"))
        assertNull(image(""))
        for (tag in listOf("content", "content:encoded")) {
            assertEquals("https://example.org/body.jpg", image("""
                <summary>Short</summary>
                <$tag><![CDATA[<img width="1" src="/pixel"><img src="/body.jpg">]]></$tag>
            """))
        }
    }

    @Test fun canonicalNormalizesDefaultPortQueryOrderAndNamedZones() {
        val article = parse("""
            <rss><channel><item><title>A</title>
            <link>http://www.example.org/item/?z=1&amp;fbclid=2&amp;a=X#part</link>
            <pubDate>Sun, 13 Dec 2026 03:11:27 EST</pubDate></item></channel></rss>
        """).single()
        assertEquals("https://example.org/item?a=X&z=1", article.canonical)
        assertEquals(Instant.parse("2026-12-13T08:11:27Z").toEpochMilli(), article.published)
    }
}
