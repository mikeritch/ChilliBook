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
import java.time.format.DateTimeFormatter
import java.util.Locale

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
private enum class More { Treatment, Share }

@Composable
internal fun PatternsScreen(diary: Diary, onDate: (String) -> Unit, onToday: () -> Unit,
    initialCourseId: String? = null, homeRequest: Int = 0) {
    val today = LocalDate.now()
    val index = remember(diary) { PatternIndex(diary) }
    val first = remember(index, today) {
        minOf(index.first ?: today, diary.wearable.minOfOrNull { LocalDate.parse(it.date) } ?: today, today)
    }
    var start by rememberSaveable { mutableStateOf(today.minusDays(27)) }
    var end by rememberSaveable { mutableStateOf(today) }
    val weekly = end.toEpochDay() - start.toEpochDay() >= 31
    var topic by rememberSaveable { mutableStateOf(if (initialCourseId == null) Topic.Home else Topic.Medicines) }
    var more by rememberSaveable { mutableStateOf(if (initialCourseId == null) null else More.Treatment) }
    val states = rememberSaveableStateHolder()
    val days = remember(index, start, end) { index.energyDays(start, end) }
    val reflection = remember(index, days) {
        when (days.size) {
            7 -> index.weeklyReflection(days)
            28 -> index.monthReflection(days)
            90 -> index.threeMonthReflection(days)
            else -> null
        }
    }
    val trend = remember(days) { energyTrend(days) }
    val work = remember(days, index) { index.workComparison(days) }
    val home = { more = null; topic = Topic.Home }
    var lastRequest by rememberSaveable { mutableIntStateOf(homeRequest) }
    LaunchedEffect(homeRequest) {
        if (lastRequest != homeRequest) {
            lastRequest = homeRequest
            home()
        }
    }
    val back = { more = null }
    BackHandler(more != null || topic != Topic.Home) { if (more != null) back() else home() }
    var medKey by rememberSaveable { mutableStateOf<String?>(null) }
    var medCourse by rememberSaveable { mutableStateOf(initialCourseId) }
    var medMeasure by rememberSaveable { mutableStateOf<MedicationMeasure?>(null) }
    var medSymptom by rememberSaveable { mutableStateOf<String?>(null) }
    var medDay by rememberSaveable { mutableStateOf<String?>(null) }
    var activityScope by rememberSaveable { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize()) {
        if (topic != Topic.Home && more == null) {
            Row(Modifier.padding(horizontal = 18.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(home, contentPadding = PaddingValues(horizontal = 12.dp)) { Text("‹  Patterns") }
                Text(topic.title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headlineSmall,
                    fontFamily = FontFamily.Serif)
            }
        }
        if (topic == Topic.Connections) {
            ConnectionsScreen(index, start, end, first, today, activityScope,
                { from, to -> start = from; end = to }, onDate) {
                topic = if (activityScope == null) Topic.Home else Topic.Activities
            }
            return@Column
        }
        when (more) {
            More.Share -> PatternsAiSharePreview(remember(diary, start, end) { patternsAiShare(diary, start, end) }, start, end, back)
            More.Treatment -> if (diary.courses.isEmpty()) LaunchedEffect(Unit) { back() }
                else MedicationPatterns(diary, index, today, medCourse, onDate, medKey, medMeasure, medSymptom,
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
                    }
                    PatternsRange(start, end, first, today) { from, to -> start = from; end = to }
                    key(if (topic == Topic.Activities || topic == Topic.Symptoms) null else start to end) {
                        when (topic) {
                            Topic.Connections -> Unit
                            Topic.Home -> {
                                val note = when {
                                    trend == null -> workFinding(work) ?: energyFinding(days)
                                    days.size == 28 -> listOfNotNull(workFinding(work), trend.note).joinToString(" ")
                                    else -> trend.note
                                }
                                Panel(lerp(colors.surface, colors.primaryContainer, .25f)) {
                                    val heading = when {
                                        reflection == null -> "Your energy"
                                        days.size == 7 -> "Your week"
                                        days.size == 28 -> "Your month"
                                        else -> "Your last three months"
                                    }
                                    Text(heading,
                                        Modifier.semantics { heading() }, style = type.headlineSmall, fontFamily = FontFamily.Serif)
                                    if (reflection == null) Text(note, style = type.bodyLarge)
                                    else {
                                        reflection.paragraphs.forEach { Text(it, style = type.bodyLarge) }
                                        if (reflection.dates.isNotEmpty()) ReflectionDates(reflection.dates, onDate)
                                        reflection.question?.let { question ->
                                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                                Image(painterResource(R.drawable.diary_bloom), null, Modifier.size(28.dp))
                                                Text(question, Modifier.weight(1f), style = type.bodyLarge, color = colors.primary)
                                            }
                                        }
                                    }
                                    PatternsEnergy(index, start, end, weekly, onDate, onToday)
                                    if (days.any { it.pm != null || it.am != null }) {
                                        FilledTonalButton({ topic = Topic.Energy }, Modifier.fillMaxWidth()) {
                                            Text(when {
                                                trend != null -> if (days.size >= 42) "Compare earlier and later weeks" else "Compare weeks"
                                                workFinding(work) != null -> "Compare workdays and days off"
                                                else -> "See daily energy"
                                            })
                                        }
                                    }
                                }
                                Text("Explore", Modifier.semantics { heading() }, style = type.headlineSmall,
                                    fontFamily = FontFamily.Serif)
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    TopicLink(Topic.Connections, "How activities, symptoms and energy fit together", colors.tertiaryContainer) {
                                        activityScope = null
                                        topic = Topic.Connections
                                    }
                                    TopicLink(Topic.Activities, "How you felt that evening and the next two mornings", colors.primaryContainer) { topic = Topic.Activities }
                                    TopicLink(Topic.Symptoms, "How symptoms changed through the day", colors.tertiaryContainer) { topic = Topic.Symptoms }
                                    if (diary.wearable.any { it.sleepMinutes != null })
                                        TopicLink(Topic.Sleep, "How you slept and felt when you woke up", colors.secondaryContainer) { topic = Topic.Sleep }
                                    if (diary.wearable.any { it.steps != null })
                                        TopicLink(Topic.Steps, "Your steps and your energy the next morning", colors.primaryContainer) { topic = Topic.Steps }
                                    TopicLink(Topic.Medicines, "How you felt before and after a change", colors.secondaryContainer) { topic = Topic.Medicines }
                                }
                                if (days.size in listOf(7, 28, 90)) {
                                    OutlinedButton({ more = More.Share }, Modifier.fillMaxWidth()) { Text("Share to AI App") }
                                }
                            }
                            Topic.Energy -> {
                                if (trend != null) Panel {
                                    Text(if (trend.morning) "Low energy on waking" else "Low energy by evening", style = type.titleLarge)
                                    Text(trend.note)
                                    GroupBars(trend.groups, onDate)
                                    Text("Tap a bar to see the entries for those dates.", style = type.bodySmall)
                                } else if (reflection == null) PatternNote(energyFinding(days))
                                if (work.any { it.days.isNotEmpty() }) {
                                    WorkdayPanel(work, onDate, days.size == 7)
                                }
                                DayReadings(days.filter { it.am != null || it.pm != null }, end, onDate)
                            }
                            Topic.Activities -> ActivityLens(index, days, start, end, onDate, connections = {
                                activityScope = it
                                topic = Topic.Connections
                            })
                            Topic.Symptoms -> SymptomLens(index, start, end, onDate, onToday)
                            Topic.Sleep, Topic.Steps -> {
                                val sleep = topic == Topic.Sleep
                                val result = remember(days, diary.wearable, sleep) { wearableFinding(days, diary.wearable, sleep) }
                                PatternNote(result.note)
                                Panel {
                                    WearablePatterns(diary.wearable, start, end, weekly, onDate, sleep)
                                }
                                if (sleep) {
                                    var showNights by rememberSaveable { mutableStateOf(false) }
                                    PatternsLink(if (showNights) "Hide nights" else "See sleep times and stages") { showNights = !showNights }
                                    if (showNights) SleepHistory(diary.wearable, start, end, onDate)
                                }
                                result.split?.let { split ->
                                    Panel {
                                        Text(if (sleep) "Low energy on waking" else "Low energy the next morning", style = type.titleLarge)
                                        GroupBars(result.groups, onDate, sleep = sleep)
                                        val amount = if (sleep) sleepDuration(split) else stepCount(split) + " steps"
                                        Text(if (sleep) "The bars compare nights with more than $amount of sleep and nights with $amount or less."
                                            else "The bars compare days above $amount with days at or below it. Tap a bar to see the dates.",
                                            style = type.bodySmall)
                                    }
                                }
                            }
                            Topic.Medicines -> {
                                MedicationOverview(diary, index, start, end, today, onDate, interpret = true) { key, id, measure, name, date ->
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReflectionDates(dates: List<LocalDate>, openDate: (String) -> Unit) {
    val format = DateTimeFormatter.ofPattern(
        if (dates.any { it.year != LocalDate.now().year }) "EEE d MMM yyyy" else "EEE d MMM", Locale.UK)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Open in History", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            dates.forEach { date ->
                OutlinedButton({ openDate(date.toString()) }, Modifier.heightIn(min = 48.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) {
                    Image(painterResource(R.drawable.nav_history), null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(date.format(format))
                }
            }
        }
    }
}

@Composable
private fun WorkdayPanel(work: List<FindingGroup>, onDate: (String) -> Unit, singleWeek: Boolean) {
    val starts = energyLabels.indices.filter { level -> equalStarts(work, level).all { it.days.isNotEmpty() } }
    var selected by rememberSaveable { mutableStateOf<Int?>(null) }
    val level = selected?.takeIf { it in starts }
    val groups = level?.let { equalStarts(work, it) } ?: work
    Panel {
        Text("Did your energy fall by evening?", style = MaterialTheme.typography.titleLarge)
        if (starts.isNotEmpty()) {
            Text("You can compare days when you woke up with the same energy.", style = MaterialTheme.typography.bodyMedium)
            val choices = listOf("All mornings") + starts.map { energyLabels[it] + " morning energy" }
            PatternMenu(choices[starts.indexOf(level ?: -1) + 1], choices, { selected = starts.getOrNull(it - 1) })
        }
        val finding = workFinding(groups)
        Text(when {
            level == 0 -> "Very low is the lowest option, so these days can’t show a further drop."
            singleWeek -> "The bars show which days you had less energy by evening. Tap either bar to see the dates."
            groups.any { it.days.size < 4 } -> "There aren’t enough workdays or days off to compare yet."
            finding == null -> "Your energy fell about as often on workdays as on days off."
            level == null -> finding
            else -> "On mornings when you started with " + energyLabels[level].lowercase() +
                " energy, your energy dipped by evening more often " +
                if (groups.first().fraction > groups.last().fraction) "on workdays." else "on days off."
        })
        key(level) { GroupBars(groups, onDate) }
        if (!singleWeek) Text("These days have morning and evening energy entries and a work answer. Tap a bar to see the dates.",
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

@Composable
internal fun PatternsLink(label: String, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(onClick = onClick, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp),
        color = colors.surfaceContainerLow, contentColor = colors.primary) {
        Row(Modifier.heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
            Text("›", style = MaterialTheme.typography.titleLarge)
        }
    }
}
