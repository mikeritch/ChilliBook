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
        assertTrue(workFinding(groups)!!.startsWith("Most workdays ended with less energy"))
        assertTrue(workFinding(groups.reversed())!!.endsWith("On days off, you often had less energy by evening."))
        assertNull(workFinding(index.workComparison(index.energyDays(start, dates[6]))))
    }

    @Test fun secondMorningNeedsMatchedDaysAndStaysInsideTheChosenDates() {
        val rows = index.energyDays(start, dates[4])
        assertEquals(listOf(3, 3, 3, null, null), rows.map { it.second })
        val late = rows.map { it.copy(pm = 3, second = it.second?.let { 1 }) }
        assertEquals(late.take(3), delayedDips(late))
        assertTrue(delayedDips(late.drop(1)).isEmpty())
        assertTrue(followUpFinding(late).contains("two mornings later"))
        val mixed = late.toMutableList().apply { this[0] = first().copy(next = 1) }
        assertTrue(followUpFinding(mixed).contains("Sometimes it was low the first morning too."))
        assertTrue(followUpFinding(late.drop(1)).contains("enough entries"))
        assertTrue(followUpFinding(rows).contains("that evening"))
    }

    @Test fun longerPeriodsChangeDirectionWithTheDataAndRequireCoverage() {
        val days = (0L..89L).map { EnergyDay(start.plusDays(it), null, if (it < 45) 3 else 1, null, null) }
        val trend = energyTrend(days)!!
        assertTrue(trend.note.contains("more often"))
        assertEquals(listOf(0, 15, 30), trend.groups.map { it.hits })
        assertFalse(trend.note.contains("19 November"))
        assertTrue(energyTrend(days.map { it.copy(pm = 4 - it.pm!!) })!!.note.contains("less often"))
        assertNull(energyTrend(days.map { if (it.pm == 1) it.copy(pm = null) else it }))
    }

    @Test fun aWeekNamesTheActualPeakAndDoesNotInventMissingMornings() {
        val days = (0L..6L).map { EnergyDay(start.plusDays(it), if (it == 1L) null else 1,
            if (it == 1L) 3 else if (it == 2L) 1 else 0, null, null) }
        assertTrue(energyFinding(days).contains("evening for energy was Tuesday"))
        assertTrue(energyFinding(days).contains("every morning you recorded"))
        assertFalse(energyFinding(days.map { it.copy(pm = 1) }).contains("Tuesday"))
    }

    @Test fun finalWeekMustDifferFromAllEarlierWeeksWithEnoughReadings() {
        val days = (0L..27L).map { EnergyDay(start.plusDays(it), if (it >= 21L) 1 else 3, 2, null, null) }
        val trend = requireNotNull(energyTrend(days))
        assertTrue(trend.morning)
        assertEquals(listOf(0, 0, 0, 7), trend.groups.map { it.hits })
        assertNull(energyTrend(days.mapIndexed { i, d -> if (i in 7..13) d.copy(am = null) else d }))
        assertNull(energyTrend(days.mapIndexed { i, d -> if (i in 7..13) d.copy(am = 1) else d }))
    }

    @Test fun stepsUseFollowingMorningAndSleepUsesWakeDateWithZeroDistinctFromMissing() {
        val rows = index.energyDays(start, dates.last())
        val readings = dates.mapIndexed { i, date ->
            WearableReading(date.toString(), steps = i.takeUnless { i == 2 }, sleepMinutes = 360 + i)
        }
        val steps = wearableFinding(rows, readings, false)
        assertTrue(steps.note.contains("any of these mornings"))
        assertEquals(8, steps.groups.sumOf { it.days.size })
        assertEquals(start, steps.groups.last().days.first().date)
        assertEquals(10, wearableFinding(rows, readings, true).groups.sumOf { it.days.size })
    }

    @Test fun historicalRangesDescribeOnlyDaysWithBothEntries() {
        val days = (0L..27L).map { EnergyDay(start.plusDays(it), 2, if (it == 0L) null else 3, null, null) }
        val week = energyFinding(days.take(7))
        assertTrue(week.contains("that week"))
        assertTrue(week.contains("more energy by evening on every day with both entries"))
        assertTrue(energyFinding(days).contains("those four weeks"))
        assertTrue(energyFinding(days.take(9)).contains("that period"))
    }
}
