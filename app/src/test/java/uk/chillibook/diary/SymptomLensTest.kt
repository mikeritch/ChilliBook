package uk.chillibook.diary

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class SymptomLensTest {
    @Test fun comparesOnlyRatedPairsAndOrdersByDistinctDatesInRange() {
        val start = LocalDate.of(2026, 11, 16)
        fun check(offset: Long, slot: String, vararg symptoms: Pair<String, Int>) =
            Check(start.plusDays(offset).toString(), slot, symptoms = mapOf(*symptoms))
        val index = PatternIndex(Diary(checks = listOf(
            check(-1, "am", "Outside" to 3),
            check(0, "am", "Pain" to 0, "Fog" to 2),
            check(0, "pm", "Pain" to 1, "Fog" to 1),
            check(1, "pm", "Pain" to 3),
            check(2, "am", "Pain" to 3),
            check(2, "pm", "Pain" to UNRATED_SYMPTOM),
            check(3, "pm", "Outside" to 1)
        )))
        val symptoms = index.recordedSymptoms(start, start.plusDays(2))
        assertEquals(listOf("Pain", "Fog"), symptoms.keys.toList())
        val pain = symptoms.getValue("Pain")
        assertEquals(listOf(null, null, 1), pain.map { it.change })
        assertEquals(UNRATED_SYMPTOM, pain.first().evening)
        assertNull(pain[1].morning)
        assertTrue(symptomNote(pain).contains("only day"))
        assertTrue(symptomNote(pain).contains("stronger"))
        assertTrue(symptomNote(pain + symptoms.getValue("Fog")).contains("no clear pattern"))
    }
}
