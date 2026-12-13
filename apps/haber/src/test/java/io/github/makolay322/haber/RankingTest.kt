package io.github.makolay322.haber

import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.TimeUnit

class RankingTest {
    private val now = TimeUnit.DAYS.toMillis(5)
    private val news = Headline(
        1, "İzmir’de yeni şehir hastanesi bugün açıldı", now, false, false,
        "A", "Gündem", null, 120, "https://example.org/a",
    )
    private fun group(row: Headline) = StoryGroup(row, listOf(row))

    @Test fun normalizedTurkishAndSimilarTitlesFormOneGroupWithDistinctSources() {
        val copy = news.copy(id = 2, title = "SON DAKİKA: IZMIR'DE YENİ ŞEHİR HASTANESİ BUGÜN AÇILDI!")
        val other = news.copy(
            id = 3, publishers = "B,C", title = "Bugün İzmir’de yeni şehir hastanesi açıldı törenle",
            image = "https://example.org/image", seen = true, saved = true,
        )
        val event = cluster(listOf(news, copy, other)).single()
        assertEquals(listOf("A", "B", "C"), event.publishers)
        assertEquals(other.image, event.image)
        assertTrue(event.seen)
        assertEquals(other.id, event.savedId)
    }

    @Test fun unrelatedHeadlinesDifferentNumbersRecurringEventsAndShortTitlesStaySeparate() {
        val short = news.copy(title = "Piyasalarda bugün")
        val race = news.copy(title = "İstanbul maratonuna 400 sporcu katıldı ve yarış tamamlandı")
        val rows = listOf(
            news, news.copy(title = "İzmir'de bugün rüzgar etkisini artıracak"),
            news.copy(published = now - TimeUnit.DAYS.toMillis(3)),
            short, short, race, race.copy(title = race.title.replace("400", "500")),
        )
        assertEquals(rows.size, cluster(rows).size)
    }

    @Test fun qualityAndFreshnessPenaltiesAreMeasuredInMinutes() {
        val best = score(group(news), now)
        assertEquals(best - 60, score(group(news.copy(published = now - 3_600_000)), now))
        assertEquals(best - 90, score(group(news.copy(title = "Kısa")), now))
        assertEquals(best - 30, score(group(news.copy(excerptLength = 12)), now))
        assertEquals(best - 180, score(group(news.copy(title = "Bakın ne oldu bu akşam İstanbul’da")), now))
        assertEquals(best - 45, score(StoryGroup(news, listOf(news, news)), now))
    }

    @Test fun categoryAndPublisherRotationReadDemotionAndLimit() {
        val rows = listOf(
            news, news.copy(id = 2), news.copy(id = 3, publishers = "B"),
            news.copy(id = 4, publishers = "C", category = "Spor", published = now - 60_000),
            news.copy(id = 5, publishers = "D", seen = true),
            news.copy(id = 6, publishers = "E", published = now - 86_400_000),
        )
        val result = rank(rows.map(::group), now)
        assertEquals(listOf(1L, 4L, 3L, 2L, 6L, 5L), result.map { it.main.id })
        assertEquals(1, rank(rows.map(::group), now, 1).count { it.publishers.first() == "A" })
        assertEquals(SOURCE_LIMIT, rank(List(40) { group(news) }, now).size)
    }
}
