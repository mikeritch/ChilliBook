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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
internal fun ConnectionsScreen(index: PatternIndex, start: LocalDate, end: LocalDate, first: LocalDate,
    today: LocalDate, initialScope: String?, range: (LocalDate, LocalDate) -> Unit,
    openDate: (String) -> Unit, exit: () -> Unit) {
    var scopeName by rememberSaveable { mutableStateOf(initialScope) }
    val set = remember(index, start, end) { index.observationSet(start, end) }
    val scope = set.scopes.find { it.name == scopeName } ?: DayScope(scopeName, emptySet())
    val type = MaterialTheme.typography
    val colors = MaterialTheme.colorScheme
    var custom by rememberSaveable(start, end, scope.name) { mutableStateOf(false) }
    BackHandler { if (custom) custom = false else exit() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
        .padding(horizontal = 18.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        PatternsRange(start, end, first, today, range)
        ChoiceLine("Days", scope.label, set.scopes.map { it.label }) { scopeName = set.scopes[it].name }
        val suggestions by key(set, scope) {
            produceState<List<ObservationStory>?>(null) {
                value = withContext(Dispatchers.Default) { set.stories(scope, index) }
            }
        }
        val options = remember(set, scope) {
            set.splits.filter { part ->
                scope.dates.any { part.values[it] == true } && scope.dates.any { part.values[it] == false }
            }.sortedBy { it.category }
        }
        if (options.isNotEmpty()) {
            OutlinedButton({ custom = !custom }, Modifier.fillMaxWidth()) {
                Text(if (custom) "Close comparison" else "Choose what to compare")
            }
            if (custom) Comparison(scope, options, set, index, end, openDate)
        }
        val matches = suggestions
        when {
            matches == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
            matches.isEmpty() -> {
                val examples = remember(scope, index, end) { index.examples(scope, end) }
                if (examples.isEmpty()) PatternNote(when {
                    scope.dates.isEmpty() -> "No entries match these dates. Try a different date range."
                    scope.dates.size < 8 -> "There are too few entries to spot a pattern. Try a longer date range."
                    else -> "No clear pattern stood out across these dates."
                })
                if (examples.isNotEmpty()) {
                    Text("How you felt afterwards", style = type.titleLarge)
                    Text("These entries show what happened on particular days. Tap a date to read the full entry.",
                        style = type.bodyMedium, color = colors.onSurfaceVariant)
                }
                for (example in examples) {
                    Surface(onClick = { openDate(example.date.toString()) }, shape = RoundedCornerShape(16.dp)) {
                        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(example.date.format(DateTimeFormatter.ofPattern("EEE d MMM yyyy")) + "   ›",
                                style = type.titleMedium, color = colors.primary)
                            Text(example.story, style = type.bodyLarge)
                        }
                    }
                }
            }
            else -> {
                Text(scope.intro.removeSuffix(", ").ifEmpty { "What stood out" }, Modifier.semantics { heading() }, style = type.headlineSmall, fontFamily = FontFamily.Serif)
                Text("These patterns can’t tell you what caused a change.", style = type.bodyMedium,
                    color = colors.onSurfaceVariant)
                var limit by rememberSaveable(scope.name, start, end) { mutableIntStateOf(4) }
                matches.take(limit).forEach { story ->
                    key(start, end, scope.name, story.main.key) {
                        ConnectionCard(story, set, index, end, openDate)
                    }
                }
                if (limit < matches.size) OutlinedButton({ limit += 4 }, Modifier.fillMaxWidth()) { Text("Show more patterns") }
            }
        }
        var explain by rememberSaveable { mutableStateOf(false) }
        PatternsLink(if (explain) "Hide explanation" else "How does ChilliBook find patterns?") { explain = !explain }
        if (explain) Text("ChilliBook compares two groups of at least four days each on your phone. " +
            "It shows a pattern if the difference is at least 25 percentage points and goes the same way in earlier and later entries. " +
            "Some patterns can appear by chance, especially when you compare many things.", style = type.bodyMedium)
    }
}

@Composable
private fun Comparison(scope: DayScope, options: List<DaySplit>, set: ObservationSet, index: PatternIndex,
    end: LocalDate, openDate: (String) -> Unit) {
    var splitId by rememberSaveable { mutableStateOf<String?>(null) }
    var outcomeId by rememberSaveable { mutableStateOf("energy2") }
    val split = options.find { it.id == splitId }
    ChoiceLine("Compare", split?.label ?: "Choose a topic", options.map { it.label }) {
        splitId = options[it].id
    }
    if (split == null) return
    val outcomes = set.outcomes.filter { split.allows(it) }
    val outcome = outcomes.find { it.id == outcomeId } ?: outcomes.first { it.id == "energy2" }
    ChoiceLine("Look for", outcome.outcomeTitle(), outcomes.map { it.outcomeTitle() }) { outcomeId = outcomes[it].id }
    key(scope, split.id, outcome.id, end) {
        val connection = Connection(scope, split, contrast(scope, split, outcome))
        PatternNote(connection.observation(set))
        ComparisonDetails(connection, set, index, end, openDate)
    }
}

@Composable
private fun ConnectionCard(story: ObservationStory, set: ObservationSet, index: PatternIndex, end: LocalDate,
    openDate: (String) -> Unit) {
    val match = story.main
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val part = match.split
    val accent = when (part.category) {
        "Symptoms", "Sleep" -> colors.tertiaryContainer
        "Steps", "Activities" -> colors.primaryContainer
        else -> colors.secondaryContainer
    }
    val icon = when (part.category) {
        "Symptoms" -> R.drawable.cloud
        "Sleep" -> R.drawable.diary_moon
        "Steps" -> R.drawable.diary_trainer
        "Activities" -> R.drawable.diary_sprout
        "Rest" -> R.drawable.diary_pillow
        else -> R.drawable.diary_sun
    }
    var expanded by rememberSaveable { mutableStateOf(false) }
    Surface(onClick = { expanded = !expanded }, shape = RoundedCornerShape(20.dp),
        color = lerp(colors.surface, accent, .28f)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(36.dp).background(accent, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                    Image(painterResource(icon), null, Modifier.size(25.dp))
                }
                Text(story.title, Modifier.weight(1f), style = type.titleMedium)
            }
            for (paragraph in story.text.split("\n\n")) Text(paragraph, style = type.bodyLarge)
            Text(if (expanded) "Hide comparison" else "See the comparison",
                color = colors.primary, style = type.labelLarge)
        }
    }
    if (expanded) {
        val other = story.related
        if (other == null) ComparisonDetails(match, set, index, end, openDate)
        else for (item in listOf(match, other)) {
            key(item.key) {
                when {
                    match.scope != other.scope -> Text(
                        if (match.split.id != other.split.id) "${item.scope.label} · ${item.split.label}" else item.scope.label,
                        style = type.titleLarge)
                    match.split.id != other.split.id -> Text(item.split.label, style = type.titleLarge)
                }
                Evidence(item, set, index, end, openDate)
            }
        }
    }
}

@Composable
private fun ComparisonDetails(connection: Connection, set: ObservationSet, index: PatternIndex, end: LocalDate,
    openDate: (String) -> Unit) {
    val matched = remember(connection, index) { connection.sameStart(index) }
    var narrow by rememberSaveable { mutableStateOf(false) }
    val active = if (narrow && matched != null) matched.second else connection
    if (matched != null) {
        val label = energyLabels[matched.first].lowercase()
        OutlinedButton({ narrow = !narrow }, Modifier.fillMaxWidth()) {
            Text(if (narrow) "Include all mornings" else "Compare days you started with $label energy")
        }
        if (narrow) PatternNote(connection.startNote(active))
    }
    key(narrow) { Evidence(active, set, index, end, openDate) }
}

private fun Outcome.outcomeTitle() = if (id.startsWith("energy")) "Low energy · ${label.lowercase()}" else label

@Composable
private fun ChoiceLine(prompt: String, selection: String, options: List<String>, choose: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(prompt, Modifier.weight(.3f), style = MaterialTheme.typography.labelLarge)
        Box(Modifier.weight(.7f)) { PatternMenu(selection, options, choose) }
    }
}

@Composable
private fun Evidence(c: Connection, set: ObservationSet, index: PatternIndex, end: LocalDate, openDate: (String) -> Unit) {
    val (scope, split, result) = c
    val outcome = result.outcome
    val type = MaterialTheme.typography
    val colors = MaterialTheme.colorScheme
    var selected by rememberSaveable { mutableStateOf<Boolean?>(null) }
    Panel {
        Text(outcome.outcomeTitle(), style = type.titleMedium)
        if (outcome.id == "delayed") Text("If you had at least medium energy the next morning, how often was it low the morning after?")
        if (outcome.id == "recovery") Text("If you woke up low on energy the next day, how often did it reach at least medium the morning after?")
        if (outcome.symptom != null) Text("The bars show how often you chose moderate or strong.", style = type.bodySmall)
        if (split.explanation.isNotBlank()) Text(split.explanation, style = type.bodyMedium)
        for (positive in listOf(true, false)) {
            val group = if (positive) result.yes else result.no
            FindingBar(if (positive) split.positive else split.negative, result.hits(group), group.size,
                if (positive) colors.tertiary else colors.primary, selected == positive) {
                selected = positive.takeUnless { selected == positive }
            }
        }
        val missing = scope.dates.size - result.total
        if (missing > 0) Text(if (missing == 1) "One day didn’t fit this comparison."
            else "$missing days didn’t fit this comparison.", style = type.bodySmall)
        if (result.total > 0) Text("Tap a bar to see the dates in that group.", style = type.bodySmall, color = colors.primary)
    }
    val group = when (selected) { true -> result.yes; false -> result.no; null -> emptyList() }
    if (group.isNotEmpty()) {
        var count by rememberSaveable(selected) { mutableIntStateOf(4) }
        val fmt = DateTimeFormatter.ofPattern(if (group.first().year == end.year) "EEE d MMM" else "EEE d MMM yy")
        Text(if (selected == true) split.positive else split.negative, style = type.titleMedium)
        group.sortedDescending().take(count).forEach { date ->
            Surface(onClick = { openDate(date.toString()) }, color = colors.surface, shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(date.format(fmt) + "   ›", style = type.titleMedium, color = colors.primary)
                    if (split.id.startsWith("sym-")) {
                        val rating = index.metric(date, split.id.substring(4, 6), split.id.drop(7))
                        Text(split.label + " · " + symptomRatingLabel(rating), style = type.bodyMedium)
                    }
                    if (outcome.id.startsWith("energy")) {
                        for (lag in 0..maxOf(2, outcome.lag)) {
                            val follow = date.plusDays(lag.toLong())
                            val value = if (follow > end) "Outside range" else
                                index.metric(follow, if (lag == 0) "pm" else "am", null)?.let { energyLabels[it] } ?: "No entry"
                            Text((if (lag == 0) "Evening" else follow.format(fmt) + " AM") + " · " + value,
                                style = if (lag == outcome.lag) type.titleSmall else type.bodyMedium,
                                color = if (lag == outcome.lag) colors.tertiary else colors.onSurfaceVariant)
                        }
                    } else Text(date.plusDays(outcome.lag.toLong()).format(fmt) + " · " +
                        outcome.readings.getValue(date).value, style = type.bodyMedium)
                }
            }
        }
        if (count < group.size) OutlinedButton({ count += 5 }) { Text("Older dates") }
    }
    c.pairedMornings(set)?.let { (first, second) ->
        if (first.smaller >= 2) Panel {
            Text("Both mornings", style = type.titleLarge)
            Text("Here’s how often you woke up low on energy. Only days with both mornings recorded count.", style = type.bodyMedium)
            for (paired in listOf(first, second)) {
                Text(paired.outcome.label, style = type.titleMedium)
                for (positive in listOf(true, false)) {
                    val rows = if (positive) paired.yes else paired.no
                    val color = if (positive) colors.tertiary else colors.primary
                    val hits = paired.hits(rows)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text(if (positive) split.positive else split.negative, Modifier.weight(1.5f), style = type.bodyMedium)
                        Box(Modifier.weight(1f).height(10.dp).background(colors.surfaceVariant, RoundedCornerShape(6.dp))) {
                            if (hits > 0) Spacer(Modifier.fillMaxHeight().fillMaxWidth(hits.toFloat()/rows.size)
                                .background(color, RoundedCornerShape(6.dp)))
                        }
                        Text("$hits of ${rows.size}", style = type.labelMedium)
                    }
                }
            }
        }
    }
}
