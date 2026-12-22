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
    var comparisonScope by rememberSaveable { mutableStateOf<String?>(null) }
    var splitId by rememberSaveable { mutableStateOf<String?>(null) }
    var outcomeId by rememberSaveable { mutableStateOf("energy2") }
    val set = remember(index, start, end) { index.observationSet(start, end) }
    val split = set.splits.find { it.id == splitId }
    val detail = splitId != null
    val target = if (detail) comparisonScope else scopeName
    val scope = set.scopes.find { it.name == target } ?: DayScope(target, emptySet())
    val back = { if (detail) splitId = null else exit() }
    BackHandler(onBack = back)
    val type = MaterialTheme.typography
    val colors = MaterialTheme.colorScheme
    val listScroll = rememberScrollState()
    val detailScroll = rememberScrollState()
    LaunchedEffect(detail, start, end, scopeName) {
        if (!detail) detailScroll.scrollTo(0)
    }
    Column(Modifier.fillMaxSize().verticalScroll(if (detail) detailScroll else listScroll)
        .padding(horizontal = 18.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(back, contentPadding = PaddingValues(horizontal = 12.dp)) {
                Text(if (detail) "‹  Back" else if (initialScope == null) "‹  Patterns" else "‹  Activities")
            }
            Text(if (detail) "Compare" else "Connections", Modifier.weight(1f).semantics { heading() },
                style = type.headlineSmall, fontFamily = FontFamily.Serif)
        }
        PatternsRange(start, end, first, today, range)
        val scopes = set.scopes
        if (!detail) {
            ChoiceLine("Look at", scope.label, scopes.map { it.label }) { scopeName = scopes[it].name }
            val suggestions by key(set, scope) {
                produceState<List<Connection>?>(null) {
                    value = withContext(Dispatchers.Default) { set.highlights(scope) }
                }
            }
            val options = set.splits.filter { part -> scope.dates.any { it in part.values } }
            if (options.isNotEmpty()) {
                FilledTonalButton(onClick = {
                    comparisonScope = scope.name
                    splitId = options.firstOrNull { part ->
                        val values = scope.dates.mapNotNull { part.values[it] }
                        values.any { it } && values.any { !it }
                    }?.id ?: options.first().id
                    outcomeId = "energy2"
                }, modifier = Modifier.fillMaxWidth()) { Text("Make a comparison") }
            }
            Text("What stood out", style = type.headlineSmall, fontFamily = FontFamily.Serif)
            val matches = suggestions
            when {
                matches == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                matches.isEmpty() -> {
                    PatternNote(when {
                    scope.dates.isEmpty() -> "There are no matching diary days here. Try a different date range."
                    scope.dates.size < 8 -> "A longer date range may help. There are too few days here to see whether a difference repeats."
                    else -> "No clear difference repeated across these dates. You can still compare a question you’re curious about."
                    })
                    val examples = remember(scope, index, end) { index.examples(scope, end) }
                    if (examples.isNotEmpty()) Text("Individual days", style = type.titleMedium)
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
                    Text("These differences showed up in both halves of your entries. Other things may have played a part.",
                        style = type.bodyMedium, color = colors.onSurfaceVariant)
                    var limit by rememberSaveable(scope.name, start, end) { mutableIntStateOf(4) }
                    matches.take(limit).forEach { match ->
                        val part = match.split
                        val accent = when (part.category) {
                            "Symptoms", "Sleep" -> colors.tertiaryContainer
                            "Steps", "Activities" -> colors.primaryContainer
                            else -> colors.secondaryContainer
                        }
                        Surface(onClick = { comparisonScope = match.scope.name; splitId = part.id; outcomeId = match.result.outcome.id },
                            shape = RoundedCornerShape(20.dp), color = lerp(colors.surface, accent, .19f)) {
                            Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    val icon = when (part.category) {
                                        "Symptoms" -> R.drawable.cloud
                                        "Sleep" -> R.drawable.diary_moon
                                        "Steps" -> R.drawable.diary_trainer
                                        "Activities" -> R.drawable.diary_sprout
                                        "Rest" -> R.drawable.diary_pillow
                                        else -> R.drawable.diary_sun
                                    }
                                    Box(Modifier.size(36.dp).background(accent, RoundedCornerShape(12.dp)),
                                        contentAlignment = Alignment.Center) {
                                        Image(painterResource(icon), null, Modifier.size(25.dp))
                                    }
                                    Text(if (scope.name == null && match.scope.name != null) match.scope.label + " · " + part.label
                                        else part.label, Modifier.weight(1f), style = type.titleMedium)
                                    Text("›", style = type.headlineSmall, color = colors.primary)
                                }
                                Text(match.observation(set), style = type.bodyLarge)
                            }
                        }
                    }
                    if (limit < matches.size) OutlinedButton({ limit += 4 }, Modifier.fillMaxWidth()) { Text("Show more connections") }
                }
            }
            var explain by rememberSaveable { mutableStateOf(false) }
            PatternsLink(if (explain) "Hide explanation" else "How are these picked?") { explain = !explain }
            if (explain) Text("ChilliBook checks pairs of diary answers on this device. Each group needs at least four dates. A difference has to reach 25 percentage points and point the same way in the earlier and later entries. The biggest contrasts with more dates come first. With many comparisons, some can happen by chance. No data is sent.", style = type.bodyMedium)
        } else {
            val choices = set.splits.sortedBy { it.category }
            val outcomes = set.outcomes.filter { split == null || split.allows(it) }
            val outcome = outcomes.find { it.id == outcomeId }
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                ChoiceLine("Days", scope.label, scopes.map { it.label }) { comparisonScope = scopes[it].name }
                ChoiceLine("Compare", split?.label ?: "Choose a factor", choices.map { it.label }) {
                    val choice = choices[it]
                    splitId = choice.id
                    if (outcome == null || !choice.allows(outcome)) outcomeId = "energy2"
                }
                ChoiceLine("Look for", outcome?.let { it.outcomeTitle() } ?: "Choose a reading",
                    outcomes.map { it.outcomeTitle() }) { outcomeId = outcomes[it].id }
            }
            if (split == null || outcome == null || scope.dates.isEmpty()) {
                PatternNote("That comparison isn’t available in these dates. Try another choice or widen the range.")
            } else key(start, end, scope.name, split.id, outcome.id) {
                val connection = Connection(scope, split, contrast(scope, split, outcome))
                val matched = remember(connection, index) { connection.sameStart(index) }
                var narrow by rememberSaveable { mutableStateOf(false) }
                val active = if (narrow && matched != null) matched.second else connection
                PatternNote(if (active === connection) connection.observation(set) else connection.startNote(active))
                if (matched != null) {
                    val label = energyLabels[matched.first].lowercase()
                    OutlinedButton({ narrow = !narrow }, Modifier.fillMaxWidth()) {
                        Text(if (narrow) "Show all mornings" else "Only mornings with $label energy")
                    }
                    if (narrow) Text("Both groups started with $label energy. This gave us the most mornings to compare.",
                        style = type.bodyMedium)
                }
                key(narrow) { Evidence(active, set, index, end, openDate) }
            }
        }
    }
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
        if (outcome.id == "delayed") Text("Among first mornings with at least medium energy, how often was it low on the second morning?")
        if (outcome.id == "recovery") Text("Among low first mornings, how often was energy at least medium on the second morning?")
        if (outcome.symptom != null) Text("Moderate or strong ratings only count toward the coloured bar.", style = type.bodySmall)
        if (split.explanation.isNotBlank()) Text(split.explanation, style = type.bodyMedium)
        for (positive in listOf(true, false)) {
            val group = if (positive) result.yes else result.no
            FindingBar(if (positive) split.positive else split.negative, result.hits(group), group.size,
                if (positive) colors.tertiary else colors.primary, selected == positive) {
                selected = positive.takeUnless { selected == positive }
            }
        }
        val missing = scope.dates.size - result.total
        if (missing > 0) Text(if (missing == 1) "One date lacked a matching reading in this period."
            else "$missing dates lacked a matching reading in this period.", style = type.bodySmall)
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
            Text("Only days with both mornings recorded are shown here. The bars show how often energy was low.", style = type.bodyMedium)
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
    Text("These are patterns in your diary. Other things that happened on the same days could explain the difference.",
        style = type.bodySmall, color = colors.onSurfaceVariant)
}
