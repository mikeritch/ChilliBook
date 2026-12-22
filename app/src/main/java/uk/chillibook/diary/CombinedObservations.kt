package uk.chillibook.diary

import java.time.LocalDate
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlin.math.abs
import kotlin.math.sqrt

// Only explicit observations enter either group. A missing key means unknown.
internal data class DaySplit(
    val id: String, val label: String, val positive: String, val negative: String,
    val whenPositive: String, val whenNegative: String, val category: String,
    val values: Map<LocalDate, Boolean>, val explanation: String = ""
)

internal data class DayScope(val name: String?, val dates: Set<LocalDate>) {
    val label get() = name ?: "All days"
    val intro get() = activityIntro(name)
}

internal fun activityIntro(name: String?) = when (name) {
    null -> ""
    "Work" -> "On workdays, "
    "Household" -> "On days you did housework, "
    "Socialising" -> "On days you socialised, "
    REST_GROUP -> "On days you rested or napped, "
    "Shopping" -> "On shopping days, "
    "Cooking" -> "On days you cooked, "
    "Cleaning" -> "On days you cleaned, "
    "Walking" -> "On days you went for a walk, "
    "Rest", "Quiet rest" -> "On days you rested, "
    "Nap" -> "On days you had a nap, "
    "Meetings" -> "On days you had meetings, "
    "Call" -> "On days you had a call, "
    "Commute" -> "On days you commuted, "
    "Visit" -> "On days you recorded a visit, "
    "Meal out" -> "On days you ate out, "
    "Coffee/Pub" -> "On days you went out for coffee or to the pub, "
    "Focused work" -> "On days you did focused work, "
    "Laundry" -> "On days you did laundry, "
    else -> "On days you recorded “${name.removePrefix("Context · ")}”, "
}

internal data class ObservationReading(val hit: Boolean, val value: String)
internal data class Outcome(
    val id: String, val label: String, val event: String, val lag: Int,
    val readings: Map<LocalDate, ObservationReading>, val symptom: String? = null
)
internal data class ObservationSet(
    val scopes: List<DayScope>, val splits: List<DaySplit>, val outcomes: List<Outcome>,
    val dates: List<LocalDate>
)

internal fun PatternIndex.observationSet(start: LocalDate, end: LocalDate): ObservationSet {
    val dates = dateSequence(start, end).toList()
    val recorded = diary.dates().asSequence().map(LocalDate::parse).filter { it in start..end }.toSet()
    val scopes = buildList {
        add(DayScope(null, recorded))
        activityFrequency(start, end).cells.forEach { (name, cells) ->
            val found = cells.flatMap { it.dates }.toSet()
            if (found.isNotEmpty()) add(DayScope(name, found))
        }
        diary.days.asSequence().filter { it.date in start.toString()..end.toString() }
            .flatMap { day -> day.context.map { it to LocalDate.parse(day.date) } }.groupBy({ it.first }, { it.second })
            .forEach { (name, days) -> add(DayScope("Context · $name", days.toSet())) }
    }
    val symptoms = recordedSymptoms(start, end).keys
    fun answers(test: (LocalDate) -> Boolean?) = dates.mapNotNull { d -> test(d)?.let { d to it } }.toMap()
    val splits = buildList {
        for (name in symptoms) {
            for (pm in listOf(true, false)) {
                val slot = if (pm) "pm" else "am"
                val time = if (pm) "evening" else "morning"
                val values = answers { d -> metric(d, slot, name)?.takeIf { it in severityLabels.indices }?.let { it >= 2 } }
                val mild = values.keys.none { metric(it, slot, name) == 0 }
                add(DaySplit("sym-$slot-$name", "$name · $time", "Moderate or strong", if (mild) "Mild" else "Mild or none",
                    "you rated $time ${name.lowercase()} moderate or strong",
                    "you rated it ${if (mild) "mild" else "mild or absent"}", "Symptoms", values,
                    "This compares $time ratings for ${symptomName(name)}. Days without a rating don’t count."))
            }
        }
        for (factor in Factor.entries) {
            val (yes, no, action) = when (factor) {
                Factor.Work -> Triple("Workday", "Day off", "worked")
                Factor.Social -> Triple("Socialised", "Didn’t socialise", "socialised")
                Factor.Household -> Triple("Household tasks", "No household tasks", "did household tasks")
            }
            for (previous in listOf(false, true)) {
                val time = if (previous) " the day before" else " that day"
                add(DaySplit("factor-$factor-$previous", factor.label + if (previous) " · day before" else "",
                    yes, no, "you $action$time", "you didn’t", "Activities",
                    answers { d -> (if (previous) d.minusDays(1) else d).takeIf { it >= start }?.let { status(it, factor) } },
                    "Your answers and activities show whether you $action$time."))
            }
        }
        addAll(extraContexts(start, end))
        // A write-in or a sub-activity has no "No" button. Compare logging, never absence.
        val activityDays = recorded.filter { activities[it.toString()].orEmpty().isNotEmpty() }
        for (other in scopes) {
            val tag = other.name ?: continue
            if (tag in categoryTags || tag == REST_GROUP || tag.startsWith("Context · ")) continue
            add(DaySplit("logged-$tag", tag, "Logged", "Other entries only",
                "you logged “$tag”", "you logged other activities only", "Activities",
                activityDays.associateWith { it in other.dates },
                "These are days when you recorded activities. You may have done “$tag” on other days too."))
        }
        add(DaySplit("repeat", "Consecutive workdays", "Worked both days", "After a day off",
            "you worked two days in a row", "you worked after a day off", "Activities",
            answers { d -> if (d > start && status(d, Factor.Work) == true) status(d.minusDays(1), Factor.Work) else null }))
        add(DaySplit("demands", "Thinking and concentration", "Thinking logged", "Other demands only",
            "you logged an activity that took concentration", "you logged other demands only", "Activities",
            answers { d -> activities[d.toString()]?.flatMap { it.demands }?.takeIf { it.isNotEmpty() }?.contains("Thinking") }))
        add(DaySplit("late-rest", "Rest timing", "Evening rest", "Earlier only",
            "you rested in the evening", "you only logged earlier rests", "Rest",
            answers { d ->
                val rests = activities[d.toString()].orEmpty().filter { it.restKind != null || "Quiet rest" in it.tags }
                when {
                    rests.any { it.restPeriod == "Evening" } -> true
                    rests.isEmpty() || rests.any { it.restPeriod == null } -> null
                    else -> false
                }
            }))
        add(DaySplit("starting", "Morning energy", "Started low", "Medium or higher",
            "you started the day low on energy", "you had more energy to start with", "Energy",
            answers { d -> metric(d, "am", null)?.let { it <= 1 } }))
        add(DaySplit("evening", "Evening energy", "Ended low", "Medium or higher",
            "you ended the day low on energy", "you had more energy that evening", "Energy",
            answers { d -> metric(d, "pm", null)?.let { it <= 1 } }))
        add(DaySplit("weekend", "Day of the week", "Weekend", "Weekday",
            "it was the weekend", "it was a weekday", "Daily life", answers { it.dayOfWeek.value >= 6 }))
        add(DaySplit("effort", "Activity effort", "High effort", "Light or moderate",
            "you logged a high-effort activity", "you logged only lighter efforts", "Activities",
            answers { d -> activities[d.toString()]?.mapNotNull { it.effort }?.takeIf { it.isNotEmpty() }?.contains("High") }))
        add(DaySplit("worklength", "Time at work", "Full day", "Part day",
            "you worked a full day", "you worked part of the day", "Activities",
            answers { d -> activities[d.toString()]?.mapNotNull { it.workLength }?.distinct()?.singleOrNull()?.let { it == "Full day" } }))
        val meds = diary.doses.filter { !it.asNeeded && it.date in start.toString()..end.toString() }
            .groupBy { it.courseId to it.slot }
        for ((key, doses) in meds) {
            val name = diary.courses.firstOrNull { it.id == key.first }?.name ?: continue
            val slot = if (key.second == "am") "morning" else "evening"
            add(DaySplit("med-$key", "$name · $slot", "Marked taken", "Marked skipped",
                "you marked the $slot dose of $name as taken", "you marked it as skipped", "Medication",
                doses.associate { LocalDate.parse(it.date) to (it.status == "Taken") },
                "This compares doses you marked as taken or skipped. It leaves out assumed doses and can’t show whether the medicine caused a change."))
        }
    }.filter { it.values.isNotEmpty() }
    val outcomes = buildList {
        fun outcome(id: String, title: String, event: String, lag: Int, symptom: String? = null,
                    read: (LocalDate) -> ObservationReading?) {
            val readings = dates.mapNotNull { date ->
                val follow = date.plusDays(lag.toLong())
                if (follow > end) null else read(follow)?.let { date to it }
            }.toMap()
            if (readings.isNotEmpty() || id.startsWith("energy")) add(Outcome(id, title, event, lag, readings, symptom))
        }
        val times = listOf("that evening", "the next morning", "two mornings later", "three mornings later")
        for ((lag, time) in times.withIndex()) {
            outcome("energy$lag", time.replaceFirstChar { it.uppercase() }, "low energy $time", lag) { d ->
                metric(d, if (lag == 0) "pm" else "am", null)?.let { ObservationReading(it <= 1, energyLabels[it]) }
            }
        }
        outcome("drop", "Energy dip by evening", "a drop in energy by evening", 0) { d ->
            val am = metric(d, "am", null)
            val pm = metric(d, "pm", null)
            if (am == null || pm == null) null else ObservationReading(pm < am, "${energyLabels[am]} → ${energyLabels[pm]}")
        }
        outcome("wellbeing", "A rough day", "a rough or very rough day", 0) { d ->
            days[d.toString()]?.wellbeing?.let { ObservationReading(it <= 1, wellbeingLabels[it]) }
        }
        outcome("stress", "A stressful day", "a very or extremely stressful day", 0) { d ->
            days[d.toString()]?.stress?.let { ObservationReading(it >= 3, stressLabels[it]) }
        }
        outcome("rebound", "Energy improved overnight", "more energy the next morning than the evening before", 1) { d ->
            val pm = metric(d.minusDays(1), "pm", null)
            val am = metric(d, "am", null)
            if (pm == null || am == null) null else ObservationReading(am > pm, "${energyLabels[pm]} → ${energyLabels[am]}")
        }
        outcome("delayed", "A later dip", "a dip to low energy on the second morning after a better first morning", 2) { d ->
            val next = metric(d.minusDays(1), "am", null)
            val second = metric(d, "am", null)
            if (next == null || second == null || next <= 1) null else
                ObservationReading(second <= 1, "${energyLabels[next]} → ${energyLabels[second]}")
        }
        outcome("recovery", "Energy back up by day two", "a return to at least medium energy after a low first morning", 2) { d ->
            val next = metric(d.minusDays(1), "am", null)
            val second = metric(d, "am", null)
            if (next == null || second == null || next > 1) null else
                ObservationReading(second > 1, "${energyLabels[next]} → ${energyLabels[second]}")
        }
        outcome("refreshed", "Waking refreshed", "waking mostly or fully refreshed the next morning", 1) { d ->
            checks[d.toString() to "am"]?.sleep?.let { ObservationReading(it >= 2, sleepLabels[it]) }
        }
        for (name in symptoms) for (lag in 0..2) {
            outcome("sym-$lag-$name", "$name · ${times[lag]}", "moderate or strong ${symptomName(name)} ${times[lag]}", lag, name) { d ->
                metric(d, if (lag == 0) "pm" else "am", name)?.takeIf { it in severityLabels.indices }
                    ?.let { ObservationReading(it >= 2, severityLabels[it]) }
            }
        }
    }
    return ObservationSet(scopes, splits, outcomes, dates)
}

internal fun DaySplit.allows(outcome: Outcome): Boolean = when (id) {
    "evening" -> outcome.lag > 0 && outcome.id != "rebound"
    "stress" -> outcome.id != "stress"
    "starting" -> outcome.id != "drop"
    else -> outcome.lag != 0 || id != "sym-pm-${outcome.symptom}"
}

internal data class Contrast(val yes: List<LocalDate>, val no: List<LocalDate>, val outcome: Outcome) {
    fun hits(dates: List<LocalDate>) = dates.count { outcome.readings.getValue(it).hit }
    val smaller = minOf(yes.size, no.size)
    val difference = if (smaller == 0) 0.0 else hits(yes).toDouble() / yes.size - hits(no).toDouble() / no.size
    val total = yes.size + no.size
    fun repeated() = smaller >= 4 && abs(difference) >= .25 && bothHalves { it * difference > 0 }

    fun similarAcrossPeriod() = smaller >= 4 && abs(difference) < .15 && bothHalves { abs(it) < .25 }

    private fun bothHalves(test: (Double) -> Boolean): Boolean {
        val ordered = (yes + no).sorted()
        val middle = ordered[ordered.size / 2]
        return listOf(true, false).all { early ->
            val half = Contrast(yes.filter { (it < middle) == early }, no.filter { (it < middle) == early }, outcome)
            half.smaller >= 2 && test(half.difference)
        }
    }
}

internal fun contrast(scope: DayScope, split: DaySplit, outcome: Outcome): Contrast {
    val yes = mutableListOf<LocalDate>()
    val no = mutableListOf<LocalDate>()
    for (date in scope.dates) {
        if (date !in outcome.readings) continue
        when (split.values[date]) {
            true -> yes.add(date)
            false -> no.add(date)
            null -> Unit
        }
    }
    return Contrast(yes, no, outcome)
}

internal data class Connection(val scope: DayScope, val split: DaySplit, val result: Contrast) {
    val key get() = Triple(scope.label, split.id, result.outcome.id)
    val score get() = abs(result.difference) * sqrt(result.smaller.toDouble())
}

// Select by coverage only, before examining which way the difference goes.
internal fun Connection.sameStart(index: PatternIndex): Pair<Int, Connection>? {
    if (split.id == "starting" || result.smaller < 4) return null
    return energyLabels.indices.map { level ->
        val subset = scope.copy(dates = scope.dates.filterTo(linkedSetOf()) { index.metric(it, "am", null) == level })
        level to Connection(subset, split, contrast(subset, split, result.outcome))
    }.filter { it.second.result.smaller >= 3 }
        .maxWithOrNull(compareBy({ it.second.result.smaller }, { it.second.result.total }))
}

internal fun ObservationSet.suggestions(scope: DayScope): List<Connection> {
    val candidates = mutableListOf<Connection>()
    for (split in splits) {
        if (split.category == "Medication" || split.values.size < 8 || split.id == "logged-${scope.name}") continue
        val positives = scope.dates.count { split.values[it] == true }
        if (positives < 4 || scope.dates.size - positives < 4) continue
        for (outcome in outcomes) {
            if (!split.allows(outcome)) continue
            val comparison = contrast(scope, split, outcome)
            if (comparison.repeated()) candidates.add(Connection(scope, split, comparison))
        }
    }
    return candidates.sortedByDescending { it.score }.distinctBy { it.split.id }
}

// The main view includes discoveries within an activity, not just across the whole diary.
internal suspend fun ObservationSet.highlights(scope: DayScope): List<Connection> {
    if (scope.dates.size < 8) return emptyList()
    val whole = suggestions(scope)
    if (scope.name != null) return whole
    val specific = scopes.drop(1).filter { it.dates.size >= 12 }.distinctBy { it.dates }.mapNotNull { subset ->
        currentCoroutineContext().ensureActive()
        suggestions(subset).firstOrNull { match ->
            match.result.smaller >= 5 && abs(match.result.difference) >= .35 &&
                !match.split.id.startsWith("logged-")
        }
    }.sortedByDescending { it.score }
    return buildList {
        for (i in 0 until maxOf(whole.size, specific.size)) {
            specific.getOrNull(i)?.let { add(it) }
            whole.getOrNull(i)?.let { add(it) }
        }
    }.distinctBy { it.split.id to it.result.outcome.id }
}
