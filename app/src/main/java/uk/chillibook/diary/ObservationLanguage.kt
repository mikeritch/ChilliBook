package uk.chillibook.diary

import kotlin.math.abs

// Use the same anchor days when describing how a difference changed overnight.
internal fun Connection.pairedMornings(set: ObservationSet): Pair<Contrast, Contrast>? {
    if (result.outcome.id !in listOf("energy1", "energy2")) return null
    val next = set.outcomes.first { it.id == "energy1" }
    val second = set.outcomes.first { it.id == "energy2" }
    val both = scope.copy(dates = scope.dates.filterTo(linkedSetOf()) { it in next.readings && it in second.readings })
    return contrast(both, split, next) to contrast(both, split, second)
}

private fun DaySplit.condition(scoped: Boolean): String = when {
    id.startsWith("sym-") -> {
        val slot = if (id.startsWith("sym-pm")) "that evening" else "at the start of the day"
        val symptom = symptomName(id.drop(7))
        "your $symptom ${if (symptom == "flu-like symptoms") "were" else "was"} worse $slot"
    }
    id == "stress" -> "the day felt more stressful"
    id == "restfulness" -> "you woke up feeling more refreshed"
    id == "movement" -> "your activities involved physical effort or being upright"
    id == "effort" -> "you did something that took a lot of effort"
    id == "rest-count" -> "you rested or napped more than once"
    id == "rest" -> "you took a rest or had a nap"
    id == "nap" -> "you had a nap"
    id == "caffeine" || id == "alcohol" -> "you had $id in the evening"
    id.startsWith("factor-") && id.endsWith("-false") -> {
        val verb = whenPositive.removePrefix("you ").removeSuffix(" that day")
        if (scoped) "you also $verb" else "you $verb"
    }
    else -> whenPositive
}

internal fun symptomName(name: String) = when (name) {
    "Dizzy when upright" -> "dizziness when upright"
    "Flu-like feeling" -> "flu-like symptoms"
    "Headache" -> "headache"
    "Other" -> "other symptom"
    else -> name.lowercase()
}

private fun Outcome.phrase(more: Boolean): String {
    val often = if (more) "more often" else "less often"
    val likely = if (more) "more likely" else "less likely"
    return when (id) {
        "energy0" -> "you ended the day low on energy $often"
        "energy1", "energy2", "energy3" -> "you were $likely to feel low on energy ${label.lowercase()}"
        "wellbeing" -> "you were $likely to have a rough day"
        "stress" -> "you were $likely to find the day very stressful"
        "drop" -> "your energy fell by evening $often"
        "delayed" -> "you were $likely to feel low on energy on the second morning after feeling better on the first"
        "recovery" -> "you were $likely to get back to at least medium energy on the second morning after a low first morning"
        "rebound" -> "your energy picked up overnight $often"
        "refreshed" -> "you were $likely to wake up feeling refreshed the next morning"
        else -> if (symptom == "Headache") "you were $likely to have a $event"
            else "you were $likely to have $event"
    }
}

private fun Connection.finding(scopeInHeading: Boolean = false): String {
    val condition = split.condition(scope.name != null)
    val outcome = result.outcome.phrase(result.difference > 0)
    val words = when {
        scope.name != null && !scopeInHeading -> scope.intro + outcome + " if " + condition
        split.id.startsWith("logged-") && categoryTags.values.any { split.label in it } ->
            activityIntro(split.label) + outcome
        split.id.startsWith("factor-") && split.id.endsWith("-true") ->
            "$outcome if $condition"
        split.id.startsWith("logged-") -> "on days you recorded “${split.id.removePrefix("logged-")}”, $outcome"
        split.id == "weekend" -> "$outcome at weekends than on weekdays"
        split.id == "repeat" -> "$outcome when you worked two days in a row than when you worked after a day off"
        split.id == "worklength" -> "$outcome on full workdays than on shorter ones"
        split.id == "nap" -> "$outcome when you napped than when you rested without a nap"
        split.id == "sleep-duration" -> "after a longer night’s sleep, $outcome"
        split.id == "steps" -> "on days you took more steps, $outcome"
        split.id.startsWith("sym-") || result.outcome.lag > 0 -> "when $condition, $outcome"
        else -> "$outcome when $condition"
    }
    return words.replaceFirstChar { it.uppercase() } + "."
}

internal fun Connection.observation(set: ObservationSet, scopeInHeading: Boolean = false): String {
    val out = result.outcome
    if (result.total == 0) return "No days have both answers. Try a longer date range."
    if (result.smaller == 0) return "Only one side of this comparison has entries. Try a longer date range."
    if (result.smaller < 3) return "Too few days have both answers to tell whether there’s a pattern."
    val magnitude = abs(result.difference)
    val hits = result.hits(result.yes) + result.hits(result.no)
    if (hits == 0) return "You didn’t record ${out.event} on any of these days."
    if (hits == result.total) return "You recorded ${out.event} every time."
    if (magnitude < .15) return "You recorded ${out.event} about as often in both groups."
    if (magnitude < .25) return "There was little difference in how often you recorded ${out.event}."
    val finding = finding(scopeInHeading)
    if (!result.repeated()) {
        return if (result.smaller < 4) "$finding That’s based on just a few days."
        else "$finding That pattern didn’t hold throughout the period."
    }
    val pair = pairedMornings(set) ?: return finding
    val (first, second) = pair
    if (first.smaller < 4 || first.total * 4 < result.total * 3) return finding
    val selected = if (out.lag == 1) first else second
    val other = if (out.lag == 1) second else first
    if (selected.difference * result.difference <= 0 || abs(selected.difference) < .25) return finding
    val morning = if (out.lag == 1) "second" else "first"
    val otherHits = other.hits(other.yes) + other.hits(other.no)
    if (other.total != result.total && (otherHits == 0 || otherHits == other.total)) return finding
    val follow = when {
        otherHits == 0 -> "Your energy never fell into the low range on the $morning morning."
        otherHits == other.total -> "You always woke up low on energy on the $morning morning."
        abs(other.difference) < .15 -> "On the $morning morning, low energy was about as common either way."
        abs(other.difference) >= .25 && other.difference * selected.difference < 0 ->
            "On the $morning morning, the opposite was true."
        abs(other.difference) >= .25 -> "The same was true on the $morning morning."
        else -> return finding
    }
    return "$finding $follow"
}

internal fun Connection.startNote(matched: Connection): String {
    val smaller = matched.result
    val gap = abs(smaller.difference)
    if (gap < .15) return "When you started the day with the same energy, you recorded ${result.outcome.event} about as often in both groups."
    if (gap < .25) return "When you started with the same energy, there was little difference in how often you recorded ${result.outcome.event}."
    val change = when {
        smaller.difference * result.difference < 0 && abs(result.difference) >= .15 -> "The pattern reversed on days you started with the same energy."
        abs(result.difference) >= .25 -> "The difference was still there on days you started with the same energy."
        else -> "A pattern emerged on days you started with the same energy."
    }
    return "$change ${matched.finding()}"
}
