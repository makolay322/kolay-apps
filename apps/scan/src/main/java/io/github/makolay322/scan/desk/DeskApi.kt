package io.github.makolay322.scan.desk

import kotlinx.serialization.json.*
import okhttp3.Cookie
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import java.net.URI
import java.util.concurrent.TimeUnit

internal fun deskAddress(input: String): HttpUrl? {
    val raw = input.trim()
    val address = if ("://" in raw) raw else "https://$raw"
    val uri = runCatching { URI(address) }.getOrNull() ?: return null
    if (!uri.scheme.equals("https", true) || uri.rawAuthority.isNullOrEmpty() ||
        uri.rawUserInfo != null || uri.rawQuery != null || uri.rawFragment != null ||
        uri.rawAuthority.endsWith(':') || '%' in uri.rawAuthority
    ) return null
    return address.trimEnd('/').toHttpUrlOrNull()
}

internal enum class DeskResult {
    OK, WRONG_PASSWORD, BANNED, EXPIRED, LOCKED, RATE_LIMIT, FULL, INVALID, FAILED
}

internal class DeskSession(val server: HttpUrl, val cookie: String)

internal class DeskApi(builder: OkHttpClient.Builder = OkHttpClient.Builder()) {
    private val http = builder.followRedirects(false).followSslRedirects(false)
        .retryOnConnectionFailure(false).callTimeout(35, TimeUnit.SECONDS).build()

    fun login(server: HttpUrl, password: String, save: (DeskSession) -> Unit): DeskResult =
        post(server, "login", buildJsonObject {
            put("password", password)
            put("client", "apk")
        }, save = save)

    fun send(session: DeskSession, text: String, title: String): DeskResult {
        if (text.isBlank() || text.length > 100_000 || title.length > 300) return DeskResult.INVALID
        return post(session.server, "api/notes/add", buildJsonObject {
            put("text", text)
            put("title", title)
            put("source", "Kolay Scan")
        }, cookie = session.cookie)
    }

    private fun post(
        server: HttpUrl,
        path: String,
        payload: JsonObject,
        cookie: String? = null,
        save: ((DeskSession) -> Unit)? = null,
    ): DeskResult {
        require(server.isHttps)
        val url = server.newBuilder().addPathSegments("_/$path").build()
        // Also disallow HTTP follow-ups that replay a request body (e.g. 503).
        val body = object : RequestBody() {
            private val bytes = payload.toString().encodeToByteArray()
            override fun contentType() = "application/json".toMediaType()
            override fun contentLength() = bytes.size.toLong()
            override fun isOneShot() = true
            override fun writeTo(sink: BufferedSink) { sink.write(bytes) }
        }
        val request = Request.Builder().url(url).post(body).apply {
            if (cookie != null) header("Cookie", "gd_s=$cookie")
        }.build()
        return http.newCall(request).execute().use { response ->
            fun json() = runCatching {
                Json.parseToJsonElement(response.peekBody(2_000_000).string()).jsonObject
            }.getOrNull()
            when (response.code) {
                200 -> if (save == null) {
                    if (json()?.get("note") is JsonObject) DeskResult.OK else DeskResult.FAILED
                } else {
                    val token = Cookie.parseAll(url, response.headers)
                        .firstOrNull { it.name == "gd_s" && it.value.isNotBlank() }
                    if (token == null || json()?.get("ok") != JsonPrimitive(true)) {
                        DeskResult.FAILED
                    } else {
                        save(DeskSession(server, token.value))
                        DeskResult.OK
                    }
                }
                400 -> DeskResult.INVALID
                401 -> if (save == null) DeskResult.EXPIRED else DeskResult.WRONG_PASSWORD
                403 -> if (json()?.get("banned") == JsonPrimitive(true)) DeskResult.BANNED else DeskResult.FAILED
                423 -> DeskResult.LOCKED
                429 -> DeskResult.RATE_LIMIT
                507 -> DeskResult.FULL
                else -> DeskResult.FAILED
            }
        }
    }
}
