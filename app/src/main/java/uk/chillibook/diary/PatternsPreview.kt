package uk.chillibook.diary

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import java.time.LocalDate

private enum class Topic(val title: String, val icon: Int) {
    Home("Patterns", R.drawable.diary_plot),
    Connections("Connections", R.drawable.diary_bloom),
    Energy("Energy", R.drawable.diary_spark),
    Activities("Activities", R.drawable.diary_sprout),
    Symptoms("Symptoms", R.drawable.cloud),
    Sleep("Sleep", R.drawable.diary_moon),
    Steps("Steps", R.drawable.diary_trainer),
    Medicines("Medications", R.drawable.diary_pill)
}
private enum class More { Frequency, Severity, Nights, Treatment, Share, Original }

@Composable
internal fun PatternsPreview(diary: Diary, openDate: (String) -> Unit, todayScreen: () -> Unit, course: String?) {
    val today = LocalDate.now()
    val index = remember(diary) { PatternIndex(diary) }
    val first = remember(index, today) {
        minOf(index.first ?: today, diary.wearable.minOfOrNull { LocalDate.parse(it.date) } ?: today, today)
    }
    var start by rememberSaveable { mutableStateOf(today.minusDays(27)) }
    var end by rememberSaveable { mutableStateOf(today) }
    val weekly = end.toEpochDay() - start.toEpochDay() >= 31
    var topic by rememberSaveable { mutableStateOf(if (course == null) Topic.Home else Topic.Medicines) }
    var more by rememberSaveable { mutableStateOf(if (course == null) null else More.Treatment) }
    val states = rememberSaveableStateHolder()
    val days = remember(index, start, end) { index.energyDays(start, end) }
    val trend = remember(days) { eveningTrend(days) }
    val work = remember(days, index) { index.workComparison(days) }
    val home = { topic = Topic.Home }
    val back = { more = null }
    BackHandler(more != null || topic != Topic.Home) { if (more != null) back() else home() }
    var medKey by rememberSaveable { mutableStateOf<String?>(null) }
    var medCourse by rememberSaveable { mutableStateOf(course) }
    var medMeasure by rememberSaveable { mutableStateOf<MedicationMeasure?>(null) }
    var medSymptom by rememberSaveable { mutableStateOf<String?>(null) }
    var medDay by rememberSaveable { mutableStateOf<String?>(null) }
    var chosenSymptom by rememberSaveable { mutableStateOf<String?>(null) }
    var activityScope by rememberSaveable { mutableStateOf<String?>(null) }
    if (topic == Topic.Connections) {
        ConnectionsScreen(index, start, end, first, today, activityScope,
            { from, to -> start = from; end = to }, openDate) {
            topic = if (activityScope == null) Topic.Home else Topic.Activities
        }
        return
    }
    when (more) {
        More.Original -> Column {
            OutlinedButton(back, Modifier.padding(horizontal = 16.dp)) { Text("‹  Return to preview") }
            Box(Modifier.weight(1f)) { PatternsScreen(diary, openDate, todayScreen) }
        }
        More.Share -> PatternsAiSharePreview(remember(diary, start, end) { patternsAiShare(diary, start, end) }, start, end, back)
        More.Frequency, More.Severity -> PatternExplorer(diary, index, start, end, today, more == More.Frequency,
            openDate, todayScreen, back, chosenSymptom)
        More.Nights -> SleepPatterns(diary.wearable, start, end, openDate, back)
        More.Treatment -> if (diary.courses.isEmpty()) LaunchedEffect(Unit) { back() }
            else MedicationPatterns(diary, index, today, medCourse, openDate, medKey, medMeasure, medSymptom,
                medDay, start.takeIf { medKey != null }, end.takeIf { medKey != null }, back)
        null -> states.SaveableStateProvider(topic.name) {
            val colors = MaterialTheme.colorScheme
            val type = MaterialTheme.typography
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)
                .padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (topic == Topic.Home) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Patterns", Modifier.weight(1f).semantics { heading() },
                            style = type.headlineLarge, fontFamily = FontFamily.Serif)
                        Image(painterResource(R.drawable.diary_plot), null, Modifier.size(48.dp))
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(home, contentPadding = PaddingValues(horizontal = 14.dp)) { Text("‹  Patterns") }
                        Text(topic.title, Modifier.weight(1f).semantics { heading() }, style = type.headlineSmall,
                            fontFamily = FontFamily.Serif)
                    }
                }
                PatternsRange(start, end, first, today) { from, to -> start = from; end = to }
                key(if (topic == Topic.Activities || topic == Topic.Symptoms) null else start to end) {
                    when (topic) {
                        Topic.Connections -> Unit
                        Topic.Home -> {
                            val note = trend?.note ?: workFinding(work) ?: energyFinding(days)
                            Panel(lerp(colors.surface, colors.primaryContainer, .25f)) {
                                Text("Your energy", style = type.headlineSmall, fontFamily = FontFamily.Serif)
                                Text(note, style = type.bodyLarge)
                                PatternsEnergy(index, start, end, weekly, openDate, todayScreen)
                                if (days.any { it.pm != null || it.am != null }) {
                                    FilledTonalButton({ topic = Topic.Energy }, Modifier.fillMaxWidth()) {
                                        Text(when {
                                            trend != null -> "Compare the two halves"
                                            workFinding(work) != null -> "Compare workdays and days off"
                                            else -> "Explore your energy"
                                        })
                                    }
                                }
                            }
                            Text("Explore", Modifier.semantics { heading() }, style = type.headlineSmall,
                                fontFamily = FontFamily.Serif)
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                TopicLink(Topic.Connections, "What changes when things overlap?", colors.tertiaryContainer) {
                                    activityScope = null
                                    topic = Topic.Connections
                                }
                                TopicLink(Topic.Activities, "That evening and the next two mornings", colors.primaryContainer) { topic = Topic.Activities }
                                TopicLink(Topic.Symptoms, "How symptoms changed through the day", colors.tertiaryContainer) { topic = Topic.Symptoms }
                                if (diary.wearable.any { it.sleepMinutes != null })
                                    TopicLink(Topic.Sleep, "Sleep, stages and waking energy", colors.secondaryContainer) { topic = Topic.Sleep }
                                if (diary.wearable.any { it.steps != null })
                                    TopicLink(Topic.Steps, "Movement and the next morning", colors.primaryContainer) { topic = Topic.Steps }
                                TopicLink(Topic.Medicines, "Before and after a change", colors.secondaryContainer) { topic = Topic.Medicines }
                            }
                            OutlinedButton({ more = More.Share }, Modifier.fillMaxWidth()) { Text("Share to AI App") }
                            TextButton({ more = More.Original }, Modifier.align(Alignment.CenterHorizontally)) {
                                Text("View original layout")
                            }
                        }
                        Topic.Energy -> {
                            if (trend != null) Panel {
                                Text("Low energy by evening", style = type.titleLarge)
                                Text(trend.note)
                                GroupBars(trend.groups, openDate)
                                Text("Tap either period to see all its recorded evenings.", style = type.bodySmall)
                            } else PatternNote(energyFinding(days))
                            if (work.any { it.days.isNotEmpty() }) {
                                WorkdayPanel(work, openDate)
                            }
                            DayReadings(days.filter { it.am != null || it.pm != null }, end, openDate)
                        }
                        Topic.Activities -> ActivityLens(index, days, start, end, openDate, connections = {
                            activityScope = it
                            topic = Topic.Connections
                        }) { more = More.Frequency }
                        Topic.Symptoms -> {
                            SymptomLens(index, start, end, openDate) { chosenSymptom = it }
                            PatternsLink("Explore severity over time") { more = More.Severity }
                        }
                        Topic.Sleep, Topic.Steps -> {
                            val sleep = topic == Topic.Sleep
                            val result = remember(days, diary.wearable, sleep) { wearableFinding(days, diary.wearable, sleep) }
                            PatternNote(result.note)
                            Panel {
                                WearablePatterns(diary.wearable, start, end, weekly, openDate, sleep)
                                if (sleep) PatternsLink("Sleep stages and timing") { more = More.Nights }
                            }
                            result.split?.let { split ->
                                Panel {
                                    Text(if (sleep) "Low energy on waking" else "Low energy the next morning", style = type.titleLarge)
                                    GroupBars(result.groups, openDate, sleep = sleep)
                                    val amount = if (sleep) sleepDuration(split) else stepCount(split) + " steps"
                                    Text("The first group is above $amount. The second is at or below it. Only dates with both readings count.",
                                        style = type.bodySmall)
                                }
                            }
                        }
                        Topic.Medicines -> {
                            MedicationOverview(diary, index, start, end, today, openDate, interpret = true) { key, id, measure, name, date ->
                                medKey = key; medCourse = id; medMeasure = measure; medSymptom = name
                                medDay = date; more = More.Treatment
                            }
                            if (diary.courses.isNotEmpty()) PatternsLink("Browse all medication changes") {
                                medKey = null; medCourse = null; medMeasure = null; medDay = null; medSymptom = null
                                more = More.Treatment
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkdayPanel(work: List<FindingGroup>, onDate: (String) -> Unit) {
    val starts = energyLabels.indices.filter { level -> equalStarts(work, level).all { it.days.isNotEmpty() } }
    var selected by rememberSaveable { mutableStateOf<Int?>(null) }
    val level = selected?.takeIf { it in starts }
    val groups = level?.let { equalStarts(work, it) } ?: work
    Panel {
        Text("Lower by evening", style = MaterialTheme.typography.titleLarge)
        if (starts.isNotEmpty()) {
            Text("Did it matter how the morning started?", style = MaterialTheme.typography.bodyMedium)
            val choices = listOf("All mornings") + starts.map { energyLabels[it] + " morning energy" }
            PatternMenu(choices[starts.indexOf(level ?: -1) + 1], choices, { selected = starts.getOrNull(it - 1) })
        }
        val finding = workFinding(groups)
        Text(when {
            level == 0 -> "Very low is the lowest option, so these days can’t show a further drop."
            groups.any { it.days.size < 4 } -> "There are too few days in one group to tell if this difference repeats."
            finding == null -> "There was little difference in how often you had less energy by evening."
            level == null -> finding
            else -> "Even when you started with " + energyLabels[level].lowercase() + " energy, " +
                finding.replaceFirstChar { it.lowercase() }
        })
        key(level) { GroupBars(groups, onDate) }
        Text("Only days with both energy readings and a known work answer are included. Tap a bar for dates.",
            style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun TopicLink(topic: Topic, subtitle: String, tint: Color, go: () -> Unit) {
    Surface(onClick = go, shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(42.dp).background(tint, RoundedCornerShape(15.dp)), contentAlignment = Alignment.Center) {
                Image(painterResource(topic.icon), null, Modifier.size(29.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(topic.title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("›", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
internal fun Panel(tint: Color = MaterialTheme.colorScheme.surface, content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), color = tint, shape = RoundedCornerShape(22.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
internal fun PatternNote(text: String) {
    val colors = MaterialTheme.colorScheme
    Surface(color = lerp(colors.surface, colors.primaryContainer, .38f), shape = RoundedCornerShape(18.dp)) {
        Row(Modifier.fillMaxWidth().padding(15.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Image(painterResource(R.drawable.diary_bloom), null, Modifier.size(30.dp))
            Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        }
    }
}
