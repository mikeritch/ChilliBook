package uk.chillibook.diary

import java.time.LocalDate
import kotlin.math.abs

// Keep the evidence with the sentence. A missing answer is never treated as a No.
internal data class EnergyDay(val date: LocalDate, val am: Int?, val pm: Int?, val next: Int?, val second: Int?) {
    val drop = if (am != null && pm != null) pm < am else null
    val complete get() = pm != null && next != null && second != null
}

internal fun PatternIndex.energyDays(start: LocalDate, end: LocalDate) = dateSequence(start, end).map { date ->
    fun morning(offset: Long) = date.plusDays(offset).takeIf { it <= end }?.let { metric(it, "am", null) }
    EnergyDay(date, morning(0), metric(date, "pm", null), morning(1), morning(2))
}.toList()

internal data class FindingGroup(val label: String, val days: List<EnergyDay>, val hits: Int) {
    val fraction get() = if (days.isEmpty()) 0f else hits.toFloat() / days.size
}

internal data class PeriodFinding(val note: String, val groups: List<FindingGroup>)

internal fun eveningTrend(days: List<EnergyDay>): PeriodFinding? {
    if (days.size < 42) return null
    val half = days.size / 2
    val groups = listOf(days.take(half), days.takeLast(days.size - half)).map { part ->
        val rows = part.filter { it.pm != null }
        if (rows.size * 2 < part.size) return null
        val format = java.time.format.DateTimeFormatter.ofPattern(if (days.first().date.year == days.last().date.year) "d MMM" else "d MMM yy")
        FindingGroup(part.first().date.format(format) + " – " + part.last().date.format(format),
            rows, rows.count { it.pm!! <= 1 })
    }
    val delta = groups.last().fraction - groups.first().fraction
    if (abs(delta) < .20f) return null
    val change = if (delta > 0) "more" else "less"
    return PeriodFinding("You finished the day low on energy $change often in the second half of this period than in the first.", groups)
}

internal fun PatternIndex.workComparison(days: List<EnergyDay>): List<FindingGroup> {
    val paired = days.filter { it.drop != null }.groupBy { status(it.date, Factor.Work) }
    return listOf(true, false).map { worked ->
        val rows = paired[worked].orEmpty()
        FindingGroup(if (worked) "Workdays" else "Days off", rows, rows.count { it.drop == true })
    }
}

internal fun equalStarts(groups: List<FindingGroup>, morning: Int) = groups.map { group ->
    val rows = group.days.filter { it.am == morning }
    FindingGroup(group.label, rows, rows.count { it.drop == true })
}

internal fun workFinding(groups: List<FindingGroup>): String? {
    val (work, off) = groups
    if (minOf(work.days.size, off.days.size) < 4 || abs(work.fraction - off.fraction) < .25f) return null
    val workHigher = work.fraction > off.fraction
    return if (workHigher) "Your energy dipped by evening more often on workdays than on days off."
        else "Your energy dipped by evening more often on days off than on workdays."
}

internal fun energyFinding(days: List<EnergyDay>): String {
    val paired = days.filter { it.drop != null }
    if (paired.isEmpty()) return if (days.none { it.am != null || it.pm != null })
        "There are no energy entries for these dates yet."
        else "Look for days with both check-ins to see how your energy changed by evening."
    if (paired.size < 3) return "Only a few days have both readings. Try a wider date range to see whether anything repeats."
    val down = paired.count { it.drop == true }
    val up = paired.count { it.pm!! > it.am!! }
    return when {
        down == paired.size -> "Every time you checked in twice, you had less energy by evening."
        down > paired.size / 2 -> "On most days you checked in twice, you had less energy by evening."
        up > paired.size / 2 -> "On most days you checked in twice, you had more energy by evening."
        paired.size - down - up > paired.size / 2 -> "Your morning and evening energy usually felt much the same."
        else -> "There wasn’t a consistent change in your energy from morning to evening."
    }
}

internal fun delayedDips(rows: List<EnergyDay>): List<EnergyDay> {
    val higherEvenings = rows.filter { it.complete && it.pm!! > 1 }
    val dips = higherEvenings.filter { it.second!! <= 1 }
    return dips.takeIf { it.size >= 3 && it.size * 3 >= higherEvenings.size * 2 }.orEmpty()
}

internal fun followUpFinding(rows: List<EnergyDay>): String {
    val complete = rows.filter { it.complete }
    if (complete.size < 3) return "There aren’t enough entries covering the evening and both mornings to tell whether a pattern repeats."
    val dips = delayedDips(complete)
    if (dips.isNotEmpty()) {
        return when {
            dips.all { it.next!! <= 1 } -> "Even when you ended the day with medium or higher energy, you often woke up low on energy two mornings in a row."
            dips.all { it.next!! > 1 } -> "Your energy often held up that evening and the next morning, then fell to low or very low two mornings later."
            else -> "Even when your energy was at least medium that evening, it was often low two mornings later. Sometimes the dip had already started the next morning."
        }
    }
    val low = listOf(complete.count { it.pm!! <= 1 }, complete.count { it.next!! <= 1 }, complete.count { it.second!! <= 1 })
    val high = low.max()
    val other = low.sortedDescending()[1]
    if (high == 0) return "On days with all three readings, you had at least medium energy at each check-in."
    if ((high - other) * 4 < complete.size) return "Low energy didn’t consistently stand out at any one of these three check-ins."
    return when (low.indexOf(high)) {
        0 -> "You were more often low on energy that evening than on either of the next two mornings."
        1 -> "You were more often low on energy the next morning than that evening or the morning after."
        else -> "Low energy showed up more often two mornings later than it did that evening or the next morning."
    }
}

internal data class WearableFinding(val groups: List<FindingGroup>, val note: String, val split: Int?)

internal fun wearableFinding(days: List<EnergyDay>, readings: List<WearableReading>, sleep: Boolean): WearableFinding {
    val byDate = readings.associateBy { it.date }
    fun energy(day: EnergyDay) = if (sleep) day.am else day.next
    val pairs = days.mapNotNull { day ->
        val reading = byDate[day.date.toString()] ?: return@mapNotNull null
        val amount = (if (sleep) reading.sleepMinutes else reading.steps) ?: return@mapNotNull null
        if (energy(day) == null) null else day to amount
    }
    val split = pairs.map { it.second }.sorted().getOrNull((pairs.size - 1) / 2)
    val groups = if (split == null) emptyList() else listOf(true, false).map { higher ->
        val rows = pairs.filter { (it.second > split) == higher }.map { it.first }
        val label = if (sleep) (if (higher) "More sleep" else "Less sleep") else if (higher) "More steps" else "Fewer steps"
        FindingGroup(label, rows, rows.count { energy(it)!! <= 1 })
    }
    val whenLow = if (sleep) "on mornings with more recorded sleep" else "the morning after days with more steps"
    val note = when {
        groups.isEmpty() || groups.any { it.days.size < 4 } -> if (sleep)
            "There aren’t enough mornings with different sleep durations and energy readings to compare yet."
            else "There aren’t enough step totals paired with the following morning’s energy to compare yet."
        abs(groups.first().fraction - groups.last().fraction) < .25f -> if (sleep)
            "Low energy was about as common on mornings with more recorded sleep as on mornings with less."
            else "Low energy was about as common after higher and lower step days."
        else -> "Low energy was " + (if (groups.first().fraction > groups.last().fraction) "more" else "less") + " common $whenLow."
    }
    return WearableFinding(groups, note, split)
}
