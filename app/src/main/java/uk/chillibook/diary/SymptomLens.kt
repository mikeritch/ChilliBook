package uk.chillibook.diary

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter

internal data class SymptomDay(val date: String, val morning: Int?, val evening: Int?) {
    val change = if (morning != null && evening != null && morning in severityLabels.indices && evening in severityLabels.indices) {
        evening.compareTo(morning)
    } else null
}

internal fun PatternIndex.recordedSymptoms(start: LocalDate, end: LocalDate): Map<String, List<SymptomDay>> {
    val range = start.toString()..end.toString()
    val dates = mutableMapOf<String, MutableSet<String>>()
    for (check in checks.values) {
        if (check.date in range) for (name in check.symptoms.keys) {
            dates.getOrPut(name) { mutableSetOf() }.add(check.date)
        }
    }
    return dates.keys.sortedWith(compareByDescending<String> { dates.getValue(it).size }.thenBy { it })
        .associateWith { name ->
            dates.getValue(name).sortedDescending().map { date ->
                SymptomDay(date, checks[date to "am"]?.symptoms?.get(name), checks[date to "pm"]?.symptoms?.get(name))
            }
        }
}

internal fun symptomNote(days: List<SymptomDay>, name: String? = null): String {
    val changes = days.mapNotNull { it.change }
    if (changes.isEmpty()) return "You haven’t rated this symptom in the morning and evening of the same day."
    val result = when {
        changes.count { it > 0 } > changes.size / 2 -> "stronger in the evening"
        changes.count { it < 0 } > changes.size / 2 -> "milder in the evening"
        changes.count { it == 0 } > changes.size / 2 -> "the same in the morning and evening"
        else -> return "On days you rated this symptom twice, there was no clear pattern from morning to evening."
    }
    return if (changes.size == 1) "On the only day you rated this symptom twice, it was $result."
    else if (name == null) "When you rated this symptom twice in a day, it was usually $result."
    else "On days you checked twice, your ${symptomName(name)} usually felt $result."
}

@Composable
internal fun SymptomLens(index: PatternIndex, start: LocalDate, end: LocalDate, onDate: (String) -> Unit, onToday: () -> Unit) {
    val symptoms = remember(index, start, end) { index.recordedSymptoms(start, end) }
    if (symptoms.isEmpty()) {
        PatternNote("No symptoms were recorded in this period.")
        return
    }
    var selection by rememberSaveable { mutableStateOf<String?>(null) }
    val names = symptoms.keys.toList()
    val name = selection?.takeIf { it in symptoms } ?: names.first()
    val days = symptoms.getValue(name)
    var page by rememberSaveable(name, start, end) { mutableIntStateOf(0) }
    val pageSize = 5
    val lastPage = days.lastIndex / pageSize
    val current = page.coerceAtMost(lastPage)
    val format = DateTimeFormatter.ofPattern(if (start.year == end.year) "EEE d MMM" else "EEE d MMM yyyy")
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PatternMenu(name, names, { selection = names[it] })
        PatternNote(symptomNote(days, name))
        var showTimeline by rememberSaveable { mutableStateOf(false) }
        OutlinedButton({ showTimeline = !showTimeline }, Modifier.fillMaxWidth()) {
            Text(if (showTimeline) "Hide symptom timeline" else "Show symptom timeline")
        }
        if (showTimeline) {
            Timeline(index, start, end, name, severityLabels, null, onToday)
            SymptomFrequency(index, start, end, name, onDate)
        }
        Surface(shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
            Column {
                days.subList(current * pageSize, minOf(days.size, (current + 1) * pageSize)).forEachIndexed { position, day ->
                    if (position > 0) HorizontalDivider()
                    Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "View day") {
                        onDate(day.date)
                    }.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(LocalDate.parse(day.date).format(format) + "  ›", color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.titleSmall)
                        if (LocalDensity.current.fontScale > 1.3f) {
                            SeverityReading("Morning", day.morning, true)
                            SeverityReading("Evening", day.evening, false)
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Column(Modifier.weight(1f)) { SeverityReading("Morning", day.morning, true) }
                                Column(Modifier.weight(1f)) { SeverityReading("Evening", day.evening, false) }
                            }
                        }
                    }
                }
                if (lastPage > 0) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    TextButton({ page = current - 1 }, Modifier.weight(1f), enabled = current > 0) { Text("Newer dates") }
                    TextButton({ page = current + 1 }, Modifier.weight(1f), enabled = current < lastPage) { Text("Older dates") }
                }
            }
        }
    }
}

@Composable
private fun SeverityReading(label: String, value: Int?, morning: Boolean) {
    val colors = MaterialTheme.colorScheme
    val tint = if (morning) colors.primary else colors.tertiary
    Text(label, style = MaterialTheme.typography.labelMedium, color = tint)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (value != null && value in severityLabels.indices) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                repeat(severityLabels.lastIndex) {
                    Box(Modifier.size(8.dp).background(if (it < value) tint else colors.outlineVariant, CircleShape))
                }
            }
        }
        Text(symptomRatingLabel(value), style = MaterialTheme.typography.bodyMedium)
    }
}
