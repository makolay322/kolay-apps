package io.github.makolay322.haber

import java.text.Normalizer
import java.util.concurrent.TimeUnit

private val marks = Regex("\\p{M}+")
private val words = Regex("[\\p{L}\\p{N}]+")
private val alert = Regex("^(son dakika|flas haber|breaking news)\\s+")
private val bait = Regex("inanamayacaksiniz|bakin ne|iste o|sok gelisme|tiklayin|won t believe|click here")
private val numbers = Regex("\\d+")

internal fun normalizedTitle(title: String): String {
    val clean = Normalizer.normalize(searchable(title), Normalizer.Form.NFD).replace(marks, "")
    return words.findAll(clean).joinToString(" ") { it.value }.replaceFirst(alert, "")
}

internal data class StoryGroup(val main: Headline, val members: List<Headline>) {
    val publishers = members.flatMap { it.publishers.split(',') }.distinct()
    val seen = members.any { it.seen }
    val image = members.firstNotNullOfOrNull { it.image }
    val savedId = members.firstOrNull { it.saved }?.id
}

private class Topic(val first: Headline, val title: String, val tokens: Set<String>) {
    val rows = mutableListOf(first)
    private val figures = numbers.findAll(title).map { it.value }.toList()

    fun matches(row: Headline, text: String, other: Set<String>): Boolean {
        if (first.published - row.published > TimeUnit.HOURS.toMillis(48)) return false
        if (title == text) return true
        if (minOf(tokens.size, other.size) < 4) return false
        val common = tokens.count { it in other }
        val union = tokens.size + other.size - common
        return common * 100 >= 68 * union && figures == numbers.findAll(text).map { it.value }.toList()
    }
}

// Canonical URLs are unique in Room. Match only against a cluster's newest headline
// so a chain of increasingly different headlines cannot merge unrelated events.
internal fun cluster(rows: List<Headline>): List<StoryGroup> {
    val index = mutableMapOf<String, MutableList<Topic>>()
    val topics = mutableListOf<Topic>()
    for (row in rows.sortedByDescending { it.published }) {
        val title = normalizedTitle(row.title)
        val tokens = title.split(' ').filter { it.length > 1 }.toSet()
        // At 68% Jaccard at least one of the longest 1/3 + 1 tokens must be shared.
        val keys = tokens.sortedByDescending { it.length }.take(tokens.size / 3 + 1)
        val match = if (tokens.size < 3) null else keys.asSequence()
            .flatMap { index[it].orEmpty() }.distinct().firstOrNull { it.matches(row, title, tokens) }
        if (match != null) {
            match.rows += row
        } else {
            val topic = Topic(row, title, tokens)
            topics += topic
            if (tokens.size >= 3) tokens.forEach { index.getOrPut(it) { mutableListOf() } += topic }
        }
    }
    return topics.map { StoryGroup(it.first, it.rows) }
}

internal const val SOURCE_LIMIT = 12

// Penalties are expressed in minutes of freshness.
internal fun score(group: StoryGroup, now: Long): Long {
    val row = group.main
    val title = normalizedTitle(row.title)
    var value = -TimeUnit.MILLISECONDS.toMinutes((now - row.published).coerceAtLeast(0))
    if (title.length < 24 || title.count { it == ' ' } < 3) value -= 90
    if (row.excerptLength < 40) value -= 30
    if (bait.containsMatchIn(title) || "!!" in row.title || "??" in row.title) value -= 180
    value -= 45 * (group.members.size - group.publishers.size).coerceAtLeast(0)
    return value
}

private data class Candidate(val group: StoryGroup, val base: Long)

internal fun rank(
    groups: List<StoryGroup>,
    now: Long,
    limit: Int = SOURCE_LIMIT,
): List<StoryGroup> {
    val result = mutableListOf<StoryGroup>()
    val counts = mutableMapOf<String, Int>()
    val categories = mutableMapOf<String, Int>()
    // Only the best remaining item per publisher/category can win each round.
    for (seen in listOf(false, true)) {
        val queues = groups.asSequence().filter { it.seen == seen }
            .map { Candidate(it, score(it, now)) }
            .sortedByDescending { it.base }
            .groupBy { it.group.publishers.first() to it.group.main.category }
            .mapValues { ArrayDeque(it.value) }.toMutableMap()
        while (queues.isNotEmpty()) {
            val (key, queue) = queues.maxBy { (key, queue) ->
                val (source, category) = key
                val last = result.lastOrNull()
                queue.first().base - 35 * counts.getOrDefault(source, 0) -
                    15 * categories.getOrDefault(category, 0) -
                    (if (last?.publishers?.first() == source) 90 else 0) -
                    (if (last?.main?.category == category) 45 else 0)
            }
            val (source, category) = key
            val used = counts.getOrDefault(source, 0)
            if (used < limit) {
                result += queue.removeFirst().group
                counts[source] = used + 1
                categories[category] = categories.getOrDefault(category, 0) + 1
            }
            if (queue.isEmpty() || used + 1 >= limit) queues.remove(key)
        }
    }
    return result
}
