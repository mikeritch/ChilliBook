package uk.chillibook.diary

import java.time.LocalDate

internal data class DiaryExample(val date: LocalDate, val story: String)

// Short ranges can show a sequence of actual events without suggesting a recurring association.
internal fun PatternIndex.examples(scope: DayScope, end: LocalDate): List<DiaryExample> {
    data class Moment(val example: DiaryExample, val spread: Int, val trend: Pair<Int, Int>)

    val moments = scope.dates.sorted().mapNotNull { date ->
        if (date.plusDays(2) > end) return@mapNotNull null
        val night = checks[date.toString() to "pm"] ?: return@mapNotNull null
        val pm = night.energy ?: return@mapNotNull null
        val am = metric(date.plusDays(1), "am", null) ?: return@mapNotNull null
        val second = metric(date.plusDays(2), "am", null) ?: return@mapNotNull null
        val symptom = night.symptoms.filterValues { it >= 2 }.maxByOrNull { it.value }?.key
        val tags = activities[date.toString()].orEmpty().flatMap { it.tags }
        val selected = scope.name?.takeUnless { it.startsWith("Context · ") }
        val name = selected ?: tags.firstOrNull {
            it in setOf("Shopping", "Cooking", "Cleaning", "Walking", "Nap", "Meetings", "Call")
        }
        val mainActivity = when {
            name == "Shopping" -> "went shopping"
            name == "Cooking" -> "cooked"
            name == "Cleaning" -> "did some cleaning"
            name == "Walking" -> "went for a walk"
            name == "Socialising" -> "socialised"
            name == "Household" -> "did some housework"
            name == "Nap" -> "had a nap"
            name == "Work" -> "worked"
            name == "Meetings" -> "had meetings"
            name == "Call" -> "had a call"
            name == "Rest" || name == "Quiet rest" -> "rested"
            name == REST_GROUP -> "recorded a rest or nap"
            name != null -> "recorded “$name”"
            status(date, Factor.Work) == true -> "worked"
            status(date, Factor.Social) == true -> "socialised"
            status(date, Factor.Household) == true -> "did some chores"
            restRecorded(days[date.toString()], activities[date.toString()].orEmpty()) == true -> "recorded a rest or nap"
            else -> tags.firstOrNull()?.let { "recorded “$it”" }
        }
        val activity = when {
            selected != null || mainActivity == null || name == null || name == "Nap" -> mainActivity
            "Nap" in tags -> "$mainActivity and had a nap"
            "Rest" in tags || "Quiet rest" in tags -> "$mainActivity and took a rest"
            else -> mainActivity
        }
        val feeling = when (symptom) {
            null -> null
            "Headache" -> "a headache"
            "Other" -> "another symptom"
            else -> symptomName(symptom)
        }
        val detail = when {
            activity != null && feeling != null -> "You $activity on ${date.weekday()} and noted $feeling that evening."
            feeling != null -> "On ${date.weekday()} evening you noted $feeling."
            activity != null -> "You $activity on ${date.weekday()}."
            else -> return@mapNotNull null
        }
        val firstDay = date.plusDays(1).weekday()
        val lastDay = date.plusDays(2).weekday()
        val change = when {
            pm == am && am == second ->
                "You had as much energy on both $firstDay and $lastDay mornings as you did that evening."
            pm == am -> {
                val direction = if (second < am) "less" else "more"
                "Your energy was the same the next morning. On the second morning, $lastDay, you had $direction energy."
            }
            am == second -> {
                val direction = if (am < pm) "less" else "more"
                if (pm > 1 && am <= 1) "By $firstDay morning your energy had dropped, and it was still low on $lastDay morning."
                else "You had $direction energy on both $firstDay and $lastDay mornings than you did that evening."
            }
            else -> {
                val direction = if (am < pm) "less" else "more"
                val next = when {
                    second == pm -> "was back where it had been that evening"
                    second < am && am < pm -> "had fallen further"
                    second > am && am > pm -> "had risen again"
                    second < am -> "had dropped"
                    else -> "had picked up"
                }
                "On $firstDay morning you had $direction energy than the evening before. By $lastDay morning it $next."
            }
        }
        Moment(DiaryExample(date, "$detail $change"), maxOf(pm, am, second) - minOf(pm, am, second),
            am.compareTo(pm) to second.compareTo(am))
    }
    val strongest = moments.maxWithOrNull(compareBy<Moment> { it.spread }.thenBy { it.trend.first != 0 }) ?: return emptyList()
    val other = moments.filter {
        it.trend != strongest.trend &&
            kotlin.math.abs(it.example.date.toEpochDay() - strongest.example.date.toEpochDay()) > 2
    }.maxByOrNull { it.spread }
    return listOfNotNull(strongest.example, other?.example).sortedBy { it.date }
}

private fun LocalDate.weekday() = dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() }
