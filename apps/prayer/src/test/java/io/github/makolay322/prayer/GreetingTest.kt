package io.github.makolay322.prayer

import io.github.makolay322.prayer.cards.Greeting
import io.github.makolay322.prayer.cards.Occasion
import io.github.makolay322.prayer.cards.greeting
import io.github.makolay322.prayer.domain.HijriCalendar
import io.github.makolay322.prayer.domain.SpecialDayType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class GreetingTest {
    private fun at(date: LocalDate, hour: Long, offset: Int = 0, kandil: Boolean = true) =
        greeting(date, hour, 5, 19, offset, kandil)

    private fun date(month: Int, day: Int) = HijriCalendar.gregorian(1447, month, day, 0)

    @Test fun thursdayChangesAtMaghrib() {
        val thursday = LocalDate.of(2026, 1, 8)
        assertEquals(Occasion.GENERAL, at(thursday, 18).occasion)
        assertEquals(Occasion.FRIDAY, at(thursday, 19).occasion)
        assertEquals(Occasion.FRIDAY, at(thursday.plusDays(1), 12).occasion)
    }

    @Test fun raghaibLastsUntilFajrAndRespectsPreferenceAndOffset() {
        val night = HijriCalendar.eventsOfYear(1447, 1, true).single { it.type == SpecialDayType.RAGHAIB }.date
        val combined = Greeting(Occasion.KANDIL, true)
        assertEquals(Occasion.GENERAL, at(night, 18, 1).occasion)
        assertEquals(combined, at(night, 19, 1))
        assertEquals(combined, at(night.plusDays(1), 4, 1))
        assertEquals(Occasion.FRIDAY, at(night.plusDays(1), 5, 1).occasion)
        assertEquals(Occasion.FRIDAY, at(night, 19, 1, false).occasion)
    }

    @Test fun fridayCoincidesWithRamadanAndEid() {
        val firstFriday = date(9, 1).with(java.time.temporal.TemporalAdjusters.nextOrSame(DayOfWeek.FRIDAY))
        assertEquals(Greeting(Occasion.RAMADAN, true), at(firstFriday, 12))
        val fridayOfEid = (0L..3L).map { date(12, 10).plusDays(it) }
            .first { it.dayOfWeek == DayOfWeek.FRIDAY }
        assertEquals(Greeting(Occasion.EID, true), at(fridayOfEid, 12))
    }

    @Test fun ramadanAndBothFeasts() {
        assertEquals(Occasion.RAMADAN, at(date(9, 26), 12).occasion)
        assertEquals(Occasion.KANDIL, at(date(9, 26), 19, kandil = false).occasion)
        for (start in listOf(date(10, 1), date(12, 10))) {
            assertEquals(Occasion.EVE, at(start.minusDays(1), 12).occasion)
            assertEquals(Occasion.EID, at(start.minusDays(1), 19).occasion)
            for (day in 0L..2L) {
                val d = start.plusDays(day)
                assertEquals(Greeting(Occasion.EID, d.dayOfWeek == DayOfWeek.FRIDAY), at(d, 12))
            }
        }
        assertEquals(Occasion.EID, at(date(12, 13), 12).occasion)
    }
}
