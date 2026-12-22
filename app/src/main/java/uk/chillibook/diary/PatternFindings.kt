package uk.chillibook.diary

import java.time.LocalDate
import java.time.format.DateTimeFormatter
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

internal data class PeriodFinding(val note: String, val groups: List<FindingGroup>, val morning: Boolean)

// Split calendar dates before dropping gaps. A missing week must stay missing.
internal fun energyTrend(days: List<EnergyDay>): PeriodFinding? {
    if (days.size < 21) return null
    val weekly = days.size <= 35 && days.size % 7 == 0
    if (!weekly && days.size < 42) return null
    val count = if (weekly) days.size / 7 else 3
    val fmt = DateTimeFormatter.ofPattern(if (days.first().date.year == days.last().date.year) "d MMM" else "d MMM yy")
    fun trend(morning: Boolean): PeriodFinding? {
        fun energy(day: EnergyDay) = if (morning) day.am else day.pm
        val groups = (0 until count).map { n ->
            val part = days.subList(n * days.size / count, (n + 1) * days.size / count)
            val rows = part.filter { energy(it) != null }
            if (rows.size * 2 < part.size) return null
            FindingGroup(part.first().date.format(fmt) + " – " + part.last().date.format(fmt),
                rows, rows.count { energy(it)!! <= 1 })
        }
        val rates = groups.map { it.fraction }
        val delta = rates.last() - rates.first()
        val verb = if (morning) "woke up" else "finished the day"
        val note = if (weekly) {
            val earlier = rates.dropLast(1)
            val last = rates.last()
            val change = when {
                last - earlier.max() >= .25f -> "more"
                earlier.min() - last >= .25f -> "less"
                else -> return null
            }
            when (last) {
                1f -> if (morning) "Low-energy mornings became more common in the final week. You felt that way every morning you checked in."
                      else "You ended every evening you recorded in the final week low on energy. That happened less often in each of the earlier weeks."
                0f -> if (morning) "You sometimes woke up low on energy in the earlier weeks. None of the mornings you recorded in the final week felt that way."
                      else "You sometimes ended the day low on energy in the earlier weeks. You didn’t record any evenings like that in the final week."
                else -> "In the final week, you $verb low on energy $change often than in any of the earlier weeks."
            }
        } else {
            val change = if (delta > 0) "more" else "less"
            val span = if (days.size == 90) "30 days" else "third of this period"
            when {
                abs(delta) >= .2f && (rates[1] - rates[0]) * delta > 0 && (rates[2] - rates[1]) * delta > 0 ->
                    "You $verb low on energy $change often as the weeks went by. It was ${if (delta > 0) "most" else "least"} common in the final $span."
                abs(delta) >= .2f -> "You $verb low on energy $change often in the last $span than in the first."
                rates[1] - maxOf(rates.first(), rates.last()) >= .25f ->
                    "You $verb low on energy more often in the middle $span than at either end."
                minOf(rates.first(), rates.last()) - rates[1] >= .25f ->
                    "You $verb low on energy less often in the middle $span than at either end."
                else -> return null
            }
        }
        return PeriodFinding(note, groups, morning)
    }
    return trend(false) ?: trend(true)
}

private fun weekInBrief(days: List<EnergyDay>): String? {
    val mornings = days.mapNotNull { it.am }
    val evenings = days.filter { it.pm != null }
    if (mornings.size < 4 || evenings.size < 4) return null
    val low = mornings.count { it <= 1 }
    val lead = when {
        low == mornings.size -> "You woke up low on energy every morning you recorded."
        low > mornings.size / 2 -> "You woke up low on energy most mornings that week."
        low == 0 -> "You didn’t record any low-energy mornings that week."
        else -> "Your energy varied from one morning to the next."
    }
    val best = evenings.maxOf { it.pm!! }
    val worst = evenings.minOf { it.pm!! }
    val peak = evenings.singleOrNull { it.pm == best }
    val dip = evenings.singleOrNull { it.pm == worst }
    val day = DateTimeFormatter.ofPattern("EEEE", java.util.Locale.UK)
    val detail = when {
        best == worst -> "Your evening energy stayed the same throughout the week."
        peak != null && best > 1 -> "Your best evening for energy was ${peak.date.format(day)}."
        dip != null -> "Your lowest evening came on ${dip.date.format(day)}."
        low > mornings.size / 2 && evenings.all { it.pm!! <= 1 } -> "Your energy was low in the evenings too."
        else -> return null
    }
    return "$lead $detail"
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
    return when {
        workHigher && work.fraction > .5f && off.fraction < .5f ->
            "Most workdays ended with less energy than you’d had that morning. On days off, your energy usually held up until evening."
        !workHigher && off.fraction > .5f && work.fraction < .5f ->
            "Your energy usually held up on workdays. On days off, you often had less energy by evening."
        workHigher -> "Your energy dipped by evening more often on workdays than on days off."
        else -> "Your energy dipped by evening more often on days off than on workdays."
    }
}

internal fun energyFinding(days: List<EnergyDay>): String {
    val paired = days.filter { it.drop != null }
    if (paired.isEmpty()) return if (days.none { it.am != null || it.pm != null })
        "You haven’t recorded your energy for these dates."
        else "No day has both a morning and an evening energy entry."
    if (days.size == 7 && paired.map { it.pm!!.compareTo(it.am!!) }.distinct().size > 1) {
        weekInBrief(days)?.let { return it }
    }
    if (paired.size < 3) return "Only a few days have both energy entries. Try a longer date range."
    val down = paired.count { it.drop == true }
    val up = paired.count { it.pm!! > it.am!! }
    val period = when (days.size) {
        7 -> "that week"
        28 -> "those four weeks"
        else -> "that period"
    }
    val same = paired.size - down - up
    val comparison = when {
        down > paired.size / 2 -> "less energy by evening"
        up > paired.size / 2 -> "more energy by evening"
        same > paired.size / 2 -> "the same energy in the morning and evening"
        else -> return "Your morning and evening entries showed no consistent change during $period."
    }
    val every = maxOf(down, up, same) == paired.size
    val frequency = if (every) "every day" else "most days"
    return "During $period, you had $comparison on $frequency with both entries."
}

internal fun delayedDips(rows: List<EnergyDay>): List<EnergyDay> {
    val higherEvenings = rows.filter { it.complete && it.pm!! > 1 }
    val dips = higherEvenings.filter { it.second!! <= 1 }
    return dips.takeIf { it.size >= 3 && it.size * 3 >= higherEvenings.size * 2 }.orEmpty()
}

internal fun followUpFinding(rows: List<EnergyDay>): String {
    val complete = rows.filter { it.complete }
    if (complete.size < 3) return "There aren’t enough entries to compare that evening with the next two mornings."
    val dips = delayedDips(complete)
    if (dips.isNotEmpty()) {
        return when {
            dips.all { it.next!! <= 1 } -> "Even when your energy held up that evening, you often woke up low on energy the next two mornings."
            dips.all { it.next!! > 1 } -> "Your energy often held up that evening and the next morning. The dip tended to come two mornings later."
            else -> "Even when your energy held up that evening, it was often low two mornings later. Sometimes it was low the first morning too."
        }
    }
    val low = listOf(complete.count { it.pm!! <= 1 }, complete.count { it.next!! <= 1 }, complete.count { it.second!! <= 1 })
    val high = low.max()
    val other = low.sortedDescending()[1]
    if (high == 0) return "You didn’t report feeling low on energy that evening or on either of the next two mornings on days when you filled in all three entries."
    if ((high - other) * 4 < complete.size) return "There was no clear time when you were most likely to feel low on energy."
    return when (low.indexOf(high)) {
        0 -> "You were more likely to feel low on energy that evening than on either of the next two mornings."
        1 -> "You were most likely to feel low on energy the next morning."
        else -> "You were most likely to feel low on energy two mornings later."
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
    val note = when {
        groups.isEmpty() || groups.any { it.days.size < 4 } -> if (sleep)
            "There aren’t enough entries to compare how you felt after longer and shorter nights."
            else "There aren’t enough days with both a step count and an energy entry the next morning."
        groups.all { it.hits == 0 } -> "You didn’t feel low on energy on any of these mornings."
        groups.all { it.hits == it.days.size } -> "You woke up low on energy on each of these mornings."
        abs(groups.first().fraction - groups.last().fraction) < .25f -> if (sleep)
            "You woke up low on energy about as often after a long night’s sleep as after a shorter one."
            else "You were about as likely to wake up low on energy whether you’d taken more steps or fewer the day before."
        else -> {
            val frequency = if (groups.first().fraction > groups.last().fraction) "more" else "less"
            if (sleep) "You woke up low on energy $frequency often after a longer night’s sleep."
            else "You woke up low on energy $frequency often after days when you’d taken more steps."
        }
    }
    return WearableFinding(groups, note, split)
}
