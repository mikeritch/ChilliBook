package uk.chillibook.diary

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

internal suspend fun ObservationSet.stories(scope: DayScope, index: PatternIndex): List<ObservationStory> {
    val work = workStory(scope)
    val sleep = sleepStory(scope)
    val matches = highlights(scope)
        .filterNot { sleep != null && it.scope.name == null && it.split.id == "restfulness" && it.result.outcome.id == "energy0" }
        .filterNot { work != null && it.result.outcome.id == work.main.result.outcome.id &&
            ((it.scope.name == "Work" && it.split.id == work.main.split.id) ||
                (it.scope.name == work.main.split.label && it.split.id == workId)) }
        // A diary may record a meeting on every workday. Count that comparison once.
        .distinctBy { Triple(it.result.outcome.id, it.result.yes.toSet(), it.result.no.toSet()) }
    val stories = matches.map { match ->
        overnight(match, scope.name != null)?.let { return@map it }
        val finding = match.observation(this, scopeInHeading = scope.name != null)
        val sameStart = if ('\n' in finding) null else match.sameStart(index)?.second
        val text = if (sameStart != null && sameStart.result.similarAcrossPeriod())
            "$finding\n\nThat difference all but disappeared when you started the day with the same amount of energy."
        else finding
        ObservationStory(match.storyTitle(), text, match)
    }
    // Lead with distinct topics. A second finding about a topic is still available further down.
    val seen = mutableSetOf<String>()
    val (first, later) = stories.partition { seen.add(it.main.split.id) }
    return listOfNotNull(work, sleep) + first.sortedByDescending { it.text.contains('\n') } + later
}
