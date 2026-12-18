package io.github.makolay322.prayer.domain

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.DecodeSequenceMode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeToSequence
import java.io.InputStream
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Locale
import kotlin.random.Random

/** One entry, already reduced to the Arabic original plus the single translation the UI needs. */
data class Hadith(
    /** "bukhari:6018" */
    val id: String,
    val topics: List<String>,
    val arabic: String,
    /** Translation in the UI language (English if missing); empty when the UI language is Arabic. */
    val translation: String,
) {
    val collection: String get() = id.substringBefore(':')
    val number: String get() = id.substringAfter(':', "")

    /** What to show as the main text. */
    val text: String get() = translation.ifBlank { arabic }
}

@Serializable
private data class RawHadith(
    val id: String,
    val topics: List<String> = emptyList(),
    val ar: String,
    val t: Map<String, String> = emptyMap(),
)

object Topics {
    val all = listOf(
        "general", "repentance", "fasting", "ramadan", "night_prayer", "qadr", "dua", "salawat",
        "charity", "hajj_arafah", "eid", "ashura", "friday", "quran", "parents", "kindness",
    )
}

object HadithData {
    const val ASSET = "hadiths.json"
    private val json = Json { ignoreUnknownKeys = true }

    /** Key into the asset's translation map for a locale; "ar" means "show the original". */
    fun languageKey(locale: Locale): String = when (val lang = locale.language) {
        "pt" -> "pt-BR"
        "zh" -> "zh-CN"
        "in" -> "id"
        "ar", "tr", "en", "de", "es", "fr", "ru", "id", "hi", "ja" -> lang
        else -> "en"
    }

    /** Streams the array entry by entry so ~1000 entries with eleven translations never sit in memory at once. */
    @OptIn(ExperimentalSerializationApi::class)
    fun parse(input: InputStream, languageKey: String): List<Hadith> =
        json.decodeToSequence(input, RawHadith.serializer(), DecodeSequenceMode.ARRAY_WRAPPED)
            .map { raw ->
                val translation = if (languageKey == "ar") "" else raw.t[languageKey] ?: raw.t["en"] ?: ""
                Hadith(raw.id, raw.topics, raw.ar, translation)
            }
            .toList()
}

object HadithSelector {
    /** Topics to prefer on a date; empty means no preference. Specific days beat Ramadan, which beats Friday. */
    fun topicsFor(date: LocalDate, hijriOffset: Int, includeKandil: Boolean): List<String> {
        val special = HijriCalendar.upcoming(date, hijriOffset, includeKandil).firstOrNull { it.date == date }
        if (special != null) return topicsFor(special.type)
        if (HijriCalendar.hijri(date, hijriOffset).month == 9) return listOf("ramadan", "fasting", "quran", "charity")
        if (date.dayOfWeek == DayOfWeek.FRIDAY) return listOf("friday", "salawat")
        return emptyList()
    }

    fun topicsFor(type: SpecialDayType): List<String> = when (type) {
        SpecialDayType.NEW_YEAR -> listOf("repentance", "general")
        SpecialDayType.ASHURA -> listOf("ashura", "fasting")
        SpecialDayType.MAWLID -> listOf("salawat", "kindness", "dua")
        SpecialDayType.THREE_MONTHS -> listOf("fasting", "repentance", "dua")
        SpecialDayType.RAGHAIB, SpecialDayType.MIRAJ, SpecialDayType.BARAAH ->
            listOf("repentance", "night_prayer", "dua", "fasting")
        SpecialDayType.RAMADAN -> listOf("ramadan", "fasting")
        SpecialDayType.QADR -> listOf("qadr", "night_prayer", "dua", "repentance")
        SpecialDayType.EID_FITR -> listOf("eid", "charity", "kindness")
        SpecialDayType.ARAFAH -> listOf("hajj_arafah", "dua", "fasting")
        SpecialDayType.EID_ADHA -> listOf("eid", "hajj_arafah", "kindness")
    }

    /** Entries matching any of [topics]; all entries when nothing matches. */
    fun pool(all: List<Hadith>, topics: List<String>): List<Hadith> {
        if (topics.isEmpty()) return all
        return all.filter { h -> h.topics.any { it in topics } }.ifEmpty { all }
    }

    /** Stable for a whole day and different on consecutive days. */
    fun ofTheDay(all: List<Hadith>, date: LocalDate, topics: List<String>): Hadith? {
        val pool = pool(all, topics)
        if (pool.isEmpty()) return null
        val mixed = date.toEpochDay() * 7919 // a prime stride walks the pool without short cycles
        return pool[Math.floorMod(mixed, pool.size.toLong()).toInt()]
    }

    /** For greeting cards: matching topics, short enough to read on an image when possible. */
    fun forCard(all: List<Hadith>, topics: List<String>, maxChars: Int = 360): List<Hadith> {
        val pool = pool(all, topics)
        return pool.filter { it.text.length <= maxChars }.ifEmpty { pool }
    }

    /**
     * Picks one hadith for a greeting card. On special occasions ([preferSpecial] = true),
     * chooses from the topic-matched pool ~50% of the time and from the general card pool
     * ~50% of the time. Otherwise keeps the deterministic topic-pool selection.
     */
    fun pickForCard(
        all: List<Hadith>,
        topics: List<String>,
        seed: Long,
        preferSpecial: Boolean = topics.isNotEmpty(),
        maxChars: Int = 360,
        random: Random = Random(seed),
    ): Hadith? {
        val topicPool = forCard(all, topics, maxChars)
        if (topicPool.isEmpty()) return null
        if (!preferSpecial) {
            return topicPool[Math.floorMod(seed, topicPool.size.toLong()).toInt()]
        }
        val pool = if (random.nextBoolean()) topicPool else forCard(all, emptyList(), maxChars)
        return pool[random.nextInt(pool.size)]
    }
}
