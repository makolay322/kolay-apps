package io.github.makolay322.prayer.data

import android.content.Context
import io.github.makolay322.prayer.domain.Cities
import io.github.makolay322.prayer.domain.City
import io.github.makolay322.prayer.domain.Hadith
import io.github.makolay322.prayer.domain.HadithData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Locale

/** Bundled files, parsed off the main thread on first use and kept in memory. */
object AssetData {
    private val lock = Mutex()
    private var hadithLanguage: String? = null
    private var hadiths: List<Hadith> = emptyList()
    private var cities: List<City>? = null

    suspend fun hadiths(context: Context, locale: Locale): List<Hadith> = lock.withLock {
        val language = HadithData.languageKey(locale)
        if (language != hadithLanguage) {
            hadiths = withContext(Dispatchers.IO) {
                runCatching { context.assets.open(HadithData.ASSET).use { HadithData.parse(it, language) } }
                    .getOrDefault(emptyList())
            }
            hadithLanguage = language
        }
        hadiths
    }

    suspend fun cities(context: Context): List<City> = lock.withLock {
        cities ?: withContext(Dispatchers.IO) { context.assets.open(Cities.ASSET).use { Cities.parse(it) } }
            .also { cities = it }
    }
}
