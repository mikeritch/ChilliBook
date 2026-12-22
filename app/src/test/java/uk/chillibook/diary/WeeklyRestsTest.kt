package uk.chillibook.diary

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class WeeklyRestsTest {
    private val start = LocalDate.of(2026, 11, 1)
    private val week = listOf(4, 3, 2, 1, 0, null, null).mapIndexed { i, pm ->
        EnergyDay(start.plusDays(i.toLong()), 1, pm, if (i < 6) 1 else null, null)
    }

    private fun rest(i: Int) = ActivityEntry(date = week[i].date.toString(), restKind = "Rest",
        restPeriod = "Afternoon", restEnergy = "Higher")

    private fun index(vararg entries: ActivityEntry) = PatternIndex(Diary(activities = entries.toList()))

    @Test fun distinctDatesAndEveryRestMatter() {
        assertNull(index(rest(0), rest(0)).weeklyRests(week))
        val records = index(rest(1).copy(restKind = "Nap"), rest(0), rest(2))
        assertNull(records.weeklyRests(week.take(6)))
        assertEquals(WeeklyRests(week.take(3).map { it.date }, true, true, true, true),
            records.weeklyRests(week.reversed()))

        val legacy = ActivityEntry(date = week[1].date.toString(), tags = setOf("Quiet rest"))
        assertEquals(WeeklyRests(week.take(2).map { it.date }, true, false, false, true),
            index(rest(0), legacy, rest(0).copy(restEnergy = "Lower")).weeklyRests(week))
    }

    @Test fun tiesGapsAndTooFewComparisonsPreventClaims() {
        val records = index(rest(0), rest(1))
        assertFalse(records.weeklyRests(week.map { it.copy(pm = 3) })!!.bestEvenings)
        assertFalse(records.weeklyRests(week.map { it.copy(pm = it.pm?.takeUnless { p -> p == 0 }) })!!.bestEvenings)
        assertFalse(index(rest(0), rest(1), rest(2), rest(3)).weeklyRests(week)!!.bestEvenings)
        val ending = index(rest(0), rest(6)).weeklyRests(week)!!
        assertFalse(ending.bestEvenings)
        assertFalse(ending.nextMorningsLow)
    }
}
