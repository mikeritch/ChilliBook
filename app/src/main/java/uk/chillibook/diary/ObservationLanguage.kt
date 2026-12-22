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

internal fun DaySplit.condition(scoped: Boolean): String = when {
    id.startsWith("sym-") -> {
        val slot = if (id.startsWith("sym-pm")) "that evening" else "at the start of the day"
        val symptom = symptomName(id.drop(7))
        "your $symptom ${if (symptom == "flu-like symptoms") "were" else "was"} worse $slot"
    }
    id == "stress" -> "the day felt more stressful"
    id == "restfulness" -> "you woke up feeling more refreshed"
    id == "movement" -> "you spent time upright or did something physical"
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

internal fun String.sentence() = replaceFirstChar { it.uppercase() }

internal fun Outcome.phrase(more: Boolean): String {
    val often = if (more) "more often" else "less often"
    val likely = if (more) "more likely" else "less likely"
    return when (id) {
        "energy0" -> "you were $likely to finish the day low on energy"
        "energy1" -> "you were $likely to wake up low on energy the next day"
        "energy2", "energy3" -> "you were $likely to feel low on energy ${label.lowercase()}"
        "wellbeing" -> "you were $likely to have a rough day"
        "stress" -> "you were $likely to find the day very stressful"
        "drop" -> "your energy dipped by evening $often"
        "delayed" -> "you were $likely to wake up low on energy on the second morning after a better first morning"
        "recovery" -> "you were $likely to get back to at least medium energy by the second morning after a low first morning"
        "rebound" -> "your energy picked up overnight $often"
        "refreshed" -> "you were $likely to wake up feeling refreshed the next day"
        else -> {
            val symptom = symptomName(requireNotNull(this.symptom))
            val time = listOf("that evening", "the next morning", "two mornings later")[lag]
            when (symptom) {
                "headache" -> "you were $likely to have a more painful headache $time"
                "brain fog" -> "you were $likely to have worse brain fog $time"
                "dizziness when upright" -> "you felt particularly dizzy when upright $often $time"
                "heavy fatigue" -> "you felt especially tired $often $time"
                else -> "you were $likely to have more severe $symptom $time"
            }
        }
    }
}

internal fun Outcome.similar() = when (id) {
    "energy0" -> "you were about as likely to finish the day low on energy"
    "energy1" -> "you woke up low on energy about as often the next morning"
    "energy2" -> "you were about as likely to feel low on energy two mornings later"
    "wellbeing" -> "rough days were about as common"
    "drop" -> "your energy dipped by evening about as often"
    else -> "you recorded $event about as often"
}

private fun Connection.finding(scopeInHeading: Boolean = false): String {
    val condition = split.condition(scope.name != null)
    val outcome = result.outcome.phrase(result.difference > 0)
    val intro = if (scopeInHeading) "" else scope.intro
    val words = when {
        split.id == "sleep-duration" && result.outcome.symptom == "Heavy fatigue" && result.outcome.lag == 0 ->
            "heavy fatigue was ${if (result.difference > 0) "more" else "less"} common in the evening after a longer night’s sleep"
        split.id == "factor-Social-false" && result.outcome.id == "sym-1-Dizzy when upright" && scope.name == null ->
            "the morning after socialising, you were ${if (result.difference > 0) "more" else "less"} likely to feel particularly dizzy while upright"
        split.id == "factor-Social-true" && result.outcome.id == "sym-0-Brain fog" ->
            "evenings with worse brain fog were ${if (result.difference > 0) "more" else "less"} common if you’d socialised the day before"
        split.id == "factor-Work-true" && result.outcome.id == "wellbeing" ->
            "rough days were ${if (result.difference > 0) "more" else "less"} common after a workday than after a day off"
        split.id == "factor-Work-false" && result.outcome.id == "energy0" && scope.name == null ->
            "you finished the day low on energy more often " +
                if (result.difference > 0) "on workdays than on days off" else "on days off than on workdays"
        split.id == "rest-count" -> "$outcome after several rests or naps than after just one"
        split.id == "repeat" -> "$outcome when you’d also worked the day before than when you’d had the day off"
        split.id == "worklength" -> "$outcome on full workdays than on shorter ones"
        split.id == "nap" -> "$outcome when you napped than when you rested without a nap"
        split.id == "weekend" -> "$outcome at weekends than on weekdays"
        split.id == "late-rest" -> "$outcome when you rested in the evening than when you only rested earlier in the day"
        split.id == "caffeine" || split.id == "alcohol" ->
            "$outcome when you had ${split.id} in the evening than when you only had it earlier"
        split.id == "factor-Work-false" && scope.name == null -> "$outcome on workdays than on days off"
        intro.isNotEmpty() -> "$outcome if $condition"
        split.id.startsWith("logged-") -> activityIntro(split.label) + outcome
        split.id.endsWith("-true") -> "$outcome if $condition"
        split.id == "sleep-duration" -> "after a longer night’s sleep, $outcome"
        split.id == "steps" -> "on days you took more steps, $outcome"
        split.id == "stress" -> "on more stressful days, $outcome"
        split.id == "starting" -> "when you woke up low on energy, $outcome"
        split.id == "restfulness" -> "on days you woke up feeling refreshed, $outcome"
        split.id == "rest" -> "$outcome on days when you rested or had a nap"
        split.id.startsWith("sym-am-") -> "$outcome if $condition"
        split.id.startsWith("sym-pm-") || result.outcome.lag > 0 -> "when $condition, $outcome"
        else -> "$outcome when $condition"
    }
    return (intro + words).sentence() + "."
}

private fun Connection.firstMorning(): String = when (scope.name) {
    "Shopping" -> "the first morning after shopping"
    "Work" -> "the first morning after work"
    "Cooking" -> "the first morning after cooking"
    "Socialising" -> "the first morning after socialising"
    "Household" -> "the first morning after doing housework"
    "Walking" -> "the first morning after a walk"
    else -> "the first morning"
}

private fun Connection.morningStory(set: ObservationSet, finding: String): String {
    val (first, second) = pairedMornings(set) ?: return finding
    val nextDay = result.outcome.lag == 1
    val selected = if (nextDay) first else second
    val other = if (nextDay) second else first
    if (selected.total * 4 < result.total * 3 || !selected.repeated() ||
        selected.difference * result.difference <= 0) return finding

    val otherHits = other.hits(other.yes) + other.hits(other.no)
    if (scope.name == null && nextDay && otherHits in 1 until other.total) {
        val low = first.difference > 0
        val direction = if (low) "more" else "less"
        if (split.id == "factor-Social-false" && other.repeated() && other.difference * first.difference < 0) {
            val reverse = if (low) "less" else "more"
            return "Low energy was $direction common the morning after you socialised. " +
                "By the second morning, it was $reverse common than after days when you didn’t socialise."
        }
        if (split.id == "effort" && other.similarAcrossPeriod()) {
            return "After days when something took a lot of effort, you woke up low on energy $direction often than after lighter days. " +
                "By the second morning, there was little difference."
        }
    }
    val timing = if (nextDay) "the second morning" else firstMorning()
    val follow = when {
        otherHits == 0 -> "you didn’t report low energy on $timing."
        otherHits == other.total -> "you felt low on energy every time on $timing."
        abs(other.difference) < .15 -> "on $timing, you woke up low on energy about as often either way."
        other.repeated() && other.difference * selected.difference < 0 ->
            "on $timing, the opposite was true."
        other.repeated() -> "the same pattern showed up on $timing."
        else -> return finding
    }
    if (!nextDay && abs(other.difference) < .15 && timing != "the first morning" && split.id.startsWith("sym-")) {
        val symptom = symptomName(split.id.drop(7))
        val evening = split.id.startsWith("sym-pm")
        val firstLine = when {
            otherHits == 0 || otherHits == other.total -> follow.sentence()
            evening -> "On $timing, low energy was about as common whether you’d had more or less $symptom the evening before."
            else -> "On $timing, low energy was about as common whether you’d started the previous day with more or less $symptom."
        }
        val direction = if (selected.difference > 0) "more likely" else "less likely"
        val slot = if (evening) "evening" else "morning"
        return "$firstLine\n\nOn the second morning, you were $direction to wake up low on energy if your $symptom had been worse that $slot."
    }
    return "$finding\n\n${follow.sentence()}"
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
    if (magnitude < .15) return when (split.id) {
        "rest-count" -> "${out.similar().sentence()} whether you took one break or several."
        "factor-Work-false" -> "${out.similar().sentence()} on workdays and days off."
        else -> "${out.similar().sentence()} either way."
    }
    if (magnitude < .25) return "There was little difference in how often you recorded ${out.event}."
    val finding = finding(scopeInHeading)
    if (!result.repeated()) {
        return if (result.smaller < 4) "$finding That’s based on just a few days."
        else "$finding That pattern didn’t hold throughout the period."
    }
    return morningStory(set, finding)
}

internal fun Connection.startNote(matched: Connection): String {
    val smaller = matched.result
    val gap = abs(smaller.difference)
    if (gap < .15) return "When you started the day with the same energy, ${result.outcome.similar()} either way."
    if (gap < .25) return "When you started with the same energy, there was little difference in how often you recorded ${result.outcome.event}."
    val change = when {
        smaller.difference * result.difference < 0 && abs(result.difference) >= .15 -> "The pattern reversed on days you started with the same energy."
        abs(result.difference) >= .25 -> "The difference was still there on days you started with the same energy."
        else -> "A pattern emerged on days you started with the same energy."
    }
    return "$change ${matched.finding()}"
}
