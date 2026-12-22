package uk.chillibook.diary

import androidx.activity.compose.setContent
import androidx.compose.material3.Surface
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@RunWith(AndroidJUnit4::class)
class PatternsFlowTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val today = LocalDate.now()
    private val anchor = today.minusDays(2)
    private val gap = today.minusDays(1)
    private val shortDate = DateTimeFormatter.ofPattern("EEE d MMM")
    private val longDate = DateTimeFormatter.ofPattern("EEE d MMM yyyy")
    private val fixture = Diary(
        days = listOf(Day(today.minusYears(1).toString(), work = false),
            Day(anchor.toString(), work = true, wellbeing = 3)),
        checks = listOf(Check(anchor.toString(), "pm", energy = 2),
            Check(today.toString(), "am", energy = 1)),
        activities = listOf(ActivityEntry(date = anchor.toString(), tags = setOf("Call"), worth = "Yes")),
    )

    private fun tap(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()
    private fun period(next: String) {
        compose.onNode(hasClickAction() and hasText(" – ", substring = true) and
            hasAnySibling(hasContentDescription("Previous period"))).performScrollTo().performClick()
        compose.onNodeWithText(next).performClick()
        compose.onNodeWithText("Apply").performClick()
    }

    private fun assertRange(days: Long) {
        val start = today.minusDays(days - 1)
        val format = DateTimeFormatter.ofPattern(if (start.year == today.year) "d MMM" else "d MMM yyyy")
        compose.onNodeWithText("${start.format(format)} – ${today.format(format)}").assertExists()
    }

    private fun home() = compose.onNodeWithText("‹  Patterns").performClick()

    @Test fun activityAndSymptomDatesFollowTheSelectedRange() {
        var opened = ""
        val cooking = today.minusDays(7)
        val data = fixture.copy(
            days = listOf(Day(cooking.toString(), wellbeing = 3)),
            activities = listOf(ActivityEntry(date = cooking.toString(), tags = setOf("Cooking"))),
            checks = listOf(Check(cooking.plusDays(2).toString(), "am", energy = 1),
                Check(gap.toString(), "am", symptoms = mapOf("Brain fog" to 0)))
        )
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent { DiaryTheme(false) {
                    Surface { PatternsScreen(data, onDate = { opened = it }, onToday = {}) }
                } }
            }
            tap("Activities")
            val entry = compose.onNodeWithText(cooking.format(longDate))
            entry.assert(hasText("No entry") and hasText("Low"))
            entry.assert(hasText(cooking.plusDays(1).format(shortDate) + " AM") and
                hasText(cooking.plusDays(2).format(shortDate) + " AM"))
            entry.performScrollTo().performClick()
            compose.runOnIdle { assertEquals(cooking.toString(), opened) }
            period("7 days")
            entry.assertDoesNotExist()
            compose.onNodeWithText("No activities recorded in this period.").assertExists()
            home()
            assertRange(7)
            tap("Symptoms")
            compose.onNode(hasText("None") and hasText("Not recorded")).performScrollTo().performClick()
            compose.runOnIdle { assertEquals(gap.toString(), opened) }
        }
    }

    @Test fun allTimeIncludesHistoricalSymptomAndOpensItsDate() {
        var opened = ""
        val older = today.minusMonths(4)
        val data = fixture.copy(checks = listOf(Check(older.toString(), "pm",
            symptoms = mapOf("Historical symptom" to 3))))
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent { DiaryTheme(false) {
                    Surface { PatternsScreen(data, onDate = { opened = it }, onToday = {}) }
                } }
            }
            tap("Symptoms")
            compose.onNodeWithText("No symptoms were recorded in this period.").assertExists()
            period("All time")
            compose.onNodeWithText("Historical symptom").assertExists()
            compose.onNode(hasText("Strong") and hasText("Not recorded")).performScrollTo().performClick()
            compose.runOnIdle { assertEquals(older.toString(), opened) }
            tap("Show symptom timeline")
            compose.onNodeWithContentDescription("Historical symptom timeline.", substring = true).assertExists()
            val length = java.time.temporal.ChronoUnit.DAYS.between(today.minusYears(1), today) + 1
            compose.onNodeWithText("Evening · 1 of $length days").assertExists()
        }
    }

    @Test fun asNeededOverviewUsesSelectedMeasureAndFiltersDoseDates() {
        val course = MedicationCourse(name = "Synthetic medicine")
        val regimen = MedicationRegimen(courseId = course.id, schedule = "As needed")
        val dose = MedicationDose(courseId = course.id, regimenId = regimen.id, date = anchor.toString(),
            slot = "pm", status = "Taken", asNeeded = true, reason = "Recorded reason")
        val data = fixture.copy(courses = listOf(course), regimens = listOf(regimen),
            doses = listOf(dose, dose.copy(id = "older", date = today.minusDays(10).toString())))
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent { DiaryTheme(false) {
                    Surface { PatternsScreen(data, onDate = {}, onToday = {}) }
                } }
            }
            period("7 days")
            tap("Medications")
            tap("Evening energy")
            compose.onNodeWithText("Morning energy").performClick()
            compose.onNodeWithContentDescription("Morning energy, 1 day with a rating.", substring = true).assertExists()
            tap("See recorded dose days")
            compose.onNodeWithText("You added a reason or note that day.").assertExists()
            compose.onNodeWithTag("medication-dose-day-$anchor").assert(hasText("1 dose · Recorded reason"))
            compose.onNodeWithTag("medication-dose-day-${today.minusDays(10)}").assertDoesNotExist()
        }
    }

    @Test fun dailyEnergyOpensRecordedDatesAndSkipsTheGap() {
        var opened = ""
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent { DiaryTheme(false) {
                    Surface { PatternsScreen(fixture, onDate = { opened = it }, onToday = {}) }
                } }
            }
            period("90 days")
            assertRange(90)
            tap("See daily energy")
            compose.onNodeWithText(gap.format(longDate)).assertDoesNotExist()
            compose.onNodeWithText(anchor.format(longDate)).assert(hasText("No entry") and hasText("Medium"))
                .performScrollTo().performClick()
            compose.runOnIdle { assertEquals(anchor.toString(), opened) }
            home()
            assertRange(90)
        }
    }
}
