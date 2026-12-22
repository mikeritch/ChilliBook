package uk.chillibook.diary

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val shortDay = DateTimeFormatter.ofPattern("EEE d MMM")
private val fullDay = DateTimeFormatter.ofPattern("EEE d MMM yyyy")

@Composable
internal fun ActivityLens(index: PatternIndex, days: List<EnergyDay>, start: LocalDate, end: LocalDate,
    onDate: (String) -> Unit, connections: (String) -> Unit) {
    val frequency = remember(index, start, end) { index.activityFrequency(start, end) }
    val dates = remember(frequency) {
        frequency.cells.mapValues { (_, cells) -> cells.flatMap { it.dates }.toSet() }
            .filterValues { it.isNotEmpty() }
    }
    if (dates.isEmpty()) {
        PatternNote("No activities recorded in this period.")
        return
    }
    val names = dates.keys.toList()
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val name = selected?.takeIf { it in names } ?: names.first()
    val rows = days.filter { it.date in dates.getValue(name) }
    val paired = rows.filter { it.complete }
    PatternMenu(name, names, { selected = names[it] })
    val dips = delayedDips(paired)
    PatternNote(followUpFinding(rows))
    PatternsLink("See patterns on these days") { connections(name) }
    var showFrequency by rememberSaveable { mutableStateOf(false) }
    OutlinedButton({ showFrequency = !showFrequency }, Modifier.fillMaxWidth()) {
        Text(if (showFrequency) "Hide activity calendar" else "Show activity calendar")
    }
    if (showFrequency) ActivityFrequencyGrid(index, start, end, onDate, frequency)
    if (dips.isNotEmpty()) {
        var show by rememberSaveable(name, start, end) { mutableStateOf(false) }
        FilledTonalButton({ show = !show }, Modifier.fillMaxWidth()) {
            Text(if (show) "Hide these dates" else "See when energy dipped later")
        }
        if (show) DayReadings(dips, end, onDate, follow = true, title = "Days followed by a dip")
    }
    if (paired.isNotEmpty()) {
        Panel {
            Text("When was energy low?", style = MaterialTheme.typography.titleLarge)
            Text("Each bar covers the same activity dates. Tap a bar to see when energy was low or very low.",
                style = MaterialTheme.typography.bodyMedium)
            var filter by rememberSaveable(name, start, end) { mutableStateOf<Int?>(null) }
            val labels = listOf("That evening", "Next morning", "Two mornings later")
            val groups = labels.mapIndexed { i, label ->
                val low = paired.filter { row -> (when (i) { 0 -> row.pm; 1 -> row.next; else -> row.second })!! <= 1 }
                FindingBar(label, low.size, paired.size, barColor(i), filter == i) {
                    filter = if (filter == i) null else i
                }
                low
            }
            filter?.let { i ->
                if (groups[i].isEmpty()) Text("No low readings at this check-in.")
                else DayReadings(groups[i], end, onDate, follow = true, title = "Activity dates · " + labels[i])
            }
            val omitted = rows.size - paired.size
            if (omitted > 0) Text(if (omitted == 1) "One date is missing a reading or falls too close to the end of this range."
                else "$omitted dates are missing readings or fall too close to the end of this range.", style = MaterialTheme.typography.bodySmall)
        }
    }
    key(name) { DayReadings(rows, end, onDate, follow = true, title = "$name in your diary") }
}

@Composable
private fun barColor(i: Int) = with(MaterialTheme.colorScheme) {
    when (i) { 0 -> tertiary; 1 -> primary; else -> secondary }
}

@Composable
internal fun FindingBar(label: String, hits: Int, total: Int, color: Color, selected: Boolean, click: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
        .background(if (selected) color.copy(alpha = .1f) else Color.Transparent)
        .clickable(enabled = total > 0, role = Role.Button, onClick = click)
        .heightIn(min = 54.dp).padding(6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Text(if (total == 0) "No readings" else "$hits of $total  " + if (selected) "−" else "›",
                style = MaterialTheme.typography.labelLarge, color = color)
        }
        Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(8.dp)).background(colors.surfaceVariant)) {
            if (hits > 0) Spacer(Modifier.fillMaxHeight().fillMaxWidth(hits.toFloat() / total).background(color, RoundedCornerShape(8.dp)))
        }
    }
}

@Composable
internal fun GroupBars(groups: List<FindingGroup>, onDate: (String) -> Unit, sleep: Boolean? = null) {
    var active by rememberSaveable { mutableStateOf<Int?>(null) }
    groups.forEachIndexed { i, group ->
        FindingBar(group.label, group.hits, group.days.size, barColor(i), active == i) {
            active = if (active == i) null else i
        }
    }
    active?.let { i ->
        key(i) {
            val group = groups[i]
            if (group.days.isNotEmpty()) DayReadings(group.days, group.days.last().date, onDate,
                title = group.label, wearable = sleep)
        }
    }
}

@Composable
internal fun DayReadings(rows: List<EnergyDay>, end: LocalDate, onDate: (String) -> Unit,
    follow: Boolean = false, title: String = "Daily energy", wearable: Boolean? = null) {
    if (rows.isEmpty()) return
    var count by rememberSaveable { mutableIntStateOf(5) }
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = type.titleMedium)
        for (day in rows.asReversed().take(count)) {
            Surface(onClick = { onDate(day.date.toString()) }, color = colors.surfaceContainerLow,
                shape = RoundedCornerShape(14.dp)) {
                Column(Modifier.fillMaxWidth().padding(13.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(day.date.format(fullDay), Modifier.weight(1f), color = colors.primary, style = type.titleSmall)
                        Text("›", color = colors.primary, style = type.titleMedium)
                    }
                    val labels = when {
                        follow -> listOf("Evening" to day.pm, day.date.plusDays(1).format(shortDay) + " AM" to day.next,
                            day.date.plusDays(2).format(shortDay) + " AM" to day.second)
                        wearable == false -> listOf("Next morning" to day.next)
                        wearable == true -> listOf("On waking" to day.am)
                        else -> listOf("Morning" to day.am, "Evening" to day.pm)
                    }
                    labels.forEachIndexed { i, (label, level) ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(label, Modifier.weight(1f), style = type.bodyMedium)
                            if (level != null) {
                                Spacer(Modifier.size(12.dp).background(scaleAccent(energyLabels, level)!!, RoundedCornerShape(4.dp)))
                            }
                            Text(if (follow && day.date.plusDays(i.toLong()) > end) "Outside range"
                                else level?.let { energyLabels[it] } ?: "No entry", style = type.bodyMedium, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
        if (count < rows.size) OutlinedButton({ count += 5 }, Modifier.fillMaxWidth()) { Text("Show older dates") }
    }
}
