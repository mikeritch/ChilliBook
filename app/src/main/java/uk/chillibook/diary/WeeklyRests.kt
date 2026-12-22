package uk.chillibook.diary

import java.time.LocalDate

internal data class WeeklyRests(
    val dates: List<LocalDate>,
    val bestEvenings: Boolean,
    val allHigher: Boolean,
    val allAfternoons: Boolean,
    val nextMorningsLow: Boolean
)

internal fun PatternIndex.weeklyRests(week: List<EnergyDay>): WeeklyRests? {
    if (week.size != 7 || week.distinctBy { it.date }.size != 7) return null
    val rests = week.flatMap { activities[it.date.toString()].orEmpty() }
        .filter { it.restKind != null || "Quiet rest" in it.tags }
    val (restDays, others) = week.partition { day -> rests.any { it.date == day.date.toString() } }
    if (restDays.size < 2) return null

    val comparisons = others.mapNotNull { it.pm }
    val highest = comparisons.maxOrNull()
    return WeeklyRests(
        dates = restDays.map { it.date }.sorted(),
        bestEvenings = comparisons.size >= 2 && comparisons.size + restDays.size >= 5 &&
            highest != null && restDays.all { it.pm != null && it.pm > highest },
        allHigher = rests.all { it.restEnergy == "Higher" },
        allAfternoons = rests.all { it.restPeriod == "Afternoon" },
        nextMorningsLow = restDays.all { it.next != null && it.next <= 1 }
    )
}
