package uk.chillibook.diary

import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

internal data class PeriodReflection(
    val paragraphs: List<String>,
    val question: String? = null,
    val dates: List<LocalDate> = emptyList()
)

internal fun PatternIndex.threeMonthReflection(days: List<EnergyDay>): PeriodReflection? {
    if (days.size != 90 || days.zipWithNext().any { (a, b) -> a.date.plusDays(1) != b.date }) return null
    val set = observationSet(days.first().date, days.last().date)
    val work = set.splits.find { it.id == "factor-Work-false" }
    val scope = set.scopes.first()
    val evening = set.outcomes.first { it.id == "energy0" }
    val change = work?.let { set.workPeriods(Connection(scope, it, contrast(scope, it, evening))) }
    val opening = change?.describe(work.values) ?: energyTrend(days)?.note
        ?: workFinding(workComparison(days))
    val followUp = set.delayedExample(days) ?: morningAfterSocialising(days)
    val paragraphs = listOfNotNull(opening) + followUp?.paragraphs.orEmpty()
    if (paragraphs.isEmpty()) return null
    return PeriodReflection(paragraphs, followUp?.question, followUp?.dates.orEmpty())
}

private fun WorkPeriods.describe(answers: Map<LocalDate, Boolean>): String {
    val days = if (workChanged) "workdays" else "days off"
    val other = if (workChanged) "days off" else "workdays"
    val direction = if (change > 0) "more" else "less"
    val recent = if (workChanged) last.result.yes else last.result.no
    val single = if (workChanged) "workday" else "day off"
    val fullyRecorded = last.scope.dates.count { answers[it] == workChanged } == recent.size
    val lead = when (last.result.hits(recent)) {
        recent.size -> "Earlier on, you sometimes had energy to spare at the end of a $single. " +
            if (fullyRecorded) "In the final month, you were running low by the end of every $single you recorded."
            else "In the final month, you were running low every time you recorded your evening energy on $days."
        0 -> "In the first month, you sometimes finished $days low on energy. " +
            "By the final month, you didn’t record any evenings like that on $days."
        else -> "You finished $days low on energy $direction often in the last month than in the first."
    }
    // Counts of days worked must include days with no evening reading, and require known answers.
    val firstDates = first.scope.dates
    val lastDates = last.scope.dates
    val sameWork = firstDates.size == 30 && lastDates.size == 30 &&
        (firstDates + lastDates).all { it in answers } &&
        firstDates.count { answers[it] == true } == lastDates.count { answers[it] == true }
    val workload = if (sameWork) "You worked just as many days in the first month as in the last. " else ""
    val context = workload + "On $other, you ran low on energy by evening about as often as before."
    return "$lead $context"
}

private data class DelayedComparison(val activity: String, val symptom: String, val second: Contrast)

// Establish a repeated difference across the range before looking for an illustrative pair.
private fun ObservationSet.delayedExample(days: List<EnergyDay>): PeriodReflection? {
    val firstMorning = outcomes.first { it.id == "energy1" }
    val secondMorning = outcomes.first { it.id == "energy2" }
    val symptoms = splits.filter { it.id.startsWith("sym-pm-") }
    val candidates = buildList {
        for (scope in scopes.drop(1)) {
            val activity = scope.name ?: continue
            if (activity.startsWith("Context · ") || scope.dates.size < 12) continue
            val complete = scope.copy(dates = scope.dates.filterTo(linkedSetOf()) {
                it in firstMorning.readings && it in secondMorning.readings
            })
            for (symptom in symptoms) {
                val second = contrast(complete, symptom, secondMorning)
                if (second.smaller < 5 || kotlin.math.abs(second.difference) < .35 || !second.repeated()) continue
                if (!contrast(complete, symptom, firstMorning).similarAcrossPeriod()) continue
                add(DelayedComparison(activity, symptomName(symptom.id.drop(7)), second))
            }
        }
    }
    val finding = candidates.maxByOrNull { kotlin.math.abs(it.second.difference) * kotlin.math.sqrt(it.second.smaller.toDouble()) }
        ?: return null
    val (activity, symptom, second) = finding
    val direction = if (second.difference > 0) "more" else "less"
    val lead = when (activity) {
        "Shopping" -> "After shopping"
        "Cooking" -> "After cooking"
        "Work" -> "After a workday"
        "Walking" -> "After a walk"
        "Socialising" -> "After socialising"
        "Household" -> "After doing housework"
        else -> "After days when you recorded “$activity”"
    }
    val description = "$lead, the first morning looked much the same whether you’d had more or less $symptom the evening before. " +
        "On the second morning, you were $direction likely to wake up low on energy if your $symptom had been worse."
    val pair = finding.matchedDays(days) ?: return PeriodReflection(listOf(description))
    val (low, better) = pair
    val weekday = low.date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.UK)
    val morning = low.date.plusDays(1).dayOfWeek.getDisplayName(TextStyle.FULL, Locale.UK)
    val later = low.date.plusDays(2).dayOfWeek.getDisplayName(TextStyle.FULL, Locale.UK)
    val first = minOf(low.date, better.date)
    val last = maxOf(low.date, better.date)
    val context = if (activity == "Shopping") "Two $weekday shopping trips" else "Two ${weekday}s"
    val next = if (low.next!! >= 3) "woke up feeling energetic both $morning mornings"
        else "felt much the same on both $morning mornings"
    val comparison = "$context show what that looked like. You had the same amount of energy both evenings and $next."
    val months = first.month != last.month
    fun occasion(date: LocalDate) = if (months)
        "the $weekday in ${date.month.getDisplayName(TextStyle.FULL, Locale.UK)}"
    else if (date == first) "the first $weekday" else "the second $weekday"
    val worse = if (second.difference > 0) "worse" else "milder"
    val lowEnergy = if (low.second == 0) "very little energy" else "little energy"
    val stable = if (better.second == better.next) "you still had as much energy on $later as on $morning"
        else "you had more energy on $later than you did the other week"
    val example = if (months && activity == "Shopping") {
        val lowMonth = low.date.month.getDisplayName(TextStyle.FULL, Locale.UK)
        val betterMonth = better.date.month.getDisplayName(TextStyle.FULL, Locale.UK)
        "Your $symptom was $worse the evening of the $lowMonth trip. By $later morning you had $lowEnergy. " +
            "After the $betterMonth trip, $stable."
    } else "On ${occasion(low.date)}, your $symptom was $worse. By $later morning you had $lowEnergy. " +
        "After ${occasion(better.date)}, $stable."
    val question = when {
        activity == "Shopping" && symptom == "brain fog" && low.pm!! >= 2 ->
            "Do some shopping trips feel more mentally tiring than others, even when you still have energy to spare?"
        else -> "What do you remember about those two ${weekday}s? Did anything feel different at the time?"
    }
    return PeriodReflection(listOf(description, comparison, example), question, listOf(first, last))
}

private fun DelayedComparison.matchedDays(days: List<EnergyDay>): Pair<EnergyDay, EnergyDay>? {
    val byDate = days.associateBy { it.date }
    val (lowDates, betterDates) = if (second.difference > 0) second.yes to second.no else second.no to second.yes
    val low = lowDates.map(byDate::getValue).filter { it.complete && it.second!! <= 1 }
    val better = betterDates.map(byDate::getValue).filter { it.complete && it.second!! > 1 }
    return low.flatMap { a ->
        better.filter { b -> a.date.dayOfWeek == b.date.dayOfWeek && a.pm == b.pm && a.next == b.next }
            .map { b -> a to b }
    }.maxByOrNull { (a, b) -> minOf(a.date, b.date) }
}
