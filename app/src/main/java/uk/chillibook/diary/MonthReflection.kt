package uk.chillibook.diary

import java.time.format.TextStyle
import java.util.Locale

internal fun PatternIndex.monthReflection(days: List<EnergyDay>): PeriodReflection? {
    if (days.size != 28 || days.zipWithNext().any { (a, b) -> a.date.plusDays(1) != b.date }) return null
    val rest = monthRests(days)
    val opening = monthWork(days) ?: energyTrend(days)?.note ?: workFinding(workComparison(days))
    val social = morningAfterSocialising(days)
    val paragraphs = listOfNotNull(opening, social?.paragraphs?.single(), rest?.paragraphs?.single())
    if (paragraphs.isEmpty()) return null
    return PeriodReflection(paragraphs, rest?.question, (rest ?: social)?.dates.orEmpty())
}

private fun PatternIndex.monthWork(days: List<EnergyDay>): String? {
    val weeks = days.take(21).chunked(7)
    val work = weeks.map { week ->
        week.filter { status(it.date, Factor.Work) == true && it.drop != null }
    }
    val pairs = work.flatten()
    if (work.any { it.size < 2 } || pairs.count { it.am!! >= 2 } * 4 < pairs.size * 3 ||
        pairs.any { it.pm!! > 1 }) return null
    val start = "For much of the month, you started your workdays with a reasonable amount of energy, " +
        "but by the evening you were consistently running low."
    val last = days.takeLast(7).filter { it.am != null }
    if (last.size < 4 || last.any { it.am!! > 1 } || last.none { status(it.date, Factor.Work) == true }) return start
    val off = if (last.count { status(it.date, Factor.Work) == false } >= 2) ", even on days off" else ""
    return "$start The last week was a little different. You were already feeling tired when you woke up$off."
}

private fun PatternIndex.monthRests(days: List<EnergyDay>): PeriodReflection? {
    val week = weeklyRests(days.takeLast(7)) ?: return null
    if (!week.allHigher || !week.bestEvenings) return null
    fun rests(day: EnergyDay) = activities[day.date.toString()].orEmpty()
        .filter { it.restKind != null || "Quiet rest" in it.tags }
    val recent = days.filter { it.date in week.dates }.takeLast(2)
    if (recent.any { rests(it).size != 1 || it.pm!! < 2 }) return null
    val earlier = days.take(21).flatMap(::rests)
    if (earlier.count { it.restEnergy == "Lower" } < maxOf(3, earlier.size / 2 + 1)) return null
    fun kind(day: EnergyDay) = if (rests(day).single().restKind == "Nap") "nap" else "rest"
    val (first, second) = recent
    val (a, b) = recent.map { it.date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH) }
    val previous = if (earlier.all { java.time.LocalDate.parse(it.date).month == first.date.month })
        "Earlier in ${first.date.month.getDisplayName(TextStyle.FULL, Locale.UK)}" else "In the weeks before"
    return PeriodReflection(listOf("There were a couple of brighter evenings towards the end of the month. " +
        "You felt a lift after your ${kind(first)} on $a and again after $b’s ${kind(second)}. " +
        "$previous, you’d often felt more tired after resting."),
        "Thinking back to those last two breaks, was there anything that made them feel more refreshing?",
        recent.map { it.date })
}

internal fun PatternIndex.morningAfterSocialising(days: List<EnergyDay>): PeriodReflection? {
    val known = days.filter { it.next != null }.groupBy { status(it.date, Factor.Social) }
    val social = known[true].orEmpty()
    val readings = days.mapNotNull { day ->
        day.next?.let { day.date to ObservationReading(it <= 1, energyLabels[it]) }
    }.toMap()
    val contrast = Contrast(social.map { it.date }, known[false].orEmpty().map { it.date },
        Outcome("energy1", "Next morning", "low energy", 1, readings))
    if (!contrast.repeated()) return null
    if (contrast.difference < 0)
        return PeriodReflection(listOf("You were less likely to wake up low on energy after a day when you’d socialised."))
    val low = social.filter { it.next!! <= 1 }
    val start = "You woke up low on energy more often the morning after socialising."
    val matched = low.filter { it.second != null }
    val brighter = matched.filter { it.second!! > it.next!! }
    if (matched.size * 4 < low.size * 3 || brighter.size < 3 || brighter.size * 3 < matched.size * 2)
        return PeriodReflection(listOf(start))
    return PeriodReflection(listOf("$start When that happened, you usually felt a little brighter by the second morning."),
        dates = brighter.takeLast(2).map { it.date })
}
