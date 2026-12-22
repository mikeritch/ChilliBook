package uk.chillibook.diary

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class MonthReflectionTest {
    private val start = LocalDate.of(2026, 11, 25)
    private val days = (0..27).map {
        EnergyDay(start.plusDays(it.toLong()), if (it < 21) 2 else 1,
            if (it == 22 || it == 25) 3 else 1, null, null)
    }

    @Test fun onlyExplicitDaysOffSupportTheLastWeekComparison() {
        fun story(off: Boolean?) = PatternIndex(Diary(days = days.mapIndexed { i, day ->
            Day(day.date.toString(), work = if (i in listOf(23, 24)) off else true)
        })).monthReflection(days)!!.paragraphs.single()
        assertTrue(story(false).contains("even on days off"))
        assertFalse(story(null).contains("days off"))
    }

    @Test fun brighterRestsFollowEarlierLowerRatingsAndLinkOnlyThoseDates() {
        val entries = listOf(7, 12, 17, 22, 25).map { i ->
            ActivityEntry(date = days[i].date.toString(), restKind = if (i == 25) "Nap" else "Rest",
                restEnergy = if (i < 21) "Lower" else "Higher")
        }
        val index = PatternIndex(Diary(activities = entries))
        val steady = days.mapIndexed { i, day -> day.copy(am = 2, pm = if (i < 21 && i % 7 == 0) 3 else day.pm) }
        val story = index.monthReflection(steady)!!
        assertEquals(listOf(days[22].date, days[25].date), story.dates)
        assertTrue(story.paragraphs.single().contains("Thursday and again after Sunday’s nap"))
        assertNotNull(story.question)
        assertNull(index.monthReflection(days.take(27)))
        assertNull(index.monthReflection(steady.map { it.copy(pm = 1) }))
        assertNull(PatternIndex(Diary(activities = entries.map {
            it.copy(restEnergy = "Higher")
        })).monthReflection(steady))
    }

    @Test fun recoveryNeedsMatchedMorningsAndAnExplicitComparison() {
        fun story(other: Boolean?, recovery: Int?) = PatternIndex(Diary(days = days.mapIndexed { i, day ->
            Day(day.date.toString(), social = if (i % 4 == 0) true else other)
        })).monthReflection(days.mapIndexed { i, day ->
            day.copy(am = 2, pm = 2, next = if (i % 4 == 0) 1 else 3, second = if (i % 4 == 0) recovery else 4)
        })
        assertTrue(story(false, 2)!!.paragraphs.single().contains("second morning"))
        assertEquals(listOf(days[20].date, days[24].date), story(false, 2)!!.dates)
        assertTrue(story(false, null)!!.dates.isEmpty())
        assertFalse(story(false, null)!!.paragraphs.single().contains("second morning"))
        assertFalse(story(false, 0)!!.paragraphs.single().contains("second morning"))
        assertNull(story(null, 2))
    }
}
