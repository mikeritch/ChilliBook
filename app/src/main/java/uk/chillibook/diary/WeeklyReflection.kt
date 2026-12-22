package uk.chillibook.diary

import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

internal data class WeeklyReflection(val paragraphs: List<String>, val question: String?)

private fun LocalDate.weekdayName() = dayOfWeek.getDisplayName(TextStyle.FULL, Locale.UK)

// Describe the entries in this week, without treating a short run as a recurring pattern.
internal fun PatternIndex.weeklyReflection(week: List<EnergyDay>): WeeklyReflection? {
    if (week.size != 7 || week.count { it.am != null || it.pm != null } < 4) return null
    val work = weekAtWork(workComparison(week), week)
    val rests = weeklyRests(week)
    val rest = rests?.let { restReflection(it, week) }
    val exception = demandingDay(week)
    val paragraphs = buildList {
        val opening = work ?: weekOpening(week)
        if (opening != null) add(opening)
        if (rest != null) add(rest)
        if (exception != null) add(exception.second)
        if (isEmpty()) add(energyFinding(week))
    }
    val question = when {
        rests?.bestEvenings != true || !rests.allHigher -> null
        exception != null && restRecorded(days[exception.first], activities[exception.first].orEmpty()) == false ->
            "On busy days, do you notice a difference by evening when you’ve had time to rest?"
        rests.nextMorningsLow -> "What feels different straight after a rest and when you wake up the next day?"
        else -> null
    }
    return WeeklyReflection(paragraphs, question)
}

private fun weekAtWork(groups: List<FindingGroup>, week: List<EnergyDay>): String? {
    val (work, off) = groups
    if (minOf(work.days.size, off.days.size) < 2 || work.days.size + off.days.size < 5) return null
    val lowStarts = week.mapNotNull { it.am }.all { it <= 1 }
    val days = when {
        work.fraction > .5f && off.fraction < .5f -> "workdays"
        off.fraction > .5f && work.fraction < .5f -> "days off"
        else -> return null
    }
    if (lowStarts) {
        return "You started most mornings low on energy, whether you were working or had the day off. On $days, you often had even less left by evening."
    }
    return if (days == "workdays")
        "You often finished a workday with less energy than you’d had that morning. On days off, your energy held up better."
    else "Your energy held up better on workdays. On most days off, you had less energy by evening than when you woke up."
}

private fun weekOpening(week: List<EnergyDay>): String? {
    val paired = week.filter { it.drop != null }
    val mornings = week.mapNotNull { it.am }
    return when {
        paired.count { it.drop == true } >= 4 -> "Most days, you had less energy by evening than when you woke up."
        paired.count { it.pm!! > it.am!! } >= 4 -> "Most days, you had more energy by evening than you’d had that morning."
        mornings.count { it <= 1 } >= 4 -> "You started most mornings low on energy."
        mornings.count { it >= 3 } >= 4 -> "You woke up with plenty of energy most mornings."
        else -> null
    }
}

private fun PatternIndex.restReflection(rests: WeeklyRests, week: List<EnergyDay>): String? {
    if (!rests.bestEvenings && !rests.allHigher) return null
    val (first, second) = rests.dates
    val pair = rests.dates.size == 2
    val whenResting = if (rests.allAfternoons) "in the afternoon" else "during the day"
    val lead = when {
        rests.bestEvenings && pair && week.all { it.pm != null } ->
            "${first.weekdayName()} and ${second.weekdayName()} were your best evenings for energy."
        rests.bestEvenings -> "You had more energy in the evenings on days when you recorded a rest or a nap."
        else -> null
    }
    fun breakName(date: LocalDate): String? {
        val entry = activities[date.toString()].orEmpty().singleOrNull { it.restKind != null || "Quiet rest" in it.tags }
            ?: return null
        return if (entry.restKind == "Nap") "nap" else "rest"
    }
    val one = breakName(first)
    val two = breakName(second)
    val detail = when {
        !rests.allHigher -> if (pair && week.all { it.pm != null }) "You took time to rest $whenResting on both days." else null
        pair && one != null && two != null && one != two -> {
            val time = if (rests.allAfternoons) " afternoon" else ""
            "You felt a lift after your $one on ${first.weekdayName()}$time and again after your $two on ${second.weekdayName()}."
        }
        else -> "You felt more energetic after each rest or nap you recorded."
    }
    val follow = if (rests.nextMorningsLow && rests.allHigher && rests.bestEvenings)
        "By the next morning, though, your energy was low." else null
    return listOfNotNull(lead, detail, follow).joinToString(" ")
}

private val weekActivities = mapOf(
    "Shopping" to "went shopping", "Cooking" to "cooked", "Cleaning" to "did some cleaning",
    "Laundry" to "did laundry", "Walking" to "went for a walk", "Call" to "had a call",
    "Visit" to "had a visit", "Meal out" to "ate out", "Meetings" to "had meetings",
    "Commute" to "commuted", "Focused work" to "did focused work"
)

// The person’s own wellbeing answer supports calling a day hard. Missing ratings stay unknown.
private fun PatternIndex.demandingDay(week: List<EnergyDay>): Pair<String, String>? {
    val candidates = week.filter { day ->
        days[day.date.toString()]?.wellbeing in 0..1
    }.sortedByDescending { status(it.date, Factor.Work) == false }
    for (day in candidates) {
        val key = day.date.toString()
        val tags = activities[key].orEmpty().flatMap { it.tags }
        val actions = weekActivities.filterKeys { it in tags }.values.take(2)
        val symptoms = checks[key to "pm"]?.symptoms.orEmpty()
        val feelings = symptomLabels.filter { symptoms[it] in 2..3 }.sortedByDescending { symptoms[it] }
            .take(2).map { if (it == "Headache") "a headache" else symptomName(it) }
        if (actions.size < 2 || feelings.size < 2) continue
        val name = day.date.weekdayName()
        val description = if (status(day.date, Factor.Work) == false)
            "You had $name off work, but it still sounds like it was a tough day." else "$name sounds like it was a tough day."
        return key to "$description You ${actions.joinToString(" and ")}, and by evening you were dealing with ${feelings.joinToString(" and ")}."
    }
    return null
}
