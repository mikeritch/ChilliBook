package uk.chillibook.diary

import java.time.LocalDate

internal data class DiaryExample(val date: LocalDate, val story: String)

// Short ranges can show a sequence of actual events without suggesting a recurring association.
internal fun PatternIndex.examples(scope: DayScope, end: LocalDate): List<DiaryExample> =
    scope.dates.sortedDescending().mapNotNull { date ->
        if (date.plusDays(2) > end) return@mapNotNull null
        val night = checks[date.toString() to "pm"] ?: return@mapNotNull null
        val pm = night.energy ?: return@mapNotNull null
        val am = metric(date.plusDays(1), "am", null) ?: return@mapNotNull null
        val second = metric(date.plusDays(2), "am", null) ?: return@mapNotNull null
        val symptom = night.symptoms.filterValues { it >= 2 }.maxByOrNull { it.value }?.key
        val activity = when {
            scope.name == "Shopping" -> "went shopping"
            scope.name == "Cooking" -> "cooked"
            scope.name == "Cleaning" -> "did some cleaning"
            scope.name == "Walking" -> "went for a walk"
            scope.name == "Socialising" -> "socialised"
            scope.name == "Household" -> "did some housework"
            scope.name == "Nap" -> "had a nap"
            status(date, Factor.Work) == true -> "worked"
            status(date, Factor.Social) == true -> "socialised"
            status(date, Factor.Household) == true -> "did some chores"
            restRecorded(days[date.toString()], activities[date.toString()].orEmpty()) == true -> "recorded a rest or nap"
            else -> null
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
                "Your energy was the same the next morning as it was that evening. On the second morning, $lastDay, you had $direction energy."
            }
            am == second -> {
                val direction = if (am < pm) "less" else "more"
                "You had $direction energy on both $firstDay and $lastDay mornings than you did that evening."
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
        DiaryExample(date, "$detail $change")
    }.take(3)

private fun LocalDate.weekday() = dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() }
