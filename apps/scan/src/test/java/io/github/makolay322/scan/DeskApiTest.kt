package io.github.makolay322.scan

import okio.buffer
import okio.source
import kotlin.concurrent.thread
import io.github.makolay322.scan.desk.*
import kotlinx.serialization.json.*
import okhttp3.OkHttpClient
import org.junit.Assert.*
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketException
import java.net.Proxy
import java.util.concurrent.CopyOnWriteArrayList

class DeskApiTest {
    private val base = requireNotNull(deskAddress("https://ornek.example"))

    @Test fun normalizesHttpsOnly() {
        assertEquals(base, deskAddress(" ORNEK.example/ "))
        assertEquals(base, deskAddress("HTTPS://ornek.example:443///"))
        assertEquals("https://ornek.example:8443/sub", deskAddress("ornek.example:8443/sub/").toString())
        listOf("", "http://ornek.example", "ftp://ornek.example", "https:///path",
            "user@ornek.example", "ornek.example?x", "ornek.example#fragment",
            "bad address", "ornek.example:0", "ornek.example:65536", "ornek.example:",
        ).forEach { assertNull(it, deskAddress(it)) }
    }

    private class Received(val path: String, val method: String, val type: String?, val origin: String?,
                           val cookie: String?, val body: JsonObject)

    private fun serve(status: Int, json: String, setCookie: Boolean = false, call: (DeskApi) -> Unit): Received {
        val requests = CopyOnWriteArrayList<Received>()
        val server = ServerSocket(0, 4, InetAddress.getLoopbackAddress())
        val worker = thread(isDaemon = true) {
            while (!server.isClosed) {
                val socket = try {
                    server.accept()
                } catch (_: SocketException) {
                    break
                }
                socket.use {
                    it.soTimeout = 5000
                    val input = it.source().buffer()
                    val (method, path) = input.readUtf8LineStrict().split(' ')
                    val headers = generateSequence { input.readUtf8LineStrict().ifEmpty { null } }
                        .associate { line -> line.substringBefore(':').lowercase() to line.substringAfter(':').trim() }
                    val body = input.readUtf8(headers.getValue("content-length").toLong())
                    requests.add(Received(path, method, headers["content-type"], headers["origin"],
                        headers["cookie"], Json.parseToJsonElement(body).jsonObject))
                    val response = buildString {
                        append("HTTP/1.1 $status Test\r\nConnection: close\r\n")
                        if (setCookie) append("Set-Cookie: gd_s=fixture; Path=/; HttpOnly\r\n")
                        if (status in 300..399) append("Location: /redirect\r\n")
                        if (status == 503) append("Retry-After: 0\r\n")
                        append("Content-Length: ${json.encodeToByteArray().size}\r\n\r\n$json")
                    }
                    it.getOutputStream().write(response.encodeToByteArray())
                }
            }
        }
        try {
            // Route the HTTPS request to a loopback fixture in tests only.
            val api = DeskApi(OkHttpClient.Builder().proxy(Proxy.NO_PROXY).addInterceptor { chain ->
                val request = chain.request()
                val local = request.url.newBuilder().scheme("http")
                    .host(requireNotNull(server.inetAddress.hostAddress)).port(server.localPort).build()
                chain.proceed(request.newBuilder().url(local).build())
            })
            call(api)
            val request = requests.single()
            assertEquals("POST", request.method)
            assertEquals("application/json", request.type)
            assertNull(request.origin)
            return request
        } finally {
            server.close()
            worker.join(6000)
        }
    }

    @Test fun loginAndNoteUseSeparatePayloads() {
        lateinit var session: DeskSession
        val login = serve(200, """{"ok":true}""", true) { api ->
            assertEquals(DeskResult.OK, api.login(base, "fixture") { session = it })
        }
        assertEquals("/_/login", login.path)
        assertNull(login.cookie)
        assertEquals(setOf("client", "password"), login.body.keys)
        assertEquals(JsonPrimitive("apk"), login.body["client"])
        val content = "ü".repeat(100_000)
        val note = serve(200, """{"note":{}}""") {
            assertEquals(DeskResult.OK, it.send(session, content, "A".repeat(300)))
        }
        assertEquals("/_/api/notes/add", note.path)
        assertEquals("gd_s=fixture", note.cookie)
        assertEquals(setOf("text", "title", "source"), note.body.keys)
        assertEquals(JsonPrimitive(content), note.body["text"])
        assertTrue(note.body.getValue("source").jsonPrimitive.content.length <= 40)
        val api = DeskApi()
        assertEquals(DeskResult.INVALID, api.send(session, content + "a", ""))
        assertEquals(DeskResult.INVALID, api.send(session, "a", "A".repeat(301)))
    }

    @Test fun loginFailuresNeverSaveOrRetry() {
        for ((code, result) in mapOf(200 to DeskResult.FAILED, 401 to DeskResult.WRONG_PASSWORD,
            403 to DeskResult.BANNED, 429 to DeskResult.RATE_LIMIT, 302 to DeskResult.FAILED,
            503 to DeskResult.FAILED)) {
            serve(code, if (code == 403) """{"banned":true}""" else """{"ok":true}""") {
                assertEquals(result, it.login(base, "fixture") { fail() })
            }
        }
    }

    @Test fun noteFailuresNeverRedirectOrRetry() {
        for ((code, result) in mapOf(200 to DeskResult.FAILED, 400 to DeskResult.INVALID,
            401 to DeskResult.EXPIRED, 423 to DeskResult.LOCKED, 429 to DeskResult.RATE_LIMIT,
            507 to DeskResult.FULL, 307 to DeskResult.FAILED, 503 to DeskResult.FAILED)) {
            serve(code, "{}") {
                assertEquals(result, it.send(DeskSession(base, "fixture"), "text", "title"))
            }
        }
    }
}
