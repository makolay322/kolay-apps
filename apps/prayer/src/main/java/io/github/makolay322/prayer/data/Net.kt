package io.github.makolay322.prayer.data

import io.github.makolay322.prayer.domain.LlmError
import io.github.makolay322.prayer.domain.LlmProvider
import io.github.makolay322.prayer.domain.LlmWire
import io.github.makolay322.prayer.domain.ModelPicker
import io.github.makolay322.prayer.domain.OpenFoodFacts
import io.github.makolay322.prayer.domain.Product
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.URL
import javax.net.ssl.HttpsURLConnection

data class HttpResponse(val status: Int, val body: String)

fun interface Transport {
    /** [body] null = GET. */
    suspend fun send(url: String, headers: Map<String, String>, body: String?): HttpResponse
}

/** HTTPS only. Redirects are not followed, so an Authorization header can never be forwarded elsewhere. */
object HttpsTransport : Transport {
    private const val MAX_BYTES = 2 * 1024 * 1024

    override suspend fun send(url: String, headers: Map<String, String>, body: String?): HttpResponse =
        withContext(Dispatchers.IO) {
            val parsed = URL(url)
            if (parsed.protocol != "https") throw IOException("HTTPS required")
            val c = parsed.openConnection() as HttpsURLConnection
            try {
                c.instanceFollowRedirects = false
                c.connectTimeout = 15_000
                c.readTimeout = 90_000
                headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
                if (body != null) {
                    c.requestMethod = "POST"
                    c.doOutput = true
                    c.setRequestProperty("Content-Type", "application/json")
                    c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                }
                val status = c.responseCode
                val stream = if (status >= 400) c.errorStream else c.inputStream
                HttpResponse(status, stream?.use { readLimited(it) }.orEmpty())
            } finally {
                c.disconnect()
            }
        }

    private fun readLimited(input: InputStream): String {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            out.write(buffer, 0, n)
            if (out.size() > MAX_BYTES) throw IOException("Response too large")
        }
        return out.toString("UTF-8")
    }
}

sealed interface LlmReply {
    data class Ok(val text: String, val model: String) : LlmReply
    data class Failed(val error: LlmError) : LlmReply
}

/** One client for every OpenAI-compatible provider. */
class LlmClient(private val transport: Transport = HttpsTransport, private val retryDelayMs: Long = 2000) {

    private fun headers(key: String) = mapOf("Authorization" to "Bearer $key", "Accept" to "application/json")

    suspend fun listModels(baseUrl: String, key: String): Pair<List<String>, LlmError?> = try {
        val r = transport.send(baseUrl + "models", headers(key), null)
        if (r.status in 200..299) LlmWire.modelIds(r.body) to null
        else emptyList<String>() to LlmWire.errorFor(r.status, r.body, hadImage = false)
    } catch (_: IOException) {
        emptyList<String>() to LlmError.NO_NETWORK
    }

    suspend fun chat(
        baseUrl: String,
        key: String,
        model: String,
        system: String?,
        text: String,
        imageJpegBase64: String? = null,
    ): LlmReply {
        var temperature = true
        var retried = false
        while (true) {
            val r = try {
                transport.send(
                    baseUrl + "chat/completions",
                    headers(key),
                    LlmWire.chatBody(model, system, text, imageJpegBase64, temperature),
                )
            } catch (_: IOException) {
                return LlmReply.Failed(LlmError.NO_NETWORK)
            }
            if (r.status in 200..299) {
                val answer = LlmWire.answerText(r.body) ?: return LlmReply.Failed(LlmError.OTHER)
                return LlmReply.Ok(answer, model)
            }
            // Some models only accept their default temperature.
            if (r.status == 400 && temperature && "temperature" in r.body.lowercase()) {
                temperature = false
                continue
            }
            if (!retried && (r.status == 429 || r.status >= 500)) {
                retried = true
                delay(retryDelayMs)
                continue
            }
            return LlmReply.Failed(LlmWire.errorFor(r.status, r.body, imageJpegBase64 != null))
        }
    }

    /** Key test: ask for the model list, pick a model, send a tiny request. */
    suspend fun test(provider: LlmProvider, baseUrl: String, key: String, fixedModel: String): LlmReply {
        val (models, listError) = listModels(baseUrl, key)
        if (listError == LlmError.NO_NETWORK || listError == LlmError.BAD_KEY) return LlmReply.Failed(listError)
        val model = fixedModel.ifBlank { ModelPicker.pick(provider, models) }
        if (model.isBlank()) return LlmReply.Failed(LlmError.BAD_MODEL)
        val first = chat(baseUrl, key, model, null, "Reply with the single word OK.")
        val fallback = provider.fallbackModel
        return if (first is LlmReply.Failed && first.error == LlmError.BAD_MODEL &&
            fixedModel.isBlank() && fallback.isNotBlank() && fallback != model
        ) {
            chat(baseUrl, key, fallback, null, "Reply with the single word OK.")
        } else first
    }
}

sealed interface ProductLookup {
    data class Found(val product: Product) : ProductLookup
    data object NotFound : ProductLookup
    data object NoNetwork : ProductLookup
}

/** Open Food Facts (data under ODbL). Only the barcode number is sent. */
class FoodDatabase(private val transport: Transport = HttpsTransport) {
    suspend fun lookup(barcode: String, language: String): ProductLookup {
        if (!OpenFoodFacts.isBarcode(barcode)) return ProductLookup.NotFound
        return try {
            val r = transport.send(
                OpenFoodFacts.url(barcode, language),
                mapOf("User-Agent" to "kolay-prayer/1.0 (https://github.com/makolay322/kolay-apps)"),
                null,
            )
            when {
                r.status == 404 -> ProductLookup.NotFound
                r.status !in 200..299 -> ProductLookup.NoNetwork
                else -> OpenFoodFacts.parse(r.body, language)?.let { ProductLookup.Found(it) } ?: ProductLookup.NotFound
            }
        } catch (_: IOException) {
            ProductLookup.NoNetwork
        }
    }
}
