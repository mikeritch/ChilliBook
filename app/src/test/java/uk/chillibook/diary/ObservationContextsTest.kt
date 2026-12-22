package uk.chillibook.diary

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class ObservationContextsTest {
    private val dates = List(5) { LocalDate.of(2026, 11, it + 1) }
    private fun Diary.groups() = PatternIndex(this).extraContexts(dates.first(), dates[3])
        .associate { it.id to it.values }

    @Test fun missingAnswersAreDistinctFromRecordedComparisons() {
        val (a, b, c, d) = dates
        val groups = Diary(
            days = listOf(
                Day(a.toString(), caffeineTimes = emptySet(), noRests = true),
                Day(b.toString(), caffeineTimes = setOf("Morning")),
                Day(c.toString(), caffeineTimes = setOf("Morning", "Evening"))
            ),
            activities = listOf(
                ActivityEntry(date = a.toString(), effort = "High"),
                ActivityEntry(date = b.toString(), tags = setOf("Quiet rest")),
                ActivityEntry(date = c.toString(), restKind = "Nap"),
                ActivityEntry(date = c.toString(), restKind = "Rest"),
                ActivityEntry(date = c.toString(), demands = setOf("Thinking")),
                ActivityEntry(date = d.toString(), demands = setOf("Upright"))
            )
        ).groups()
        assertEquals(mapOf(a to false, b to true, c to true), groups["rest"])
        for (id in listOf("nap", "rest-count", "caffeine")) {
            assertEquals(id, mapOf(b to false, c to true), groups[id])
        }
        assertEquals(mapOf(c to false, d to true), groups["movement"])
    }

    @Test fun lowerMedianIncludesZeroAndIgnoresMissingAndOutOfRangeReadings() {
        val groups = Diary(wearable = dates.mapIndexed { i, date ->
            WearableReading(date.toString(), steps = i * 100, sleepMinutes = if (i == 1) null else 400 + i)
        }).groups()
        val (a, b, c, d) = dates
        assertEquals(mapOf(a to false, b to false, c to true, d to true), groups["steps"])
        assertEquals(mapOf(a to false, c to false, d to true), groups["sleep-duration"])
    }
}
