package uk.chillibook.diary

import android.util.JsonReader
import android.util.JsonToken
import org.json.JSONArray
import org.json.JSONObject
import java.io.FilterReader
import java.io.Reader
import java.io.StringReader
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId

object Backup {
    // Bound both the text buffer and the number of small objects an untrusted document can allocate.
    // Export applies the same two limits so every backup we create remains importable.
    internal const val MAX_CHARACTERS = 8 * 1024 * 1024
    private const val MAX_VALUES = 250_000
    class LimitExceeded : IllegalArgumentException("Backup exceeds the supported size")

    private class InputLimit(source: Reader) : FilterReader(source) {
        private var total = 0
        override fun read(buffer: CharArray, offset: Int, length: Int): Int {
            val count = super.read(buffer, offset, length)
            if (count > 0) total += count
            if (total > MAX_CHARACTERS) throw LimitExceeded()
            return count
        }
    }

    private class Values {
        private var count = 0
        fun take() { if (++count > MAX_VALUES) throw LimitExceeded() }
        fun checkTree(node: Any) {
            take()
            when (node) {
                is JSONObject -> node.keys().forEach { checkTree(node.get(it)) }
                is JSONArray -> for (index in 0 until node.length()) checkTree(node.get(index))
            }
        }
    }

    private fun obj(vararg pairs: Pair<String, Any?>) = JSONObject().apply {
        for ((key, value) in pairs) put(key, value ?: JSONObject.NULL)
    }

    private fun set(values: Set<String>) = JSONArray(values.sorted())
    private fun <T> rows(values: List<T>, encode: (T) -> JSONObject) = JSONArray(values.map(encode))

    private val sleepPhaseKinds = setOf("awake", "light", "deep", "rem", "asleep", "unknown")

    internal fun encodeSleepDetail(value: RecordedSleep) = obj(
        "start" to value.start, "end" to value.end,
        "phases" to rows(value.phases) { phase -> obj(
            "startSecond" to phase.startSecond, "endSecond" to phase.endSecond, "kind" to phase.kind
        ) }
    )

    internal fun decodeSleepDetail(value: JSONObject): RecordedSleep = value.run {
        val start = string("start")
        val end = string("end")
        val duration = Duration.between(OffsetDateTime.parse(start), OffsetDateTime.parse(end))
        require(!duration.isZero && !duration.isNegative)
        val phases = getJSONArray("phases")
        require(phases.length() <= MAX_SLEEP_PHASES)
        var previousEnd = 0
        RecordedSleep(start, end, List(phases.length()) { index ->
            phases.getJSONObject(index).run {
                val phaseStart = get("startSecond") as Int
                val phaseEnd = get("endSecond") as Int
                val kind = string("kind")
                require(phaseStart >= previousEnd && phaseEnd > phaseStart && phaseEnd <= duration.seconds)
                require(kind in sleepPhaseKinds)
                previousEnd = phaseEnd
                SleepPhase(phaseStart, phaseEnd, kind)
            }
        })
    }

    internal fun encodeSleepPeriods(value: List<WearableSleepPeriod>) = rows(value) { period ->
        obj("detail" to encodeSleepDetail(period.detail), "source" to period.source)
    }

    internal fun decodeSleepPeriods(value: JSONArray, wakeDate: String? = null): List<WearableSleepPeriod> {
        require(value.length() <= MAX_SLEEP_PERIODS)
        var previousEnd = Instant.MIN
        return List(value.length()) { index ->
            value.getJSONObject(index).run {
                val detail = decodeSleepDetail(getJSONObject("detail"))
                val end = OffsetDateTime.parse(detail.end)
                require(OffsetDateTime.parse(detail.start).toInstant() >= previousEnd)
                require(wakeDate == null || end.toLocalDate().toString() == wakeDate)
                previousEnd = end.toInstant()
                WearableSleepPeriod(detail, text("source"))
            }
        }
    }

    internal fun encodeStepHours(value: List<StepHour>) = rows(value) { hour ->
        obj("hour" to hour.hour, "steps" to hour.steps)
    }

    internal fun decodeStepHours(value: JSONArray): List<StepHour> {
        require(value.length() <= 24)
        var previousHour = -1
        return List(value.length()) { index ->
            value.getJSONObject(index).run {
                val hour = get("hour") as Int
                val steps = get("steps") as Int
                require(hour in 0..23 && hour > previousHour && steps >= 0)
                previousHour = hour
                StepHour(hour, steps)
            }
        }
    }

    internal fun encodeActivityPins(pins: Map<String, ActivitySetup>) = JSONObject().apply {
        for ((key, pin) in pins) put(key, obj(
            "duration" to pin.duration, "effort" to pin.effort, "demands" to set(pin.demands),
            "worth" to pin.worth, "displayTag" to pin.displayTag
        ))
    }

    internal fun decodeActivityPins(values: JSONObject): Map<String, ActivitySetup> =
        values.keys().asSequence().associateWith { key ->
            val pin = values.getJSONObject(key).run {
                require(keys().asSequence().toSet() == setOf("duration", "effort", "demands", "worth", "displayTag"))
                ActivitySetup(text("duration"), text("effort"), strings("demands"), text("worth"), text("displayTag"))
            }
            if (key.startsWith(CUSTOM_ACTIVITY_PREFIX)) {
                val tag = requireNotNull(pin.displayTag)
                require(tag.startsWith(CUSTOM_ACTIVITY_PREFIX) && activityTagKey(tag) == key)
                require(customActivityTag(tag.removePrefix(CUSTOM_ACTIVITY_PREFIX)) == tag)
            } else {
                require(pin.displayTag == null)
                require(key == "Quiet rest" || key in otherTags || categoryTags.any { (category, tags) ->
                    category != "Work" && key != category && key in tags
                })
            }
            require(pin.hasSupportedDetails())
            pin
        }

    internal fun encodeWorkSetup(setup: WorkSetup) = obj(
        "parts" to set(setup.parts), "workLength" to setup.workLength,
        "effort" to setup.effort, "demands" to set(setup.demands)
    )

    internal fun decodeWorkSetup(value: JSONObject): WorkSetup = value.run {
        require(keys().asSequence().toSet() == setOf("parts", "workLength", "effort", "demands"))
        validate(WorkSetup(strings("parts"), text("workLength"), text("effort"), strings("demands"))).also {
            require(it != WorkSetup())
        }
    }

    private fun validate(setup: WorkSetup): WorkSetup = setup.apply {
        require(parts.all { it != "Work" && it in categoryTags.getValue("Work") })
        require(workLength == null || workLength in setOf("Part day", "Full day"))
        require(supportedEffortAndDemands(effort, demands))
    }

    fun encode(diary: Diary): String = obj(
        "format" to "ChilliBook", "version" to 13,
        "days" to rows(diary.days) { d -> obj(
            "date" to d.date, "work" to d.work, "social" to d.social, "household" to d.household,
            "wellbeing" to d.wellbeing, "impact" to d.impact, "context" to set(d.context),
            "at" to d.at, "zone" to d.zone, "noRests" to d.noRests, "stress" to d.stress,
            "caffeineTimes" to d.caffeineTimes?.let(::set), "alcoholTimes" to d.alcoholTimes?.let(::set),
            "comment" to d.comment
        ) },
        "checks" to rows(diary.checks) { c -> obj(
            "date" to c.date, "slot" to c.slot, "energy" to c.energy, "sleep" to c.sleep,
            "symptoms" to JSONObject(c.symptoms), "at" to c.at, "zone" to c.zone
        ) },
        "activities" to rows(diary.activities) { a -> obj(
            "id" to a.id, "date" to a.date, "tags" to set(a.tags), "duration" to a.duration,
            "effort" to a.effort, "demands" to set(a.demands), "worth" to a.worth,
            "workLength" to a.workLength, "workPlace" to a.workPlace, "at" to a.at, "zone" to a.zone,
            "workSetup" to a.workSetup, "restKind" to a.restKind, "restPeriod" to a.restPeriod,
            "restEnergy" to a.restEnergy
        ) },
        "courses" to rows(diary.courses) { c -> obj(
            "id" to c.id, "name" to c.name, "start" to c.start, "end" to c.end,
            "ended" to c.ended, "at" to c.at, "zone" to c.zone
        ) },
        "regimens" to rows(diary.regimens) { r -> obj(
            "id" to r.id, "courseId" to r.courseId, "effective" to r.effective,
            "strength" to r.strength, "amount" to r.amount, "unit" to r.unit,
            "schedule" to r.schedule, "at" to r.at, "zone" to r.zone
        ) },
        "doses" to rows(diary.doses) { d -> obj(
            "id" to d.id, "courseId" to d.courseId, "regimenId" to d.regimenId,
            "date" to d.date, "slot" to d.slot, "status" to d.status, "asNeeded" to d.asNeeded,
            "strength" to d.strength, "amount" to d.amount, "unit" to d.unit, "schedule" to d.schedule,
            "time" to d.time, "reason" to d.reason, "at" to d.at, "zone" to d.zone
        ) },
        "wearable" to rows(diary.wearable.sortedBy(WearableReading::date)) { reading -> obj(
            "date" to reading.date, "steps" to reading.steps, "sleepMinutes" to reading.sleepMinutes,
            "stepsSource" to reading.stepsSource, "sleepSource" to reading.sleepSource,
            "sleepDetail" to reading.sleepDetail?.let(::encodeSleepDetail),
            "sleepPeriods" to reading.sleepPeriods?.let(::encodeSleepPeriods),
            "stepHours" to reading.stepHours?.let(::encodeStepHours)
        ) },
        "prefs" to obj("id" to diary.prefs.id, "theme" to diary.prefs.theme,
            "morningReminder" to diary.prefs.morningReminder, "eveningReminder" to diary.prefs.eveningReminder,
            "workPin" to diary.prefs.workPin?.let(::encodeWorkSetup),
            "activityPins" to encodeActivityPins(diary.prefs.activityPins),
            "hiddenActivityTags" to set(diary.prefs.hiddenActivityTags))
    ).let { root ->
        Values().checkTree(root)
        root.toString(2).also { if (it.length > MAX_CHARACTERS) throw LimitExceeded() }
    }

    // Android's JSONObject(String) accepts extensions such as duplicate keys and trailing content.
    private fun value(reader: JsonReader, depth: Int, values: Values): Any {
        values.take()
        require(depth < 10)
        return when (reader.peek()) {
            JsonToken.BEGIN_OBJECT -> JSONObject().apply {
                reader.beginObject()
                while (reader.hasNext()) {
                    val key = reader.nextName()
                    require(!has(key))
                    put(key, value(reader, depth + 1, values))
                }
                reader.endObject()
            }
            JsonToken.BEGIN_ARRAY -> JSONArray().apply {
                reader.beginArray()
                while (reader.hasNext()) put(value(reader, depth + 1, values))
                reader.endArray()
            }
            JsonToken.STRING -> reader.nextString()
            JsonToken.NUMBER -> reader.nextString().toInt()
            JsonToken.BOOLEAN -> reader.nextBoolean()
            JsonToken.NULL -> { reader.nextNull(); JSONObject.NULL }
            else -> error("Invalid backup")
        }
    }

    private fun JSONObject.optional(key: String): Any? = get(key).takeUnless { it === JSONObject.NULL }
    private fun JSONObject.string(key: String) = (get(key) as String).also { require(it.isNotBlank()) }
    private fun JSONObject.text(key: String) = optional(key)?.let { it as String }
    private fun JSONObject.bool(key: String) = optional(key)?.let { it as Boolean }
    private fun JSONObject.level(key: String, range: IntRange) =
        optional(key)?.let { (it as Int).also { n -> require(n in range) } }
    private fun JSONObject.strings(key: String): Set<String> = getJSONArray(key).let { array ->
        buildSet { for (i in 0 until array.length()) {
            val item = array.get(i) as String
            require(item.isNotBlank() && add(item))
        } }
    }
    private fun JSONObject.drinkPeriods(key: String): Set<String>? =
        optional(key)?.let { strings(key).also { times -> require(times.all { it in drinkTimes }) } }
    private fun checkedDate(raw: String) = raw.also { require(it.length == 10 && LocalDate.parse(it).year in 1..9999 && LocalDate.parse(it).toString() == it) }
    private fun JSONObject.date(key: String) = checkedDate(string(key))
    private fun JSONObject.instant() = string("at").also { Instant.parse(it) }
    private fun JSONObject.zone() = string("zone").also { ZoneId.of(it) }
    private fun <T, K> JSONObject.records(name: String, key: (T) -> K, parse: JSONObject.() -> T): List<T> {
        val array = getJSONArray(name)
        val seen = mutableSetOf<K>()
        return List(array.length()) { i -> array.getJSONObject(i).parse().also { require(seen.add(key(it))) } }
    }

    private fun JSONObject.schedule() = text("schedule").also {
        require(it == null || it in setOf("Morning", "Evening", "Morning and evening", "As needed"))
    }

    fun decode(text: String): Diary = decode(StringReader(text))

    fun decode(source: Reader): Diary {
        val root = JsonReader(InputLimit(source)).use { reader ->
            val result = value(reader, 0, Values()) as JSONObject
            require(reader.peek() == JsonToken.END_DOCUMENT)
            result
        }
        val version = root.get("version") as Int
        require(root.string("format") == "ChilliBook" && version in 1..13)
        val days = root.records("days", Day::date) {
            Day(date("date"), bool("work"), bool("social"), bool("household"), level("wellbeing", 0..4),
                text("impact"), strings("context"), instant(), zone(),
                noRests = if (version >= 6) bool("noRests").also { require(it != false) } else null,
                stress = if (version >= 8) level("stress", 0..4) else null,
                caffeineTimes = if (version >= 8) drinkPeriods("caffeineTimes") else null,
                alcoholTimes = if (version >= 8) drinkPeriods("alcoholTimes") else null,
                comment = if (version >= 12) text("comment") else null)
        }
        val severityRange = (if (version >= 3) UNRATED_SYMPTOM else 0)..3
        val checks = root.records("checks", { c: Check -> c.date to c.slot }) {
            val slot = string("slot").also { require(it in setOf("am", "pm")) }
            val symptoms = getJSONObject("symptoms").let { values ->
                values.keys().asSequence().associateWith { values.level(it, severityRange) ?: error("Missing severity") }
            }
            val sleep = level("sleep", 0..3)
            require(slot == "am" || sleep == null)
            Check(date("date"), slot, level("energy", 0..4), sleep, symptoms, instant(), zone())
        }
        val datesWithoutRests = days.filter { it.noRests == true }.mapTo(mutableSetOf()) { it.date }
        val groupedDates = mutableSetOf<String>()
        val activities = root.records("activities", ActivityEntry::id) {
            ActivityEntry(string("id"), date("date"), strings("tags"), text("duration"), text("effort"),
                strings("demands"), text("worth"), text("workLength"), text("workPlace"), instant(), zone(),
                workSetup = version >= 5 && get("workSetup") as Boolean,
                restKind = if (version >= 6) text("restKind") else null,
                restPeriod = if (version >= 6) text("restPeriod") else null,
                restEnergy = if (version >= 6) text("restEnergy") else null).also { entry ->
                if (entry.restKind == null) {
                    require(entry.restPeriod == null && entry.restEnergy == null)
                } else {
                    require(entry.restKind in restKinds && entry.tags == setOf(entry.restKind))
                    require(entry.restPeriod == null || entry.restPeriod in restPeriods)
                    require(entry.duration == null || entry.duration in restDurations)
                    require(entry.restEnergy == null || entry.restEnergy in restEnergies)
                    require(!entry.workSetup && entry.workPlace == null && entry.workLength == null)
                    require(entry.effort == null && entry.demands.isEmpty() && entry.worth == null)
                }
                if (entry.restKind != null || "Quiet rest" in entry.tags) require(entry.date !in datesWithoutRests)
                if (entry.workSetup) {
                    require(groupedDates.add(entry.date) && "Work" in entry.tags)
                    require(entry.duration == null && entry.worth == null && entry.workPlace == null)
                    validate(WorkSetup(entry.tags - "Work", entry.workLength, entry.effort, entry.demands))
                }
            }
        }
        val prefs = root.getJSONObject("prefs").run {
            require(get("id") == 1)
            val theme = string("theme").also { require(it in setOf("system", "light", "dark")) }
            Prefs(1, theme,
                morningReminder = if (version >= 2) level("morningReminder", 0..1439) else null,
                eveningReminder = if (version >= 2) level("eveningReminder", 0..1439) else null,
                workPin = if (version >= 5) optional("workPin")?.let { decodeWorkSetup(it as JSONObject) } else null,
                activityPins = if (version >= 5) decodeActivityPins(getJSONObject("activityPins")) else emptyMap(),
                hiddenActivityTags = if (version < 13) emptySet() else strings("hiddenActivityTags").onEach { key ->
                    require(key.startsWith(CUSTOM_ACTIVITY_PREFIX))
                    require(key == activityTagKey(customActivityTag(key.removePrefix(CUSTOM_ACTIVITY_PREFIX))))
                })
        }
        val diary = Diary(days, checks, activities, prefs)
        if (version < 7) return diary
        val courses = root.records("courses", MedicationCourse::id) {
            val start = text("start")?.let(::checkedDate)
            val end = text("end")?.let(::checkedDate)
            val ended = get("ended") as Boolean
            require(end == null || ended && (start == null || start <= end))
            MedicationCourse(string("id"), string("name"), start, end, ended, instant(), zone())
        }
        val courseIds = courses.mapTo(mutableSetOf()) { it.id }
        val regimens = root.records("regimens", MedicationRegimen::id) {
            val courseId = string("courseId").also { require(it in courseIds) }
            MedicationRegimen(string("id"), courseId, text("effective")?.let(::checkedDate),
                text("strength"), text("amount"), text("unit"), schedule(), instant(), zone())
        }
        val regimenCourses = regimens.associate { it.id to it.courseId }
        val scheduled = mutableSetOf<Triple<String, String, String>>()
        val doses = root.records("doses", MedicationDose::id) {
            val courseId = string("courseId")
            val regimenId = string("regimenId").also { require(regimenCourses[it] == courseId) }
            val date = date("date")
            val slot = string("slot").also { require(it == "am" || it == "pm") }
            val status = string("status").also { require(it == "Taken" || it == "Skipped") }
            val asNeeded = get("asNeeded") as Boolean
            if (!asNeeded) require(scheduled.add(Triple(courseId, date, slot)))
            MedicationDose(string("id"), courseId, regimenId, date, slot, status, asNeeded,
                text("strength"), text("amount"), text("unit"), schedule(), text("time")?.also { require(it.length == 5 && java.time.LocalTime.parse(it).toString() == it) }, text("reason"),
                instant(), zone())
        }
        val wearable = if (version >= 9) root.records("wearable", WearableReading::date) {
            val date = date("date")
            WearableReading(date, level("steps", 0..Int.MAX_VALUE),
                level("sleepMinutes", 0..Int.MAX_VALUE), text("stepsSource"), text("sleepSource"),
                sleepDetail = if (version >= 10) optional("sleepDetail")?.let { decodeSleepDetail(it as JSONObject) } else null,
                sleepPeriods = if (version >= 11 && has("sleepPeriods")) {
                    optional("sleepPeriods")?.let { decodeSleepPeriods(it as JSONArray, date) }
                } else null,
                stepHours = if (version >= 11 && has("stepHours")) {
                    optional("stepHours")?.let { decodeStepHours(it as JSONArray) }
                } else null)
        }.sortedBy(WearableReading::date) else emptyList()
        return diary.copy(courses = courses, regimens = regimens, doses = doses, wearable = wearable)
    }
}
