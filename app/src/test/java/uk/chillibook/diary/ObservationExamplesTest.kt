package uk.chillibook.diary

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class ObservationExamplesTest {
    private val date = LocalDate.of(2026, 11, 1)

    private fun story(pm: Int, first: Int?, second: Int) = PatternIndex(Diary(
        days = listOf(Day(date.toString(), work = true)),
        checks = listOf(
            Check(date.toString(), "pm", pm, symptoms = mapOf("Headache" to 2)),
            Check(date.plusDays(1).toString(), "am", first),
            Check(date.plusDays(2).toString(), "am", second)
        )
    )).examples(DayScope("Work", setOf(date)), date.plusDays(2)).singleOrNull()?.story

    @Test fun followsTheCalendarWithoutFillingGaps() {
        assertNull(story(3, null, 2))
        val text = requireNotNull(story(3, 1, 3))
        assertTrue(text.contains("worked on Sunday and noted a headache that evening"))
        assertTrue(text.contains("Monday morning you had less energy"))
        assertTrue(text.contains("Tuesday morning it was back"))
        assertFalse(text.any { it.isDigit() })
    }

    @Test fun distinguishesPartialReboundsAndChangesWithinOneEnergyBand() {
        assertTrue(story(4, 2, 3)!!.contains("had picked up"))
        assertTrue(story(2, 4, 3)!!.contains("had dropped"))
        assertTrue(story(4, 3, 2)!!.contains("had fallen further"))
        assertTrue(story(2, 3, 4)!!.contains("had risen again"))
        assertTrue(story(0, 1, 1)!!.contains("more energy on both"))
        assertTrue(story(1, 1, 0)!!.contains("you had less energy"))
        assertTrue(story(1, 1, 1)!!.contains("as much energy"))
    }

    @Test fun showsDistinctChangesInOrderWithoutReusingDates() {
        val dates = (0L..6L).map(date::plusDays)
        val index = PatternIndex(Diary(
            activities = dates.map { ActivityEntry(date = it.toString(), tags = setOf("Household", "Cooking")) },
            checks = dates.flatMapIndexed { i, day ->
                listOf(Check(day.toString(), "am", listOf(2, 1, 2, 2, 2, 4, 3)[i]),
                    Check(day.toString(), "pm", 2))
            }
        ))
        val examples = index.examples(DayScope(null, dates.toSet()), dates.last())
        assertEquals(listOf(dates[0], dates[4]), examples.map { it.date })
        assertTrue(examples.first().story.contains("cooked on Sunday"))
        assertEquals(dates[1], index.examples(DayScope("Cooking", setOf(dates[1])), dates.last()).single().date)
    }

    @Test fun collapsesRepeatedSequencesEvenWhenDatesDoNotOverlap() {
        val dates = (0L..6L).map(date::plusDays)
        val index = PatternIndex(Diary(
            days = dates.map { Day(it.toString(), work = true) },
            checks = dates.flatMap { listOf(Check(it.toString(), "am", 1), Check(it.toString(), "pm", 3)) }
        ))
        assertEquals(1, index.examples(DayScope(null, dates.toSet()), dates.last()).size)
    }
}
