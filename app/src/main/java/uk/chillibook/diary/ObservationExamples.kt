package uk.chillibook.diary

import java.time.LocalDate

internal data class DiaryExample(val date: LocalDate, val story: String)

// Short ranges can show a sequence of actual events without suggesting a recurring association.
internal fun PatternIndex.examples(scope: DayScope, end: LocalDate): List<DiaryExample> =
    scope.dates.sortedDescending().mapNotNull { date ->
        if (date.plusDays(2) > end) return@mapNotNull null
        val night = checks[date.toString() to "pm"] ?: return@mapNotNull null
        val pm = night.energy ?: return@mapNotNull null
        val am = metric(date.plusDays(1), "am", null) ?: return@mapNotNull null
        val second = metric(date.plusDays(2), "am", null) ?: return@mapNotNull null
        val symptom = night.symptoms.filterValues { it >= 2 }.maxByOrNull { it.value }?.key
        val detail = when {
            symptom != null -> "You recorded ${if (symptom == "Headache") "a headache" else symptomName(symptom)} that evening."
            status(date, Factor.Work) == true -> "You worked that day."
            status(date, Factor.Social) == true -> "You socialised that day."
            restRecorded(days[date.toString()], activities[date.toString()].orEmpty()) == true -> "You recorded a rest or nap that day."
            else -> return@mapNotNull null
        }
        val change = when {
            pm > 1 && am > 1 && second <= 1 -> "Your energy held up the next morning, but you woke up low on energy the second morning."
            pm > 1 && am <= 1 && second <= 1 -> "Your energy held up that evening, but you woke up low on energy the next two mornings."
            pm <= 1 && am > 1 && second > 1 -> "You had more energy the next two mornings than you did that evening."
            am <= 1 && second > 1 -> "You woke up low on energy the next morning. By the morning after that, it had picked up."
            am > 1 && second <= 1 -> "You had more energy the next morning than you did on the second."
            pm <= 1 -> "Your energy was low that evening and on both mornings that followed."
            else -> "Your energy stayed at medium or higher through both mornings."
        }
        DiaryExample(date, "$detail $change")
    }.take(3)
