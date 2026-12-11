package io.github.makolay322.prayer.domain

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.net.URI

/** Services with an OpenAI-compatible chat API. Model names change often, so [fallbackModel] is only a last resort. */
enum class LlmProvider(
    val id: String,
    val label: String,
    val baseUrl: String,
    val keyPage: String,
    val keyPrefixes: List<String>,
    val fallbackModel: String,
) {
    GEMINI(
        "gemini", "Google Gemini", "https://generativelanguage.googleapis.com/v1beta/openai/",
        "https://aistudio.google.com/apikey", listOf("AQ.", "AIza"), "gemini-flash-latest",
    ),
    GROQ(
        "groq", "Groq", "https://api.groq.com/openai/v1/",
        "https://console.groq.com/keys", listOf("gsk_"), "qwen/qwen3.8-27b",
    ),
    OPENROUTER(
        "openrouter", "OpenRouter", "https://openrouter.ai/api/v1/",
        "https://openrouter.ai/keys", listOf("sk-or-"), "openrouter/free",
    ),
    OPENAI(
        "openai", "OpenAI", "https://api.openai.com/v1/",
        "https://platform.openai.com/api-keys", listOf("sk-"), "gpt-4o-mini",
    ),
    CUSTOM("custom", "", "", "", emptyList(), "");

    companion object {
        fun fromId(id: String?): LlmProvider = entries.firstOrNull { it.id == id } ?: GEMINI
    }
}

object UrlPolicy {
    /** HTTPS only, with a host and nothing that could smuggle credentials. Returns the URL ending in "/", or null. */
    fun normalize(raw: String): String? {
        val uri = runCatching { URI(raw.trim()) }.getOrNull() ?: return null
        if (!"https".equals(uri.scheme, ignoreCase = true)) return null
        if (uri.host.isNullOrBlank() || uri.userInfo != null || uri.query != null || uri.fragment != null) return null
        return raw.trim().trimEnd('/') + "/"
    }

    fun host(url: String): String = runCatching { URI(url).host.orEmpty() }.getOrDefault("")
}

enum class KeyCheck { EMPTY, HAS_SPACES, TOO_SHORT, UNEXPECTED_PREFIX, OK }

object KeyFormat {
    /** Strips what usually comes along when copying: whitespace, quotes, a "Bearer " prefix. */
    fun clean(raw: String): String =
        raw.trim().removePrefix("Bearer ").trim().trim('"', '\'', '`').trim()

    /** UNEXPECTED_PREFIX is only a warning: providers change formats. */
    fun check(provider: LlmProvider, key: String): KeyCheck = when {
        key.isEmpty() -> KeyCheck.EMPTY
        key.any { it.isWhitespace() || it.code !in 33..126 } -> KeyCheck.HAS_SPACES
        provider == LlmProvider.CUSTOM -> KeyCheck.OK
        key.length < 20 -> KeyCheck.TOO_SHORT
        provider.keyPrefixes.none { key.startsWith(it) } -> KeyCheck.UNEXPECTED_PREFIX
        else -> KeyCheck.OK
    }
}

object ModelPicker {
    private val notChat = Regex("embed|tts|audio|whisper|transcribe|realtime|live|image|imagen|veo|aqa|guard|moderation|dall|search|robotics|computer")

    fun pick(provider: LlmProvider, available: List<String>): String {
        val usable = available.filterNot { notChat.containsMatchIn(it.lowercase()) }
        fun newest(regex: String) = usable.filter { Regex(regex).matches(it) }.maxOrNull()
        val chosen = when (provider) {
            LlmProvider.GEMINI -> usable.firstOrNull { it == "gemini-flash-latest" }
                ?: newest("gemini-[0-9.]+-flash")
                ?: newest("gemini-.*flash.*")
                ?: newest("gemini-.*")
            LlmProvider.GROQ -> usable.firstOrNull { it == provider.fallbackModel }
                ?: newest(".*(qwen3|vision|llama-4|scout|maverick).*")
                ?: usable.firstOrNull()
            LlmProvider.OPENROUTER -> provider.fallbackModel
            LlmProvider.OPENAI -> newest("gpt-[0-9.]+o?-mini") ?: newest("gpt-.*mini.*")
            LlmProvider.CUSTOM -> usable.firstOrNull() ?: available.firstOrNull()
        }
        return chosen ?: provider.fallbackModel
    }
}

enum class LlmError { NO_KEY, BAD_KEY, RATE_LIMIT, NO_NETWORK, BAD_MODEL, NO_IMAGES, SERVER, BAD_URL, OTHER }

/** Request/response shapes of the OpenAI-compatible API, kept free of I/O so they can be tested. */
object LlmWire {
    fun chatBody(model: String, system: String?, userText: String, imageJpegBase64: String?, temperature: Boolean): String =
        buildJsonObject {
            put("model", model)
            if (temperature) put("temperature", 0)
            putJsonArray("messages") {
                if (system != null) {
                    addJsonObject {
                        put("role", "system")
                        put("content", system)
                    }
                }
                addJsonObject {
                    put("role", "user")
                    if (imageJpegBase64 == null) {
                        put("content", userText)
                    } else {
                        putJsonArray("content") {
                            addJsonObject {
                                put("type", "text")
                                put("text", userText)
                            }
                            addJsonObject {
                                put("type", "image_url")
                                putJsonObject("image_url") { put("url", "data:image/jpeg;base64,$imageJpegBase64") }
                            }
                        }
                    }
                }
            }
        }.toString()

    fun answerText(responseBody: String): String? = runCatching {
        val root = Json.parseToJsonElement(responseBody) as JsonObject
        val choice = (root["choices"] as JsonArray).first() as JsonObject
        when (val content = (choice["message"] as JsonObject)["content"]) {
            is JsonPrimitive -> content.takeIf { it.isString }?.content
            is JsonArray -> content.mapNotNull { ((it as? JsonObject)?.get("text") as? JsonPrimitive)?.content }
                .joinToString("")
            else -> null
        }
    }.getOrNull()?.takeIf { it.isNotBlank() }

    /** Model ids from GET /models; Gemini prefixes them with "models/". */
    fun modelIds(responseBody: String): List<String> = runCatching {
        val root = Json.parseToJsonElement(responseBody) as JsonObject
        (root["data"] as JsonArray).mapNotNull { el ->
            ((el as? JsonObject)?.get("id") as? JsonPrimitive)?.content?.removePrefix("models/")
        }
    }.getOrDefault(emptyList())

    fun errorFor(status: Int, body: String, hadImage: Boolean): LlmError {
        val b = body.lowercase()
        return when {
            status == 401 || status == 403 -> LlmError.BAD_KEY
            status == 400 && ("api key" in b || "api_key" in b) -> LlmError.BAD_KEY
            status == 429 || status == 402 -> LlmError.RATE_LIMIT
            hadImage && status in listOf(400, 404, 415, 422) && ("image" in b || "vision" in b || "multimodal" in b) -> LlmError.NO_IMAGES
            status == 404 || (status == 400 && "model" in b) -> LlmError.BAD_MODEL
            status >= 500 -> LlmError.SERVER
            else -> LlmError.OTHER
        }
    }
}

data class Product(val name: String, val ingredients: String)

object OpenFoodFacts {
    private val barcode = Regex("[0-9]{6,14}")

    fun isBarcode(code: String) = barcode.matches(code)

    fun url(code: String, language: String): String {
        require(isBarcode(code))
        val lang = language.filter { it in 'a'..'z' }.take(2).ifEmpty { "en" }
        return "https://world.openfoodfacts.org/api/v2/product/$code.json" +
            "?fields=product_name,product_name_$lang,ingredients_text,ingredients_text_$lang,ingredients_text_en"
    }

    /** Null when the product is unknown; ingredients may be empty. */
    fun parse(body: String, language: String): Product? = runCatching {
        val root = Json.parseToJsonElement(body) as JsonObject
        if ((root["status"] as? JsonPrimitive)?.content == "0") return null
        val p = root["product"] as? JsonObject ?: return null
        fun field(vararg names: String) = names.firstNotNullOfOrNull { n ->
            (p[n] as? JsonPrimitive)?.content?.trim()?.takeIf { it.isNotEmpty() }
        }.orEmpty()
        Product(
            name = field("product_name_$language", "product_name"),
            ingredients = field("ingredients_text_$language", "ingredients_text", "ingredients_text_en"),
        )
    }.getOrNull()
}
