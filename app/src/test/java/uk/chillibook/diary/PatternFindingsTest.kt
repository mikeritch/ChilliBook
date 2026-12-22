package uk.chillibook.diary

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class PatternFindingsTest {
    private val start = LocalDate.of(2026, 10, 5)
    private val dates = (0L..9L).map { start.plusDays(it) }
    private val index = PatternIndex(Diary(days = dates.mapIndexed { i, date ->
        Day(date.toString(), work = if (i == 8) null else i < 4)
    }, checks = dates.flatMapIndexed { i, date ->
        listOf(Check(date.toString(), "am", 3), Check(date.toString(), "pm", when (i) {
            9 -> null
            in 4..7 -> 3
            else -> 0
        }))
    }))

    @Test fun onlyExplicitWorkAnswersWithPairedReadingsCountAndDirectionCanReverse() {
        val groups = index.workComparison(index.energyDays(start, dates.last()))
        assertEquals(listOf(4, 4), groups.map { it.days.size })
        assertEquals(groups, equalStarts(groups, 3))
        assertNull(workFinding(equalStarts(groups, 2)))
        assertEquals(listOf(4, 0), groups.map { it.hits })
        assertTrue(workFinding(groups)!!.endsWith("on workdays than on days off."))
        assertTrue(workFinding(groups.reversed())!!.endsWith("on days off than on workdays."))
        assertNull(workFinding(index.workComparison(index.energyDays(start, dates[6]))))
    }

    @Test fun secondMorningNeedsMatchedDaysAndStaysInsideTheChosenDates() {
        val rows = index.energyDays(start, dates[4])
        assertEquals(listOf(3, 3, 3, null, null), rows.map { it.second })
        val late = rows.map { it.copy(pm = 3, second = it.second?.let { 1 }) }
        assertEquals(late.take(3), delayedDips(late))
        assertTrue(delayedDips(late.drop(1)).isEmpty())
        assertTrue(followUpFinding(late).contains("two mornings later"))
        assertTrue(followUpFinding(late.drop(1)).contains("enough entries"))
        assertTrue(followUpFinding(rows).contains("that evening"))
    }

    @Test fun longerPeriodsChangeDirectionWithTheDataAndRequireCoverage() {
        val days = (0L..89L).map { EnergyDay(start.plusDays(it), null, if (it < 45) 3 else 1, null, null) }
        assertTrue(eveningTrend(days)!!.note.contains("more often"))
        assertTrue(eveningTrend(days.map { it.copy(pm = 4 - it.pm!!) })!!.note.contains("less often"))
        assertNull(eveningTrend(days.map { if (it.pm == 1) it.copy(pm = null) else it }))
    }

    @Test fun stepsUseFollowingMorningAndSleepUsesWakeDateWithZeroDistinctFromMissing() {
        val rows = index.energyDays(start, dates.last())
        val readings = dates.mapIndexed { i, date ->
            WearableReading(date.toString(), steps = i.takeUnless { i == 2 }, sleepMinutes = 360 + i)
        }
        val steps = wearableFinding(rows, readings, false)
        assertEquals(8, steps.groups.sumOf { it.days.size })
        assertEquals(start, steps.groups.last().days.first().date)
        assertEquals(10, wearableFinding(rows, readings, true).groups.sumOf { it.days.size })
    }
}
