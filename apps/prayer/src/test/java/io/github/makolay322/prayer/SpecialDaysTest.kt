package io.github.makolay322.prayer

import io.github.makolay322.prayer.domain.HijriCalendar
import io.github.makolay322.prayer.domain.SpecialDayType
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpecialDaysTest {
    @Test
    fun ramadan2027StartsInEarlyFebruary() {
        // 1 Ramadan 1448 AH is about 8 Feb 2027 (Umm al-Qura may differ from local sighting by a day).
        val ev = HijriCalendar.eventsOfYear(1448, 0, true).first { it.type == SpecialDayType.RAMADAN }
        assertTrue(ev.date >= LocalDate.of(2027, 2, 7) && ev.date <= LocalDate.of(2027, 2, 9))
    }

    @Test
    fun eidAdha2026IsLateMay() {
        val ev = HijriCalendar.eventsOfYear(1447, 0, true).first { it.type == SpecialDayType.EID_ADHA }
        assertTrue(ev.date >= LocalDate.of(2026, 5, 26) && ev.date <= LocalDate.of(2026, 5, 28))
    }

    @Test
    fun offsetShiftsDates() {
        val a = HijriCalendar.eventsOfYear(1448, 0, true).first { it.type == SpecialDayType.EID_FITR }
        val b = HijriCalendar.eventsOfYear(1448, 1, true).first { it.type == SpecialDayType.EID_FITR }
        assertEquals(a.date.plusDays(1), b.date)
    }

    @Test
    fun kandilCanBeHidden() {
        val all = HijriCalendar.eventsOfYear(1448, 0, true)
        val noKandil = HijriCalendar.eventsOfYear(1448, 0, false)
        assertEquals(12, all.size)
        assertTrue(noKandil.none { it.type.kandil })
        assertEquals(12 - 4, noKandil.size)
    }

    @Test
    fun nightEventsFallOnTheEveOfTheirHijriDay() {
        val mawlid = HijriCalendar.eventsOfYear(1448, 0, true).first { it.type == SpecialDayType.MAWLID }
        val h = HijriCalendar.hijri(mawlid.date.plusDays(1), 0)
        assertEquals(3, h.month)
        assertEquals(12, h.day)
    }

    @Test
    fun eventsAreSortedAndUpcomingStartsAtOrAfterToday() {
        val from = LocalDate.of(2026, 12, 11)
        val up = HijriCalendar.upcoming(from, 0, true)
        assertTrue(up.isNotEmpty())
        assertTrue(up.all { it.date >= from })
        assertEquals(up.sortedBy { it.date }, up)
        assertNotNull(HijriCalendar.next(from, 0, true))
        // within a year the next Ramadan and both Eids must show up
        val types = up.map { it.type }.toSet()
        assertTrue(SpecialDayType.RAMADAN in types && SpecialDayType.EID_FITR in types)
    }

    @Test
    fun hijriRoundTrip() {
        val d = LocalDate.of(2026, 12, 11)
        val h = HijriCalendar.hijri(d, 0)
        assertEquals(d, HijriCalendar.gregorian(h.year, h.month, h.day, 0))
        assertEquals(1448, HijriCalendar.hijri(LocalDate.of(2027, 3, 1), 0).year)
    }

    @Test
    fun raghaibIsThursdayEveOfFirstFridayOfRajab() {
        val r = HijriCalendar.eventsOfYear(1447, 0, true).first { it.type == SpecialDayType.RAGHAIB }
        assertEquals(java.time.DayOfWeek.THURSDAY, r.date.dayOfWeek)
    }
}
