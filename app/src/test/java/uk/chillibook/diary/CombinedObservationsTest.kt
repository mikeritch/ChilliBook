package uk.chillibook.diary

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class CombinedObservationsTest {
    private val start = LocalDate.of(2026, 11, 1)
    private fun sample(reverse: Boolean = false, absent: Boolean = false): ObservationSet {
        val anchors = (0L..11L).map { start.plusDays(it * 3) }
        val entries = anchors.map { ActivityEntry(date = it.toString(), tags = setOf("Shopping")) }
        val checks = anchors.flatMapIndexed { i, d ->
            val strong = i % 2 == 0
            listOf(Check(d.toString(), "pm", symptoms = when {
                strong -> mapOf("Brain fog" to 3)
                absent -> if (i == 1) mapOf("Brain fog" to -1) else emptyMap()
                else -> mapOf("Brain fog" to 1)
            }), Check(d.plusDays(1).toString(), "am", 3),
                Check(d.plusDays(2).toString(), "am", if (strong != reverse) 1 else 3))
        }
        return PatternIndex(Diary(activities = entries + entries.first().copy(id = "duplicate"), checks = checks))
            .observationSet(start, anchors.last().plusDays(1))
    }

    private fun example(set: ObservationSet): Connection {
        val scope = set.scopes.first { it.name == "Shopping" }
        val split = set.splits.first { it.id == "sym-pm-Brain fog" }
        val second = set.outcomes.first { it.id == "energy2" }
        return Connection(scope, split, contrast(scope, split, second))
    }

    @Test fun timingWithinRangeAndDirectionAreReal() {
        for (reversed in listOf(false, true)) {
            val set = sample(reversed)
            val connection = example(set)
            assertEquals(11, connection.result.total)
            assertEquals(6, connection.result.yes.size)
            assertTrue(connection.result.repeated())
            assertTrue(connection.observation(set).contains(if (reversed) "less likely" else "more likely"))
            val note = connection.observation(set)
            assertTrue(note.contains("second morning"))
            assertTrue(note.contains("brain fog had been worse that evening"))
            assertTrue(note.contains("first morning"))
            val underHeading = connection.observation(set, scopeInHeading = true)
            assertTrue(underHeading.contains("first morning after shopping"))
            assertTrue(underHeading.contains("second morning"))
            assertTrue(note.indexOf("first morning") < note.indexOf("second morning"))
            assertTrue(set.suggestions(connection.scope).any { it.key == connection.key })
        }
    }

    @Test fun missingFirstMorningsCannotSupportAStoryAboutBoth() {
        val set = sample()
        val incomplete = set.copy(outcomes = set.outcomes.map {
            if (it.id == "energy1") it.copy(readings = emptyMap()) else it
        })
        val note = example(incomplete).observation(incomplete)
        assertTrue(note.contains("two mornings later"))
        assertFalse(note.contains("first morning"))
    }

    @Test fun missingOrUnratedSymptomsAreNeverNo() {
        val set = sample(absent = true)
        val connection = example(set)
        assertTrue(connection.result.no.isEmpty())
        assertFalse(connection.result.repeated())
        assertFalse(connection.split.allows(set.outcomes.first { it.id == "sym-0-Brain fog" }))
    }

    @Test fun sameStartUsesCommonReadingsWithoutFillingInMissingMornings() {
        val connection = example(sample())
        val starts = connection.scope.dates.sorted().dropLast(2).mapIndexed { i, d ->
            Check(d.toString(), "am", if (i < 8) 2 else 3)
        }
        val (rating, matched) = connection.sameStart(PatternIndex(Diary(checks = starts)))!!
        assertEquals(2, rating)
        assertEquals(8, matched.result.total)
        assertTrue(connection.startNote(matched).contains("still there"))
    }

    @Test fun shortRangeExamplesDoNotInventFollowUpOrGeneralise() {
        val index = PatternIndex(Diary(checks = listOf(
            Check(start.toString(), "pm", 3, symptoms = mapOf("Brain fog" to 2)),
            Check(start.plusDays(1).toString(), "am", 3),
            Check(start.plusDays(2).toString(), "am", 0)
        )))
        val scope = DayScope("Shopping", setOf(start))
        assertTrue(index.examples(scope, start.plusDays(1)).isEmpty())
        assertTrue(index.examples(scope, start.plusDays(2)).single().story.contains("second"))
    }

    @Test fun timeSeparatedGroupsDoNotBecomeAutomaticFindings() {
        val c = example(sample()).result
        val ordered = (c.yes + c.no).sorted()
        val artificial = c.copy(yes = ordered.take(6), no = ordered.drop(6),
            outcome = c.outcome.copy(readings = ordered.associateWith { ObservationReading(it in ordered.take(6), "sample") }))
        assertEquals(1.0, artificial.difference, .0001)
        assertFalse(artificial.repeated())
    }
}
