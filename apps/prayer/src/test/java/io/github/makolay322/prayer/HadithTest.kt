package io.github.makolay322.prayer

import io.github.makolay322.prayer.domain.Hadith
import io.github.makolay322.prayer.domain.HadithData
import io.github.makolay322.prayer.domain.HadithSelector
import io.github.makolay322.prayer.domain.SpecialDayType
import io.github.makolay322.prayer.domain.Topics
import java.io.File
import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HadithTest {
    private val asset = File("src/main/assets/hadiths.json")

    private fun load(lang: String) = asset.inputStream().use { HadithData.parse(it, lang) }

    @Test
    fun fullAssetHas503EntriesInEveryLanguage() {
        for (key in listOf("tr", "en", "de", "es", "fr", "pt-BR", "ru", "id", "hi", "zh-CN", "ja")) {
            val all = load(key)
            assertEquals(503, all.size)
            assertTrue("$key has empty translation", all.all { it.translation.isNotBlank() })
            assertTrue(all.all { it.arabic.isNotBlank() })
        }
    }

    @Test
    fun arabicKeyShowsOriginalOnly() {
        val all = load("ar")
        assertTrue(all.all { it.translation.isEmpty() })
        assertTrue(all.all { it.text == it.arabic })
    }

    @Test
    fun idsHaveKnownCollectionsAndTopicsAreKnown() {
        val all = load("en")
        assertTrue(all.all { it.collection in setOf("bukhari", "muslim", "tirmidhi") })
        assertTrue(all.all { h -> h.topics.all { it in Topics.all } })
        assertEquals(all.size, all.map { it.id }.toSet().size)
    }

    @Test
    fun languageKeyMapping() {
        assertEquals("pt-BR", HadithData.languageKey(Locale("pt", "BR")))
        assertEquals("zh-CN", HadithData.languageKey(Locale.SIMPLIFIED_CHINESE))
        assertEquals("id", HadithData.languageKey(Locale("in")))
        assertEquals("ar", HadithData.languageKey(Locale("ar")))
        assertEquals("en", HadithData.languageKey(Locale("sw")))
    }

    @Test
    fun ofTheDayIsStableAndChangesDaily() {
        val all = load("en")
        val d = LocalDate.of(2026, 12, 11)
        assertEquals(HadithSelector.ofTheDay(all, d, emptyList()), HadithSelector.ofTheDay(all, d, emptyList()))
        assertNotEquals(HadithSelector.ofTheDay(all, d, emptyList()), HadithSelector.ofTheDay(all, d.plusDays(1), emptyList()))
    }

    @Test
    fun specialDaysPreferTheirTopics() {
        val all = load("en")
        val topics = HadithSelector.topicsFor(SpecialDayType.ASHURA)
        val pick = HadithSelector.ofTheDay(all, LocalDate.of(2026, 6, 25), topics)!!
        assertTrue(pick.topics.any { it in topics })
        assertTrue(HadithSelector.pool(all, listOf("no_such_topic")).size == all.size)
    }

    @Test
    fun fridayAndRamadanTopics() {
        val friday = LocalDate.of(2026, 12, 11)
        assertEquals(java.time.DayOfWeek.FRIDAY, friday.dayOfWeek)
        assertTrue("friday" in HadithSelector.topicsFor(friday, 0, true))
        val inRamadan = LocalDate.of(2027, 2, 20)
        assertTrue("ramadan" in HadithSelector.topicsFor(inRamadan, 0, true))
        assertTrue(HadithSelector.topicsFor(LocalDate.of(2026, 12, 9), 0, true).isEmpty())
    }

    @Test
    fun cardPoolPrefersShortTexts() {
        val all = load("en")
        val short = HadithSelector.forCard(all, emptyList(), 200)
        assertTrue(short.isNotEmpty())
        assertTrue(short.all { it.text.length <= 200 })
    }

    @Test
    fun fallbackToEnglishWhenLanguageMissing() {
        val json = """[{"id":"bukhari:1","topics":[],"ar":"x","t":{"en":"hello"}}]"""
        val r = HadithData.parse(json.byteInputStream(), "de")
        assertEquals("hello", r.single().translation)
        val h: Hadith = r.single()
        assertEquals("1", h.number)
    }
}
