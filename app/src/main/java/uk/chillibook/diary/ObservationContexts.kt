package uk.chillibook.diary

import java.time.LocalDate

internal fun PatternIndex.extraContexts(start: LocalDate, end: LocalDate): List<DaySplit> = buildList {
    val readings = diary.wearable.associateBy { LocalDate.parse(it.date) }.filterKeys { it in start..end }
    fun aboveMedian(value: (WearableReading) -> Int?, split: (Int, Map<LocalDate, Boolean>) -> DaySplit) {
        val recorded = readings.mapNotNull { (date, reading) -> value(reading)?.let { date to it } }.toMap()
        if (recorded.isEmpty()) return
        val threshold = recorded.values.sorted()[(recorded.size - 1) / 2]
        add(split(threshold, recorded.mapValues { it.value > threshold }))
    }
    aboveMedian({ it.steps }) { limit, values ->
        DaySplit("steps", "Steps", "More steps", "Fewer steps",
            "you took more steps", "you took fewer steps", "Steps", values,
            "More than $limit steps compared with $limit or fewer, using the lower median of recorded days.")
    }
    aboveMedian({ it.sleepMinutes }) { limit, values ->
        val duration = sleepDuration(limit)
        DaySplit("sleep-duration", "Sleep duration", "Longer sleep", "Shorter sleep",
            "you slept longer", "you slept less", "Sleep", values,
            "More than $duration compared with $duration or less, using the lower median of recorded nights.")
    }

    val dates = (days.keys + activities.keys + checks.keys.map { it.first })
        .map(LocalDate::parse).filter { it in start..end }.sorted()
    fun answers(answer: (String) -> Boolean?) =
        dates.mapNotNull { date -> answer(date.toString())?.let { date to it } }.toMap()

    add(DaySplit("restfulness", "Feeling refreshed", "Mostly or fully", "Little or not at all",
        "you woke mostly or fully refreshed", "you woke a little refreshed or unrefreshed", "Sleep",
        answers { checks[it to "am"]?.sleep?.let { rating -> rating >= 2 } }))
    add(DaySplit("stress", "Stress", "Moderate or more", "Little or none",
        "you logged moderate or higher stress", "you logged little or no stress", "Daily life",
        answers { days[it]?.stress?.let { rating -> rating >= 2 } }))
    fun eveningDrink(name: String, timing: (Day) -> Set<String>?) {
        add(DaySplit(name, "${name.replaceFirstChar { it.uppercase() }} timing", "Evening", "Earlier only",
            "you logged $name in the evening", "you logged $name only earlier in the day", "Daily life",
            answers { key -> days[key]?.let(timing)?.takeIf { it.isNotEmpty() }?.contains("Evening") },
            "Only days with a recorded time for $name are included."))
    }
    eveningDrink("caffeine") { it.caffeineTimes }
    eveningDrink("alcohol") { it.alcoholTimes }

    val rests = activities.mapValues { (_, entries) ->
        entries.filter { it.restKind != null || "Quiet rest" in it.tags }
    }.filterValues { it.isNotEmpty() }
    add(DaySplit("rest", "Rest and naps", "Rest or nap", "No rests",
        "you logged a rest or nap", "you marked no rests or naps", "Rest",
        answers { restRecorded(days[it], activities[it].orEmpty()) }))
    add(DaySplit("rest-count", "Number of rests", "Two or more", "One",
        "you logged several rests or naps", "you logged one rest or nap", "Rest",
        answers { rests[it]?.let { entries -> entries.size > 1 } }))
    add(DaySplit("nap", "Naps", "Nap logged", "Other rest only",
        "you logged a nap", "you logged rest without a nap", "Rest",
        answers { rests[it]?.any { entry -> entry.restKind == "Nap" } }))
    add(DaySplit("movement", "Activity demands", "Physical or upright", "Other demands only",
        "you logged physical or upright demands", "you logged only other demands", "Daily life",
        answers { key ->
            activities[key]?.filter { it.restKind == null }?.flatMap { it.demands }
                ?.takeIf { it.isNotEmpty() }?.any { it == "Physical" || it == "Upright" }
        }, "Only days with at least one recorded activity demand are included."))
}
