package uk.chillibook.diary

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DayThanksTest {
    @Test fun endedStreakWaitsForAFullGapAndHonoursPreviousCelebration() {
        val end = LocalDate.of(2026, 11, 24)
        val dates = (0L..13L).map { end.minusDays(it).toString() }
        val diary = Diary(
            checks = dates.map { Check(it, "am", energy = 2) } + Check(end.plusDays(1).toString(), "am", energy = 3),
            days = dates.map { Day(it, comment = "My day") }
        )
        assertEquals(null, diary.endedStreak(end.plusDays(1), null))
        assertEquals(DayCompletion(end.toString(), 14), diary.endedStreak(end.plusDays(2), null))
        assertEquals(null, diary.endedStreak(end.plusDays(5), end.toString()))
        val corrected = diary.changeDay(end.plusDays(1).toString()) { it.copy(social = false) }
        assertEquals(null, corrected.endedStreak(end.plusDays(2), null))
        assertEquals((7..994 step 7).toList() + 1000, (1..1015).filter(::isWeeklyMilestone))
    }

    @Test fun eitherSlotCanCompleteABackfillWithOneAnswerEach() {
        val date = "2024-04-18"
        val morning = Diary(checks = listOf(Check(date, "am", symptoms = mapOf("Headache" to UNRATED_SYMPTOM))))
        val evening = Diary(days = listOf(Day(date, social = false)))
        val both = morning.copy(days = evening.days)
        assertTrue(newlyCompletedDay(morning, both, date))
        assertTrue(newlyCompletedDay(evening, both, date))
        assertFalse(newlyCompletedDay(Diary(), evening, date))
        assertFalse(newlyCompletedDay(both, both.copy(days = listOf(Day(date, social = true))), date))
        assertFalse(newlyCompletedDay(evening, both, "2024-04-19"))
    }

    @Test fun streakUsesDiaryDatesAndAllowsAnUnfinishedToday() {
        val first = "2024-02-28"
        val leapDay = "2024-02-29"
        val today = "2024-03-01"
        val diary = Diary(
            checks = listOf(Check(first, "am", energy = 1), Check(today, "am", sleep = 2)),
            days = listOf(Day(first, work = false)),
            doses = listOf(MedicationDose(courseId = "c", regimenId = "r", date = leapDay, slot = "am", status = "taken")),
            activities = listOf(ActivityEntry(date = leapDay))
        )
        assertEquals(2, diary.checkInStreak(today, today))
        assertEquals(1, diary.checkInStreak(first, today))
        assertEquals(0, diary.checkInStreak(today, "2024-03-02"))
        val completed = diary.copy(days = diary.days + Day(today, noRests = true))
        assertEquals(3, completed.checkInStreak(today, today))
        val cleared = completed.copy(activities = emptyList())
        assertEquals(1, cleared.checkInStreak(today, today))
        assertEquals(0, cleared.checkInStreak(leapDay, today))
    }
}
