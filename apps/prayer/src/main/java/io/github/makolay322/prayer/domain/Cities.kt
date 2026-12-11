package io.github.makolay322.prayer.domain

import java.io.InputStream
import java.text.Normalizer
import kotlin.math.cos

/** A row of assets/cities.tsv (derived from Natural Earth populated places, public domain). */
data class City(
    val name: String,
    val country: String,
    val lat: Double,
    val lon: Double,
    val zone: String,
    private val localized: List<String>,
) {
    /** Name in the UI language, falling back to the English one. */
    fun displayName(language: String): String {
        val i = LANGUAGES.indexOf(if (language == "in") "id" else language)
        return localized.getOrNull(i)?.takeIf { it.isNotBlank() } ?: name
    }

    fun matches(foldedQuery: String): Boolean =
        fold(name).startsWith(foldedQuery) || localized.any { it.isNotEmpty() && fold(it).startsWith(foldedQuery) }

    companion object {
        /** Column order of the localized names in the file. */
        val LANGUAGES = listOf("tr", "es", "pt", "de", "fr", "ru", "ar", "hi", "id", "zh", "ja")

        /** Case- and accent-insensitive form, with the Turkish dotted/dotless i folded to plain i. */
        fun fold(s: String): String =
            Normalizer.normalize(s.replace('İ', 'I').replace('ı', 'i'), Normalizer.Form.NFD)
                .replace(Regex("\\p{Mn}+"), "")
                .lowercase(java.util.Locale.ROOT)
    }
}

object Cities {
    const val ASSET = "cities.tsv"

    fun parse(input: InputStream): List<City> =
        input.bufferedReader().useLines { lines ->
            lines.mapNotNull { line ->
                val c = line.split('\t')
                if (c.size < 5) return@mapNotNull null
                City(c[0], c[1], c[2].toDouble(), c[3].toDouble(), c[4], c.drop(5))
            }.toList()
        }

    /** The file is sorted by population, so the first matches are the most likely ones. */
    fun search(all: List<City>, query: String, limit: Int = 30): List<City> {
        val q = City.fold(query.trim())
        if (q.isEmpty()) return all.take(limit)
        return all.asSequence().filter { it.matches(q) }.take(limit).toList()
    }

    /** Nearest listed city within roughly [maxKm]; used only to label a GPS position. */
    fun nearest(all: List<City>, lat: Double, lon: Double, maxKm: Double = 150.0): City? {
        val k = cos(Math.toRadians(lat))
        var best: City? = null
        var bestD = Double.MAX_VALUE
        for (c in all) {
            val dy = (c.lat - lat) * 111.2
            var dLon = c.lon - lon
            if (dLon > 180) dLon -= 360
            if (dLon < -180) dLon += 360
            val dx = dLon * 111.2 * k
            val d = dx * dx + dy * dy
            if (d < bestD) {
                bestD = d
                best = c
            }
        }
        return best?.takeIf { bestD <= maxKm * maxKm }
    }
}
