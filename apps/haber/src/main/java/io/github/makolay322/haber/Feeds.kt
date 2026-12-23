package io.github.makolay322.haber

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import java.text.Normalizer
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

internal data class Story(
    val source: Source, val url: String, val title: String, val summary: String,
    val image: String?, val time: Long
) {
    val words = normalize(title)
}

private val tr = Locale.forLanguageTag("tr")
private val punctuation = Regex("[^\\p{L}\\p{N}]+")
private fun normalize(title: String) = Normalizer.normalize(title, Normalizer.Form.NFC)
    .lowercase(tr).split(punctuation).filter(String::isNotEmpty)

private val tracking = setOf("fbclid", "gclid", "msclkid", "mc_cid", "mc_eid", "maca", "dclid")
internal fun cleanUrl(raw: String): String? {
    val url = raw.toHttpUrlOrNull() ?: return null
    if (url.username.isNotEmpty() || url.password.isNotEmpty()) return null
    return url.newBuilder().fragment(null).apply {
        url.queryParameterNames.filter { it.startsWith("utm_", true) || it.lowercase() in tracking }
            .forEach { removeAllQueryParameters(it) }
    }.build().toString()
}

private fun sameHeadline(a: Story, b: Story): Boolean {
    val x = a.words
    val y = b.words
    if (x == y) return x.size >= 4
    if (minOf(x.size, y.size) < 7 || x.take(2) != y.take(2)) return false
    if (x.filter { it.any(Char::isDigit) } != y.filter { it.any(Char::isDigit) }) return false
    // Allow reordering or a short addition, never a substituted name or verb.
    val small = if (x.size <= y.size) x else y
    val large = if (x.size <= y.size) y else x
    return small.size * 100 >= large.size * 88 && large.containsAll(small) &&
        small.last() == large.last()
}

internal fun timeline(items: List<Story>, current: Story?): List<Story> {
    // Keep the visible URL even when it drops out of a feed or a newer duplicate arrives.
    val pinned = current?.let { old -> items.firstOrNull { it.url == old.url } ?: old }
    return distinctStories(listOfNotNull(pinned) + items.sortedByDescending { it.time })
        .sortedByDescending { it.time }
}

internal fun distinctStories(items: List<Story>): List<Story> {
    val urls = hashSetOf<String>()
    val groups = mutableMapOf<String, MutableList<Story>>()
    return items.filter { item ->
        val group = groups.getOrPut(item.words.firstOrNull().orEmpty()) { mutableListOf() }
        urls.add(item.url) && group.none { sameHeadline(item, it) } && group.add(item)
    }
}

private val trailingUtc = Regex("\\s+Z$")
private fun timestamp(value: String): Long {
    val trimmed = value.trim()
    return runCatching {
        OffsetDateTime.parse(trimmed).toInstant().toEpochMilli()
    }.getOrElse {
        runCatching {
            val normalized = trimmed.replace(trailingUtc, " GMT")
            ZonedDateTime.parse(normalized, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli()
        }.getOrDefault(0L)
    }
}

internal fun parseFeed(source: Source, xml: String): List<Story> =
    Jsoup.parse(xml, source.url, Parser.xmlParser()).select("item, entry").mapNotNull { item ->
        val fields = item.children()
        fun field(vararg names: String) = names.firstNotNullOfOrNull { name ->
            fields.firstOrNull { it.tagName() == name }?.text()?.takeIf(String::isNotBlank)
        }.orEmpty()
        val link = fields.firstOrNull { it.tagName() == "link" && it.attr("rel") in listOf("", "alternate") }
            ?: return@mapNotNull null
        val url = cleanUrl(link.absUrl("href").ifEmpty { link.text() }) ?: return@mapNotNull null
        val title = Jsoup.parseBodyFragment(field("title")).text()
        if (title.isBlank()) return@mapNotNull null
        val body = Jsoup.parseBodyFragment(field("summary", "description", "content:encoded", "content"), url)
        val image = fields.firstOrNull {
            it.tagName() in listOf("media:content", "media:thumbnail", "enclosure") &&
                it.attr("type").let { type -> type.isEmpty() || type.startsWith("image/") }
        }?.absUrl("url") ?: body.selectFirst("img")?.absUrl("src")
        Story(source, url, title, body.text().take(700), image?.takeIf { it.startsWith("https://") },
            timestamp(field("published", "pubDate", "dc:date", "updated")))
    }
