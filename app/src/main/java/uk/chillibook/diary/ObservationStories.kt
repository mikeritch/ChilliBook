package uk.chillibook.diary

import java.time.format.DateTimeFormatter
import kotlin.math.abs

internal data class ObservationStory(
    val title: String,
    val text: String,
    val main: Connection,
    val related: Connection? = null
)

private const val workId = "factor-Work-false"
private const val householdId = "factor-Household-false"
private const val socialId = "factor-Social-false"

// Keep both comparisons behind a story. Only an explicit No can put a date in the second group.
private fun ObservationSet.workStory(scope: DayScope): ObservationStory? {
    if (scope.name != null) return null
    val work = splits.find { it.id == workId } ?: return null
    val atWork = DayScope("Workdays", scope.dates.filterTo(linkedSetOf()) { work.values[it] == true })
    val off = DayScope("Days off", scope.dates.filterTo(linkedSetOf()) { work.values[it] == false })
    if (minOf(atWork.dates.size, off.dates.size) < 8) return null

    val stories = mutableListOf<ObservationStory>()
    for (part in splits.filter { it.id == householdId || it.id == socialId }) {
        val housework = part.id == householdId
        val action = if (housework) "did housework" else "socialised"
        val title = if (housework) "Balancing work and home" else "Socialising on workdays"
        for (outcome in outcomes.filter { it.id in listOf("energy0", "drop", "wellbeing", "energy1", "energy2") }) {
            val working = contrast(atWork, part, outcome)
            val daysOff = contrast(off, part, outcome)
            if (!working.repeated() || daysOff.smaller < 4) continue
            val phrase = outcome.phrase(working.difference > 0)
            val lead = "On workdays, $phrase when you also $action."
            val follow = when {
                daysOff.repeated() && daysOff.difference * working.difference < 0 ->
                    "On days off, the pattern went the other way. ${outcome.phrase(daysOff.difference > 0).sentence()} when you $action."
                daysOff.similarAcrossPeriod() ->
                    "On days off, ${outcome.similar()} whether you $action or not."
                else -> continue
            }
            stories += ObservationStory(title, "$lead\n\n$follow",
                Connection(atWork, part, working), Connection(off, part, daysOff))
        }
    }
    return stories.maxByOrNull { it.main.score }
}

// Check both times on the same dates before saying a pattern lasted overnight.
private fun ObservationSet.overnight(match: Connection, scopeInHeading: Boolean): ObservationStory? {
    if (match.result.outcome.id !in listOf("energy0", "drop")) return null
    val next = outcomes.first { it.id == "energy1" }
    val dates = match.scope.dates.filterTo(linkedSetOf()) {
        it in match.result.outcome.readings && it in next.readings
    }
    val scope = match.scope.copy(dates = dates)
    val evening = contrast(scope, match.split, match.result.outcome)
    val morning = contrast(scope, match.split, next)
    if (evening.total * 4 < match.result.total * 3 || !evening.repeated() ||
        evening.difference * match.result.difference <= 0) return null
    val follow = when {
        morning.similarAcrossPeriod() ->
            "By the next morning, you were about as likely to wake up low on energy either way."
        morning.repeated() -> {
            val direction = if (morning.difference > 0) "more" else "less"
            val transition = if (morning.difference * evening.difference < 0)
                "By the next morning, the pattern had reversed." else "The difference lasted into the next morning."
            "$transition You woke up low on energy $direction often when ${match.split.condition(match.scope.name != null)}."
        }
        else -> return null
    }
    val main = Connection(scope, match.split, evening)
    val text = main.observation(this, scopeInHeading) + "\n\n" + follow
    return ObservationStory(match.storyTitle(), text, main, Connection(scope, match.split, morning))
}

// Compare sleep duration and feeling refreshed against the very same evenings.
private fun ObservationSet.sleepStory(scope: DayScope): ObservationStory? {
    if (scope.name != null) return null
    val sleep = splits.find { it.id == "sleep-duration" } ?: return null
    val refreshed = splits.find { it.id == "restfulness" } ?: return null
    val days = scope.copy(dates = scope.dates.filterTo(linkedSetOf()) { it in sleep.values && it in refreshed.values })
    val outcome = outcomes.first { it.id == "energy0" }
    val duration = contrast(days, sleep, outcome)
    val waking = contrast(days, refreshed, outcome)
    if (!duration.similarAcrossPeriod() || !waking.repeated()) return null
    val direction = if (waking.difference < 0) "less" else "more"
    val text = "You ended the day low on energy about as often after a longer night’s sleep as after a shorter one." +
        "\n\nHow you felt when you woke up told a different story. When you woke up feeling refreshed, you were $direction likely to run low on energy by evening."
    return ObservationStory("Sleep and the day ahead", text, Connection(days, sleep, duration), Connection(days, refreshed, waking))
}

private fun Connection.storyTitle(): String {
    val name = split.label
    val outcome = result.outcome
    return when {
        split.id.startsWith("sym-") -> {
            val symptom = symptomName(split.id.drop(7)).sentence()
            when {
                outcome.id == "energy2" -> "$symptom and the second morning"
                outcome.id == "energy1" -> "$symptom and the next morning"
                split.id.startsWith("sym-am-") -> "$symptom in the morning"
                else -> "$symptom in the evening"
            }
        }
        split.id == workId -> "Workdays and days off"
        split.id == "factor-Work-true" -> "The day after work"
        split.id == "factor-Social-true" -> "The day after socialising"
        split.id == "factor-Household-true" -> "The day after housework"
        split.id == "rest-count" -> "Taking more than one break"
        split.id == "late-rest" -> "Resting in the evening"
        split.id == "worklength" -> "Full and shorter workdays"
        split.id == "restfulness" -> "How you felt on waking"
        split.id == "sleep-duration" -> "After a longer night’s sleep"
        split.id == "weekend" -> "Weekdays and weekends"
        split.id == "effort" -> "Days that took more effort"
        split.id == "movement" -> "Physical activity and time upright"
        split.id == "repeat" -> "Working two days in a row"
        split.id == "starting" -> "Starting the day low on energy"
        split.id == "evening" -> "After a low-energy evening"
        else -> name
    }
}

// A tag may cover every Yes date even when an explicit No has no activity log.
private fun Connection.sameFinding(other: Connection): Boolean {
    if (result.outcome.id != other.result.outcome.id || result.difference * other.result.difference <= 0 ||
        result.yes.toSet() != other.result.yes.toSet()) return false
    if (result.no.toSet() == other.result.no.toSet()) return true
    if (scope.name != other.scope.name || split.category != "Activities" || other.split.category != "Activities") return false
    val overlap = result.no.intersect(other.result.no.toSet()).size
    return overlap * 4 >= 3 * minOf(result.no.size, other.result.no.size) &&
        abs(result.difference - other.result.difference) < .15
}

private fun ObservationSet.combinedTitle(match: Connection): String? {
    if (match.scope.name != null) return null
    val (tag, title) = when (match.split.id) {
        workId -> "Meetings" to "Work and meetings"
        socialId -> "Call" to "Socialising and calls"
        else -> return null
    }
    val logged = splits.find { it.id == "logged-$tag" } ?: return null
    val recorded = logged.values.filterValues { it }.keys
    return title.takeIf { recorded == match.split.values.filterValues { it }.keys }
}

// Compare the same calendar windows used in the energy overview. Don't infer a turning point.
internal data class WorkPeriods(
    val first: Connection, val last: Connection, val workChanged: Boolean, val change: Double
)

internal fun ObservationSet.workPeriods(match: Connection): WorkPeriods? {
    if (dates.size < 42 || match.split.id != workId || match.scope.name != null ||
        match.result.outcome.id != "energy0") return null
    val fmt = DateTimeFormatter.ofPattern(if (dates.first().year == dates.last().year) "d MMM" else "d MMM yy")
    val groups = (0..2).map { i ->
        val part = dates.subList(i * dates.size / 3, (i + 1) * dates.size / 3)
        val scope = DayScope(part.first().format(fmt) + " – " + part.last().format(fmt), part.intersect(match.scope.dates))
        val result = contrast(scope, match.split, match.result.outcome)
        if (result.smaller < 4 || result.total * 2 < part.size) return null
        Connection(scope, match.split, result)
    }
    fun rate(c: Connection, work: Boolean): Double {
        val rows = if (work) c.result.yes else c.result.no
        return c.result.hits(rows).toDouble() / rows.size
    }
    val workChange = rate(groups.last(), true) - rate(groups.first(), true)
    val offChange = rate(groups.last(), false) - rate(groups.first(), false)
    val atWork = abs(workChange) >= .25 && abs(offChange) < .15
    val off = abs(offChange) >= .25 && abs(workChange) < .15
    if (!atWork && !off) return null
    return WorkPeriods(groups.first(), groups.last(), atWork, if (atWork) workChange else offChange)
}

private fun ObservationSet.workOverTime(match: Connection): ObservationStory? {
    val (first, last, atWork, change) = workPeriods(match) ?: return null
    val where = if (atWork) "workdays" else "days off"
    val other = if (atWork) "days off" else "workdays"
    val how = if (change > 0) "more" else "less"
    val span = if (dates.size == 90) "30 days" else "third of this period"
    val lead = "By evening, you were low on energy $how often on $where in the final $span than in the first. On $other, that hardly changed."
    val meetings = combinedTitle(match)
    val note = if (meetings != null) " You logged a meeting on every workday, so it’s hard to separate the two." else ""
    return ObservationStory(meetings ?: "Workdays and days off", lead + note, first, last)
}

// Compare an activity across the diary and within another activity without conflating the groups.
private fun List<Connection>.overlappingActivities(): List<ObservationStory> {
    val stories = mutableListOf<ObservationStory>()
    for (all in this) {
        if (all.scope.name != null || all.result.outcome.id != "wellbeing" ||
            !all.split.id.startsWith("logged-")) continue
        val logged = all.split.values.filterValues { it }.keys
        val subset = firstOrNull { other ->
            other.scope.name != null && other.split.id in listOf(workId, socialId, householdId) &&
                other.result.outcome.id == all.result.outcome.id && other.result.difference * all.result.difference > 0 &&
                logged == other.split.values.filterValues { it }.keys &&
                stories.none { it.related == other }
        } ?: continue
        val frequency = if (all.result.difference > 0) "more" else "less"
        val action = subset.split.condition(scoped = true)
        val lead = if (all.split.label == "Meetings" && subset.split.id == workId)
            "You logged meetings on every workday. Those days were $frequency likely to feel rough than other days with activities."
        else "${activityIntro(all.split.label)}you had a rough day $frequency often than on other days you logged activities.".sentence()
        val follow = "${subset.scope.intro}rough days were $frequency common if $action."
        val title = when (subset.split.id) {
            workId -> "Work and ${all.split.label.lowercase()}"
            socialId -> "Socialising and ${all.split.label.lowercase()}"
            else -> "Housework and ${all.split.label.lowercase()}"
        }
        stories += ObservationStory(title, "$lead $follow", all, subset)
    }
    return stories
}

internal suspend fun ObservationSet.stories(scope: DayScope, index: PatternIndex): List<ObservationStory> {
    val work = workStory(scope)
    val sleep = sleepStory(scope)
    val candidates = highlights(scope)
        .filterNot { sleep != null && it.scope.name == null && it.split.id == "restfulness" && it.result.outcome.id == "energy0" }
        .filterNot { work != null && it.result.outcome.id == work.main.result.outcome.id &&
            ((it.scope.name == "Work" && it.split.id == work.main.split.id) ||
                (it.scope.name == work.main.split.label && it.split.id == workId)) }
    val matches = mutableListOf<Connection>()
    for (candidate in candidates) {
        val existing = matches.indexOfFirst { it.sameFinding(candidate) }
        if (existing == -1) matches += candidate
        else if (candidate.split.id.startsWith("factor-") && matches[existing].split.id.startsWith("logged-"))
            matches[existing] = candidate
    }
    val overlaps = matches.overlappingActivities()
    val stories = matches.filterNot { match ->
        overlaps.any { it.main == match || it.related == match }
    }.map { match ->
        workOverTime(match)?.let { return@map it }
        val title = combinedTitle(match) ?: match.storyTitle()
        overnight(match, scope.name != null)?.let { return@map it.copy(title = title) }
        val finding = match.observation(this, scopeInHeading = scope.name != null)
        val sameStart = if ('\n' in finding) null else match.sameStart(index)?.second
        val text = if (sameStart != null && sameStart.result.similarAcrossPeriod())
            "$finding\n\nThat difference all but disappeared when you started the day with the same amount of energy."
        else finding
        ObservationStory(title, text, match)
    }
    val seen = mutableSetOf<String>()
    val (first, later) = stories.partition { seen.add(it.main.split.id) }
    val ordered = listOfNotNull(work, sleep) + overlaps + first.sortedByDescending {
        when {
            it.main.scope.name != null && it.related?.scope?.name != null && it.main.split.id == workId -> 3
            it.main.result.outcome.id in listOf("energy1", "energy2") -> 2
            it.title != it.main.storyTitle() || it.text.contains('\n') || it.related != null -> 2
            else -> 1
        }
    } + later
    val endings = mutableSetOf<String>()
    return ordered.distinctBy { it.text }.map { story ->
        val ending = story.text.substringAfter("\n\n", "")
        if (ending.isEmpty() || story.related?.result?.similarAcrossPeriod() != true || endings.add(ending)) story
        else story.copy(text = story.text.substringBefore("\n\n"), related = null)
    }
}
