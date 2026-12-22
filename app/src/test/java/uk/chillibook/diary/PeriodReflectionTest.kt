package uk.chillibook.diary

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class PeriodReflectionTest {
    private val start = LocalDate.of(2026, 11, 7)
    private val dates = List(12) { start.plusWeeks(it.toLong()) }

    private fun shopping(reverse: Boolean = false, gap: Boolean = false, mismatch: Boolean = false): PeriodReflection? {
        val checks = dates.flatMapIndexed { i, date ->
            val fog = i % 2 == 0
            val low = fog != reverse
            listOf(Check(date.toString(), "pm", if (mismatch && fog) 1 else 2,
                symptoms = mapOf("Brain fog" to if (fog) 3 else 1)),
                Check(date.plusDays(1).toString(), "am", if (gap && fog) null else 3),
                Check(date.plusDays(2).toString(), "am", if (low) 0 else 3))
        }
        val index = PatternIndex(Diary(checks = checks, activities = dates.map {
            ActivityEntry(date = it.toString(), tags = setOf("Shopping"))
        }))
        return index.threeMonthReflection(index.energyDays(start, start.plusDays(89)))
    }

    @Test fun matchingSaturdaysUseRealDatesAndFollowTheDirectionOfTheEvidence() {
        val story = requireNotNull(shopping())
        assertEquals(dates.takeLast(2), story.dates)
        assertTrue(story.paragraphs.any { "second morning" in it && "more likely" in it })
        assertTrue(story.paragraphs.last().contains("By Monday morning"))
        assertTrue(shopping(reverse = true)!!.paragraphs.any { "less likely" in it })
        assertTrue(shopping(mismatch = true)!!.dates.isEmpty())
        assertTrue(shopping(gap = true)?.dates.isNullOrEmpty())
    }

    @Test fun countWorkAnswersSeparatelyFromRecordedEvenings() {
        val dates = List(90) { start.plusDays(it.toLong()) }
        fun story(missing: Boolean): PeriodReflection {
            val index = PatternIndex(Diary(
                days = dates.mapIndexed { i, date -> Day(date.toString(), work = if (missing && i == 1) null else i % 2 == 0) },
                checks = dates.mapIndexed { i, date ->
                    Check(date.toString(), "pm", if (i >= 60 && i % 2 == 0) 1 else 3)
                }
            ))
            assertNull(index.threeMonthReflection(index.energyDays(start, dates[88])))
            return index.threeMonthReflection(index.energyDays(start, dates.last()))!!
        }
        assertTrue("just as many days" in story(false).paragraphs.first())
        assertFalse("just as many days" in story(true).paragraphs.first())
    }
}
