package io.github.makolay322.haber

import android.app.Application
import androidx.room.Room
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.IOException
import java.net.InetAddress
import java.security.SecureRandom
import javax.crypto.KeyGenerator
import javax.crypto.Mac

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ReaderTest {
    private val item = Article("item", "feed/2", "Source", "İSTANBUL", 0, "", null, "Işık", false, false)

    @Test fun streamParsing() {
        val result = page(JSONObject("""{"continuation":"42","items":[
            {"id":"entry","title":"A &amp; B","published":23,"categories":["$STAR","$READ"],
            "origin":{"streamId":"feed/3","title":"Daily"},"summary":{"content":"<p>Text</p><script>hidden</script>"},
            "canonical":[{"href":"javascript:alert(0)"}]}]}"""))
        assertEquals("42", result.next)
        val article = result.articles.single()
        assertTrue(article.read && article.starred)
        assertEquals("A & B", article.title)
        assertEquals("Text", article.text)
        assertEquals(23000L, article.published)
        assertTrue(article.link.isEmpty())
        assertNull(page(JSONObject("""{"items":[]}""")).next)
    }

    @Test fun foldersAndSubscriptions() {
        val all = sources(JSONObject("""{"tags":[{"id":"${LABEL}A","type":"folder"},
            {"id":"${LABEL}B","type":"tag"}]}"""),
            JSONObject("""{"subscriptions":[{"id":"feed/7","title":"Daily","categories":[{"id":"${LABEL}A"}]}]}"""))
        assertEquals(2, all.size)
        assertEquals(all.first().id, all.last().folder)
        assertEquals("feed/0", categoryEdit(null, "New").fields["s"])
        assertEquals("disable-tag", categoryEdit(all.first().id, null).method)
    }

    @Test fun onlyPrivateNetworkRanges() {
        fun accepted(a: Int, b: Int) = privateIp(InetAddress.getByAddress(byteArrayOf(a.toByte(), b.toByte(), 1, 1)))
        assertTrue(accepted(10, 0) && accepted(192, 168) && accepted(172, 31))
        assertTrue(accepted(100, 64) && accepted(100, 127))
        assertFalse(accepted(100, 128) || accepted(100, 63) || accepted(172, 32) || accepted(127, 0))
        assertTrue(privateIp(InetAddress.getByAddress(ByteArray(16).apply { this[0] = 0xfd.toByte() })))
        for (invalid in listOf("a@b", "host/other", "host?x", "file:///test", "host#fragment")) {
            assertTrue(runCatching { endpoint(invalid) }.isFailure)
        }
    }

    @Test fun failedProofSkipsToNextCandidate() {
        val urls = listOf("lan", "mesh", "https://public").map(::endpoint)
        val attempts = mutableListOf<String>()
        val selected = choose(urls) {
            attempts.add(it.host)
            if (!it.isHttps) throw IOException()
            it
        }
        assertEquals(urls.map { it.host }, attempts)
        assertTrue(selected.isHttps)
        assertEquals(urls.first(), choose(urls) { it })
    }

    @Test fun proofIsBoundToNoncePurposeAndDestination() {
        val ip = InetAddress.getLoopbackAddress()
        val key = KeyGenerator.getInstance("HmacSHA256").generateKey()
        val nonce = ByteArray(32).also { SecureRandom().nextBytes(it) }.hex()
        val mac = Mac.getInstance("HmacSHA256").apply { init(key) }
        val value = mac.doFinal("haber-v1|rss|$nonce|${ip.address.hex()}".toByteArray()).hex()
        assertTrue(verifyProof(key.encoded, "rss", nonce, ip, value))
        assertFalse(verifyProof(key.encoded, "setup", nonce, ip, value))
        assertFalse(verifyProof(key.encoded, "rss", nonce + "0", ip, value))
        assertFalse(verifyProof(key.encoded, "rss", nonce, InetAddress.getByAddress(ByteArray(4)), value))
        assertFalse(verifyProof(key.encoded, "rss", nonce, ip, ""))
    }

    @Test fun muteWinsOverSourceAndKeyword() {
        assertNull(Filters(" ,ışık", "istanbul").classify(item, true))
        assertEquals(true, Filters("", " other,istanbul").classify(item, false))
        assertEquals(false, Filters("Berlin", "").classify(item, false))
        assertEquals(true, Filters("", "").classify(item, true))
    }

    @Test fun cacheProtectsPendingEdits() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        val db = Room.inMemoryDatabaseBuilder(app, ReaderDatabase::class.java).build()
        try {
            val dao = db.cache()
            dao.merge(listOf(item))
            dao.read(item.id, true)
            dao.star(item.id, true)
            dao.merge(listOf(item))
            assertTrue(dao.pending().single().let { it.starred && it.read })
            dao.sentRead(item.id, true)
            dao.star(item.id, false)
            dao.sentStar(item.id, true)
            assertFalse(dao.pending().single().starred)
            dao.sentStar(item.id, false)
            dao.merge(listOf(item))
            assertFalse(dao.items().first().single().read)
            dao.merge(listOf(item.copy(starred = true)))
            dao.accept(Stream(), Page(emptyList(), null), true)
            assertTrue(dao.items().first().single().read)
            dao.accept(Stream(mode = Mode.Starred), Page(emptyList(), null), true)
            assertFalse(dao.items().first().single().starred)
        } finally { db.close() }
    }
}
