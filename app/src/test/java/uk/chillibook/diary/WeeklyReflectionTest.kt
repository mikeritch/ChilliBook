package uk.chillibook.diary

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class WeeklyReflectionTest {
    private val start = LocalDate.of(2026, 12, 16)
    private val dates = List(7) { start.plusDays(it.toLong()).toString() }
    private val diary = Diary(
        days = dates.mapIndexed { i, date ->
            Day(date, work = i in listOf(0, 2, 5, 6), wellbeing = if (i == 3) 1 else 2, noRests = if (i == 3) true else null)
        },
        checks = dates.flatMapIndexed { i, date ->
            listOf(Check(date, "am", if (i == 1) null else 1),
                Check(date, "pm", listOf(0, 3, 1, 1, 2, 0, 0)[i],
                    symptoms = if (i == 3) mapOf("Brain fog" to 2, "Headache" to 2) else emptyMap()))
        },
        activities = listOf(
            ActivityEntry(date = dates[1], restKind = "Rest", restPeriod = "Afternoon", restEnergy = "Higher"),
            ActivityEntry(date = dates[4], restKind = "Nap", restPeriod = "Afternoon", restEnergy = "Higher"),
            ActivityEntry(date = dates[3], tags = setOf("Shopping", "Cooking"))
        )
    )

    private fun Diary.reflect(length: Long = 7): WeeklyReflection? {
        val index = PatternIndex(this)
        return index.weeklyReflection(index.energyDays(start, start.plusDays(length - 1)))
    }

    @Test fun connectsWorkRestAndAnExceptionOnlyWithinTheSelectedWeek() {
        val story = requireNotNull(diary.reflect())
        assertEquals(3, story.paragraphs.size)
        val (work, rest, hardDay) = story.paragraphs
        assertTrue(work.contains("On workdays"))
        assertTrue(rest.contains("Thursday and Sunday"))
        assertTrue(rest.contains("rest on Thursday afternoon"))
        assertTrue(rest.contains("nap on Sunday"))
        assertTrue(hardDay.contains("Saturday") && hardDay.contains("went shopping and cooked"))
        assertTrue(hardDay.contains("brain fog and a headache"))
        assertTrue(story.question!!.contains("busy days"))
        val gap = diary.copy(checks = diary.checks.filterNot { it.date == dates[5] && it.slot == "am" })
        assertFalse(gap.reflect()!!.paragraphs.any { "next morning" in it })
        val noAnswer = diary.copy(days = diary.days.map { it.copy(noRests = null) })
        assertFalse(noAnswer.reflect()!!.question.orEmpty().contains("busy days"))
        assertNull(diary.reflect(28))
        assertNull(diary.copy(checks = diary.checks.take(4)).reflect())
    }

    @Test fun changedAnswersAndGapsChangeTheStory() {
        val changed = diary.copy(
            days = diary.days.map { it.copy(work = it.work?.not()) },
            checks = diary.checks.map {
                when {
                    it.date == dates[5] && it.slot == "am" -> it.copy(energy = null)
                    it.date == dates[3] -> it.copy(symptoms = mapOf("Headache" to -1, "Brain fog" to 2))
                    else -> it
                }
            },
            activities = diary.activities + ActivityEntry(date = dates[4], restKind = "Nap", restEnergy = "Lower")
        )
        val story = requireNotNull(changed.reflect())
        val text = story.paragraphs.joinToString()
        assertTrue(text.contains("On days off"))
        assertFalse(text.contains("headache") || text.contains("lift") || text.contains("next morning"))
        assertNull(story.question)
        val unknown = diary.copy(days = diary.days.map { it.copy(work = null) }).reflect()!!
        assertFalse(unknown.paragraphs.any { "work" in it })
    }
}
