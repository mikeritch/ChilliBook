package uk.chillibook.diary

import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ObservationStoriesTest {
    private val first = LocalDate.of(2026, 9, 1)
    private fun workStories(reverse: Boolean, incomplete: Boolean = false): List<ObservationStory> {
        val dates = (0L..31L).map { first.plusDays(it) }
        val days = dates.mapIndexed { i, d ->
            Day(d.toString(), work = if (incomplete && i % 2 == 1) null else i % 2 == 0,
                household = i % 4 < 2)
        }
        val checks = dates.mapIndexed { i, d ->
            val low = when {
                i % 2 == 0 -> i % 4 == 0
                reverse -> i % 4 == 3
                else -> i % 8 < 4
            }
            Check(d.toString(), "pm", if (low) 0 else 3)
        }
        val index = PatternIndex(Diary(days = days, checks = checks))
        val set = index.observationSet(first, dates.last())
        return runBlocking { set.stories(set.scopes.first(), index) }
    }

    @Test fun distinguishesAnExceptionFromAReversalAndKeepsBothCharts() {
        val story = workStories(false).first()
        assertEquals("Balancing work and home", story.title)
        assertTrue(story.text.contains("more likely to finish the day low on energy"))
        assertTrue(story.text.contains("On days off, you were about as likely"))
        val other = requireNotNull(story.related)
        assertTrue(story.main.scope.dates.intersect(other.scope.dates).isEmpty())
        assertEquals(16, other.result.total)
        assertEquals(0.0, other.result.difference, 0.0)
        val reversal = workStories(true).first()
        assertTrue(reversal.text.contains("went the other way"))
        assertTrue(reversal.text.contains("less likely"))
        assertEquals(-1.0, reversal.related!!.result.difference, 0.0)
    }

    @Test fun unknownWorkAnswersNeverStandInForDaysOff() {
        assertTrue(workStories(false, incomplete = true).none { it.related != null })
    }

    @Test fun identicalDatesForWorkAndMeetingsTellOneStory() {
        val dates = (0L..19L).map { first.plusDays(it) }
        val index = PatternIndex(Diary(
            days = dates.mapIndexed { i, d -> Day(d.toString(), work = i % 2 == 0) },
            activities = dates.mapIndexed { i, d -> ActivityEntry(date = d.toString(),
                tags = setOf(if (i % 2 == 0) "Meetings" else "Hobby")) },
            checks = dates.mapIndexed { i, d -> Check(d.toString(), "pm", if (i % 2 == 0) 0 else 4) }
        ))
        val set = index.observationSet(first, dates.last())
        val stories = runBlocking { set.stories(set.scopes.first(), index) }
        assertEquals(1, stories.count { it.main.split.id in listOf("logged-Meetings", "factor-Work-false") })
    }

    @Test fun aMissingActivityLogOnDaysOffDoesNotDuplicateWorkAndMeetings() {
        val dates = (0L..89L).map(first::plusDays)
        val index = PatternIndex(Diary(
            days = dates.mapIndexed { i, d -> Day(d.toString(), work = i % 2 == 0) },
            activities = dates.mapIndexedNotNull { i, d ->
                if (i % 10 == 1) null else ActivityEntry(date = d.toString(),
                    tags = setOf(if (i % 2 == 0) "Meetings" else "Hobby"))
            },
            checks = dates.mapIndexed { i, d ->
                val low = i % 2 == 0 && (i >= 30 || i % 4 == 0)
                Check(d.toString(), "pm", if (low) 1 else 4)
            }
        ))
        val set = index.observationSet(first, dates.last())
        val stories = runBlocking { set.stories(set.scopes.first(), index) }
        val work = stories.single { it.main.split.id in listOf("logged-Meetings", "factor-Work-false") }
        assertEquals("Work and meetings", work.title)
        assertTrue(work.text.contains("more often"))
        assertEquals(dates.take(30).toSet(), work.main.scope.dates)
        assertEquals(dates.takeLast(30).toSet(), work.related!!.scope.dates)
    }

    @Test fun sleepAndRestfulnessCompareTheSameEvenings() {
        val dates = (0L..31L).map { first.plusDays(it).toString() }
        val index = PatternIndex(Diary(
            wearable = dates.mapIndexed { i, d -> WearableReading(d, sleepMinutes = if (i % 2 == 0) 510 else 390) },
            checks = dates.flatMapIndexed { i, d ->
                val refreshed = i % 4 < 2
                listOf(Check(d, "am", sleep = if (refreshed) 3 else 0), Check(d, "pm", if (refreshed) 4 else 1))
            }
        ))
        val set = index.observationSet(first, first.plusDays(31))
        val story = runBlocking { set.stories(set.scopes.first(), index) }.first()
        assertEquals("Sleep and the day ahead", story.title)
        assertEquals(0.0, story.main.result.difference, 0.0)
        assertEquals(-1.0, story.related!!.result.difference, 0.0)
        assertTrue(story.text.contains("less likely"))
    }

    @Test fun eveningAndMorningStoryRequiresTheSameDiaryDates() {
        val dates = (0L..31L).map { first.plusDays(it) }
        val index = PatternIndex(Diary(
            days = dates.mapIndexed { i, d -> Day(d.toString(), work = i % 2 == 0) },
            checks = dates.flatMapIndexed { i, d ->
                listOf(Check(d.toString(), "pm", if (i % 2 == 0) 0 else 4),
                    Check(d.plusDays(1).toString(), "am", if (i % 4 < 2) 0 else 4))
            }
        ))
        val set = index.observationSet(first, first.plusDays(32))
        val story = runBlocking { set.stories(set.scopes.first(), index) }.first { it.main.split.id == "factor-Work-false" }
        assertEquals("energy0", story.main.result.outcome.id)
        assertEquals("energy1", story.related!!.result.outcome.id)
        assertEquals(story.main.result.yes, story.related.result.yes)
        assertEquals(story.main.result.no, story.related.result.no)
    }
}
