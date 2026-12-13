package io.github.makolay322.haber

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser
import java.io.InputStream
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

internal fun catalog(input: InputStream): List<Source> {
    val groups = Jsoup.parse(input, "UTF-8", "", Parser.xmlParser()).select("body > outline")
    return groups.flatMap { group ->
        group.children().map { entry ->
            val url = entry.attr("xmlUrl").toHttpUrl()
            require(url.isHttps && url.username.isEmpty() && url.password.isEmpty())
            Source(url.toString(), entry.attr("text"), group.attr("text"), enabled = entry.attr("enabled") == "true")
        }
    }
}

internal data class Entry(
    val guid: String?,
    val link: String,
    val canonical: String,
    val title: String,
    val excerpt: String,
    val published: Long?,
    val image: String? = null,
)

private val tracking = Regex("^(utm_|fbclid|gclid|mc_|ref$|ref_|cmpid|ocid|igshid|spm|source$|wt_)", RegexOption.IGNORE_CASE)

private fun canonical(url: HttpUrl): String {
    val normalized = url.newBuilder().fragment(null).scheme("https")
        .port(if (url.port == HttpUrl.defaultPort(url.scheme)) 443 else url.port)
        .host(url.host.removePrefix("www."))
        .encodedPath(url.encodedPath.trimEnd('/').ifEmpty { "/" }).query(null)
    for (name in url.queryParameterNames.sorted()) {
        if (!tracking.containsMatchIn(name)) {
            url.queryParameterValues(name).forEach { normalized.addQueryParameter(name, it) }
        }
    }
    return normalized.build().toString()
}

private val dateFormats = listOf(
    DateTimeFormatter.RFC_1123_DATE_TIME,
    DateTimeFormatter.ofPattern("EEE, d MMM yyyy HH:mm:ss X", Locale.US),
    DateTimeFormatter.ofPattern("EEE, d MMM yyyy HH:mm:ss z", Locale.US),
    DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US),
)

private fun published(text: String): Long? {
    if (text.isEmpty()) return null
    runCatching { OffsetDateTime.parse(text).toInstant().toEpochMilli() }.getOrNull()?.let { return it }
    return dateFormats.firstNotNullOfOrNull {
        runCatching { ZonedDateTime.parse(text, it).toInstant().toEpochMilli() }.getOrNull()
    }
}

private fun plain(text: String, limit: Int) =
    Jsoup.parseBodyFragment(text.take(12_000)).text().take(limit).trim()

private fun thumbnail(item: Element, description: Element, base: HttpUrl): String? {
    fun imageUrl(raw: String): String? {
        if (raw.isBlank() || raw.length > 2048) return null
        return base.resolve(raw.trim())?.takeIf {
            it.isHttps && it.username.isEmpty() && it.password.isEmpty()
        }?.toString()
    }

    val fields = item.getAllElements()
    fun usable(node: Element) = listOf("width", "height").none {
        (node.attr(it).toIntOrNull() ?: 100) < 32
    }
    for (node in fields) {
        if (node.tagName().equals("media:thumbnail", true) && usable(node)) {
            imageUrl(node.attr("url"))?.let { return it }
        }
    }
    for (node in fields) {
        if (!usable(node)) continue
        val type = node.attr("type").lowercase()
        val raw = when (node.tagName().lowercase()) {
            "media:content" -> if (type.startsWith("image/") ||
                type.isEmpty() && node.attr("medium") in listOf("", "image")) node.attr("url") else continue
            "enclosure" -> if (type.startsWith("image/")) node.attr("url") else continue
            "link" -> if (node.attr("rel") == "enclosure" && type.startsWith("image/")) node.attr("href") else continue
            "image" -> node.attr("url").ifBlank { node.text() }
            "img" -> node.attr("src")
            else -> continue
        }
        imageUrl(raw)?.let { return it }
    }
    fun embedded(html: Element) = html.select("img[src]").firstNotNullOfOrNull {
        if (usable(it)) imageUrl(it.attr("src")) else null
    }
    embedded(description)?.let { return it }
    // A short summary can precede a separate HTML body containing the only image.
    return item.children().firstNotNullOfOrNull { node ->
        if (node.tagName().lowercase() !in listOf("content", "content:encoded")) return@firstNotNullOfOrNull null
        val html = node.text().take(12_000)
        if (html.contains("<img", ignoreCase = true)) embedded(Jsoup.parseBodyFragment(html)) else null
    }
}

// Parse XML as data only. No WebView, external entities or secondary downloads.
internal fun parseFeed(input: InputStream, base: HttpUrl): List<Entry> {
    val doc = Jsoup.parse(input, null, base.toString(), Parser.xmlParser())
    val root = requireNotNull(doc.children().firstOrNull())
    val container = when (root.tagName().lowercase()) {
        "rss" -> requireNotNull(root.children().firstOrNull { it.tagName().equals("channel", true) })
        "feed", "rdf:rdf" -> root
        else -> error("Unsupported feed")
    }
    val items = container.children().filter { it.tagName().lowercase() in listOf("item", "entry") }
    val entries = items.asSequence().take(100).mapNotNull { item ->
        val fields = item.children()
        fun field(vararg names: String) = names.firstNotNullOfOrNull { name ->
            fields.firstOrNull { it.tagName().equals(name, true) }?.text()?.ifBlank { null }
        }.orEmpty()
        val guid = field("guid", "id").take(2048).ifBlank { null }
        val link = fields.firstOrNull {
            it.tagName().equals("link", true) && it.attr("rel") in listOf("", "alternate")
        }
        val raw = link?.attr("href").orEmpty().ifBlank { link?.text().orEmpty() }
            .ifBlank { guid?.takeIf { it.startsWith("http://") || it.startsWith("https://") }.orEmpty() }
        val title = plain(field("title"), 500)
        if (title.isBlank() || raw.isBlank() || raw.length > 4096) return@mapNotNull null
        val url = base.resolve(raw) ?: return@mapNotNull null
        if (url.username.isNotEmpty() || url.password.isNotEmpty()) return@mapNotNull null
        val description = Jsoup.parseBodyFragment(
            field("summary", "description", "content", "content:encoded").take(12_000)
        )
        Entry(
            guid, url.toString(), canonical(url), title,
            description.text().take(1600).trim(),
            published(field("published", "pubDate", "dc:date", "updated")),
            thumbnail(item, description, base),
        )
    }.toList()
    require(items.isEmpty() || entries.isNotEmpty())
    return entries
}
