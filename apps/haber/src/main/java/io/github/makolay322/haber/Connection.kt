package io.github.makolay322.haber

import android.net.Network
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.net.InetAddress
import java.net.Proxy
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

internal fun ByteArray.hex() = joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
internal fun String.unhex(): ByteArray {
    require(length in 32..256 && length % 2 == 0 && matches(Regex("[a-f0-9]+")))
    return chunked(2).map { it.toInt(16).toByte() }.toByteArray()
}

internal fun privateIp(ip: InetAddress): Boolean {
    val bytes = ip.address
    val a = bytes[0].toInt() and 255
    val b = bytes[1].toInt() and 255
    return if (bytes.size == 4) {
        a == 10 || a == 172 && b in 16..31 || a == 192 && b == 168 || a == 100 && b in 64..127
    } else a and 254 == 252
}

internal fun verifyProof(key: ByteArray, purpose: String, nonce: String, ip: InetAddress, value: String): Boolean {
    if (value.length != 64) return false
    val mac = Mac.getInstance("HmacSHA256")
    mac.init(SecretKeySpec(key, "HmacSHA256"))
    val message = "haber-v1|$purpose|$nonce|${ip.address.hex()}"
    return MessageDigest.isEqual(mac.doFinal(message.toByteArray()).hex().toByteArray(), value.toByteArray())
}

internal fun endpoint(input: String): HttpUrl {
    val raw = input.trim().trimEnd('/')
    require(raw.isNotEmpty() && raw.none { it.isWhitespace() || it in "@?#\\" })
    val base = if ("://" in raw) raw else "http://$raw"
    require('/' !in base.substringAfter("://"))
    return base.toHttpUrl()
}

internal class Account(val json: JSONObject) {
    val urls = json.getJSONArray("urls").let { array -> (0..2).map { endpoint(array.getString(it)) } }
    val port = json.getInt("panel_port")
    val key = json.getString("proof_key").unhex()
    val user = json.getString("user")
    val password = json.getString("password")
    init {
        require(urls.last().isHttps && key.size == 32 && port in 1..65535 && user.isNotBlank() && password.isNotEmpty())
    }
}

internal fun <T> choose(urls: List<HttpUrl>, attempt: (HttpUrl) -> T): T {
    for (url in urls) {
        try {
            return attempt(url)
        } catch (_: IOException) {
            // No authenticated connection to this origin. Continue in the panel's order.
        }
    }
    throw IOException()
}

internal fun http() = OkHttpClient.Builder()
    .proxy(Proxy.NO_PROXY)
    .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false)
    .connectTimeout(1500, TimeUnit.MILLISECONDS).readTimeout(7, TimeUnit.SECONDS)
    .callTimeout(10, TimeUnit.SECONDS).build()

private val resolver = Executors.newFixedThreadPool(2)
private val random = SecureRandom()

// Each operation uses a single Android network. HTTP is rewritten to a literal IP,
// including the challenge, so DNS changes cannot redirect an authenticated request.
internal class Connection(private val network: Network) {
    private val client = http().newBuilder().socketFactory(network.socketFactory)
        .dns(object : Dns {
            override fun lookup(hostname: String): List<InetAddress> = network.getAllByName(hostname).toList()
        }).build()

    fun pin(url: HttpUrl): HttpUrl {
        if (url.isHttps) return url
        val job = resolver.submit<List<InetAddress>> { network.getAllByName(url.host).toList() }
        val addresses = try {
            job.get(1800, TimeUnit.MILLISECONDS)
        } catch (_: Exception) {
            job.cancel(true)
            throw IOException()
        }
        if (addresses.isEmpty() || !addresses.all(::privateIp)) throw IOException()
        return url.newBuilder().host(addresses.first().hostAddress ?: throw IOException()).build()
    }

    fun send(url: HttpUrl, body: RequestBody? = null, auth: String? = null, panel: Boolean = false): String {
        val req = Request.Builder().url(url).apply {
            if (panel) header("X-Kolay-Portal", "1")
            if (auth != null) header("Authorization", "GoogleLogin auth=$auth")
            if (body != null) post(body)
        }.build()
        val call = client.newCall(req)
        val challenge = url.encodedPath == "/api/portal/kanit"
        if (challenge) call.timeout().timeout(2300, TimeUnit.MILLISECONDS)
        call.execute().use {
            if (!it.isSuccessful) throw IOException()
            val source = it.body?.source() ?: throw IOException()
            if (source.request(if (panel) 65536L else 12L * 1024 * 1024)) throw IOException()
            return source.readUtf8()
        }
    }

    private fun panel(url: HttpUrl, method: String, data: JSONObject) = JSONObject(
        send(url.newBuilder().addPathSegments("api/portal/$method").build(),
            data.toString().toRequestBody("application/json".toMediaType()), panel = true)
    )

    fun prove(url: HttpUrl, port: Int, purpose: String, key: (JSONObject) -> ByteArray) {
        if (url.isHttps) return
        val ip = InetAddress.getByName(url.host)
        if (!privateIp(ip)) throw IOException()
        val nonce = ByteArray(32).also(random::nextBytes).hex()
        val ok = try {
            val result = panel(url.newBuilder().port(port).build(), "kanit",
                JSONObject().put("nonce", nonce).put("purpose", purpose))
            verifyProof(key(result), purpose, nonce, ip, result.getString("proof"))
        } catch (_: Exception) { false }
        if (!ok) throw IOException()
    }

    fun setup(input: String, password: String): Account {
        val url = pin(endpoint(input))
        prove(url, url.port, "setup") {
            val count = it.getInt("iterations")
            require(count in 200_000..2_000_000)
            val spec = PBEKeySpec(password.toCharArray(), it.getString("salt").unhex(), count, 256)
            try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded }
            finally { spec.clearPassword() }
        }
        val result = panel(url, "kur", JSONObject().put("client", "haber").put("password", password))
        require(result.getString("role") == "admin")
        return Account(result.getJSONObject("freshrss"))
    }
}
