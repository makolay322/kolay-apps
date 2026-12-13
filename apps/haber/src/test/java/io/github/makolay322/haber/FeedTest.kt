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
}
