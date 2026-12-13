package io.github.makolay322.haber

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import java.io.InputStream
import java.time.Instant
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

internal fun catalog(input: InputStream): List<Source> {
    val groups = Jsoup.parse(input, "UTF-8", "", Parser.xmlParser()).select("body > outline")
    return groups.flatMap { group ->
        group.children().map { entry ->
            val url = entry.attr("xmlUrl").toHttpUrl()
            require(url.isHttps && url.username.isEmpty() && url.password.isEmpty())
            Source(url.toString(), entry.attr("text"), group.attr("text"))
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
)

private val tracking = Regex("^(utm_|fbclid|gclid|mc_|ref$|ref_|cmpid|ocid|igshid|spm|source$|wt_)", RegexOption.IGNORE_CASE)

private fun canonical(url: HttpUrl): String {
    val normalized = url.newBuilder().fragment(null).scheme("https")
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
    DateTimeFormatter.ofPattern("EEE, d MMM yyyy HH:mm:ss z", Locale.US),
    DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US),
)

private fun published(text: String): Long? {
    if (text.isEmpty()) return null
    runCatching { Instant.parse(text).toEpochMilli() }.getOrNull()?.let { return it }
    return dateFormats.firstNotNullOfOrNull {
        runCatching { OffsetDateTime.parse(text, it).toInstant().toEpochMilli() }.getOrNull()
    }
}

private fun plain(text: String, limit: Int) =
    Jsoup.parseBodyFragment(text.take(12_000)).text().take(limit).trim()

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
        Entry(
            guid, url.toString(), canonical(url), title,
            plain(field("summary", "description", "content", "content:encoded"), 1600),
            published(field("published", "pubDate", "dc:date", "updated")),
        )
    }.toList()
    require(items.isEmpty() || entries.isNotEmpty())
    return entries
}
