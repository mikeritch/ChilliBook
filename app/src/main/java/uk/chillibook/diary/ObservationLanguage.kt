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

private fun DaySplit.condition(): String = when {
    id.startsWith("sym-") -> {
        val slot = if (id.startsWith("sym-pm")) "evening" else "morning"
        val symptom = symptomName(id.drop(7))
        "your $symptom was stronger that $slot"
    }
    id == "stress" -> "the day felt more stressful"
    id == "restfulness" -> "you woke up feeling more refreshed"
    id == "movement" -> "your activities involved physical effort or being upright"
    id == "effort" -> "you did something that took a lot of effort"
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
    val common = if (more) "more common" else "less common"
    return when (id) {
        "energy0" -> "low energy in the evening was $common"
        "wellbeing" -> "rough days were $common"
        "stress" -> "very stressful days were $common"
        "drop" -> "your energy dipped by evening $often"
        "delayed" -> "after a better first morning, a dip to low energy on the second morning was $common"
        "recovery" -> "after a low first morning, your energy was back up to at least medium $often by the second morning"
        "rebound" -> "your energy picked up overnight $often"
        "refreshed" -> "waking up refreshed the next morning was $common"
        else -> "you were ${if (more) "more" else "less"} likely to report $event"
    }
}

private fun String.asSentence() = replaceFirstChar { it.uppercase() } + "."

internal fun Connection.observation(set: ObservationSet): String {
    val out = result.outcome
    if (result.total == 0) return "No entries have both readings in this period. Try a different question or a longer date range."
    if (result.smaller == 0) return "Only one group has matching entries. Try a different question or a longer date range."
    if (result.smaller < 3) return "Only a few days fit this comparison. You can look through them below, but it’s too soon to tell whether this repeats."
    val magnitude = abs(result.difference)
    if (magnitude < .15) {
        val event = out.event.replaceFirstChar { it.uppercase() }
        return when {
            result.hits(result.yes) + result.hits(result.no) == 0 -> "Neither group had any entries showing ${out.event}."
            else -> "$event was about as common in both groups."
        }
    }
    if (magnitude < .25) return "There was a small difference in how often you recorded ${out.event}. It’s worth checking again with more entries."
    val direction = if (result.difference > 0) "more" else "less"
    val clause = split.condition()
    val lead = scope.intro
    val content = when (out.id) {
        "energy1", "energy2", "energy3" -> if (split.id.startsWith("sym-am-")) {
            "when you started the day with stronger ${symptomName(split.id.drop(7))}, ${out.event} was $direction common"
        } else "${out.event} was $direction common when $clause"
        else -> out.phrase(result.difference > 0) + " when " + clause
    }
    val finding = (lead + content).asSentence()
    if (!result.repeated()) {
        return if (result.smaller < 4) "$finding This is an early hint from a few days."
        else "$finding The same difference isn’t clear in both halves of these entries."
    }
    val pair = pairedMornings(set) ?: return finding
    val (first, second) = pair
    if (first.smaller < 4 || first.total * 4 < result.total * 3) return finding
    val selected = if (out.lag == 1) first else second
    val other = if (out.lag == 1) second else first
    if (selected.difference * result.difference <= 0 || abs(selected.difference) < .25) return finding
    val follow = when {
        abs(other.difference) < .15 && out.lag == 2 ->
            "The first morning looked much the same either way."
        abs(other.difference) < .15 ->
            "On days with both mornings recorded, the gap had mostly gone by the second morning."
        abs(other.difference) >= .25 && other.difference * selected.difference < 0 ->
            "When both mornings were recorded, the difference went the other way on the ${if (out.lag == 1) "second" else "first"} morning."
        abs(other.difference) >= .25 ->
            "The same pattern showed up on both mornings when you recorded both."
        else -> return finding
    }
    return "$finding $follow"
}

internal fun Connection.startNote(matched: Connection): String {
    val smaller = matched.result
    val gap = abs(smaller.difference)
    if (abs(result.difference) < .15 && gap < .15) return "The two groups still look similar when the mornings start alike."
    if (gap < .15) return "The gap nearly disappears when you start with the same energy. How you felt that morning may be part of the story."
    if (gap < .25) return "There’s only a small gap between these groups when you start with the same energy."
    val change = if (smaller.difference * result.difference < 0 && abs(result.difference) >= .15)
        "The difference goes the other way here."
    else if (abs(result.difference) >= .25) "The difference is still there on these days."
    else "These days look different from the wider comparison."
    return "$change ${result.outcome.event.replaceFirstChar { it.uppercase() }} was ${if (smaller.difference > 0) "more" else "less"} common when ${split.condition()}."
}
