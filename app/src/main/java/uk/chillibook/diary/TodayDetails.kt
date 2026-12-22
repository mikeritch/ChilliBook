package uk.chillibook.diary

import androidx.compose.ui.semantics.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TodayDetails(diary: Diary, date: String, slot: String, edit: DiaryEdit) {
    val check = diary.checks.find { it.date == date && it.slot == slot }
    val symptoms = check?.symptoms.orEmpty()
    val names = (symptomLabels + symptoms.keys.sorted()).distinct()

    var removedName by rememberSaveable { mutableStateOf<String?>(null) }
    var removedRating by rememberSaveable { mutableIntStateOf(UNRATED_SYMPTOM) }
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { QuestionText("Symptoms") }
        removedName?.let { name ->
            TextButton(onClick = {
                val rating = removedRating
                edit { d -> d.changeCheck(date, slot) { check ->
                    if (name in check.symptoms) check else check.copy(symptoms = check.symptoms + (name to rating))
                } }
                removedName = null
            }, modifier = Modifier.semantics { contentDescription = "Undo removal of $name" }) { Text("Undo") }
        }
    }
    Spacer(Modifier.height(8.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        names.forEach { name ->
            val selected = name in symptoms
            DiaryChip(name, selected, accent = categoryAccent("Symptoms"), symbol = if (selected) "−" else "+", remove = selected, onClick = {
                removedName = name.takeIf { selected }
                removedRating = symptoms[name] ?: UNRATED_SYMPTOM
                edit { d -> d.changeCheck(date, slot) {
                    it.copy(symptoms = if (selected) it.symptoms - name else it.symptoms + (name to UNRATED_SYMPTOM))
                } }
            }, modifier = Modifier.heightIn(min = 48.dp).semantics {
                contentDescription = if (selected) "Remove $name" else "Select $name"
            })
        }
    }
    for (name in names) {
        val severity = symptoms[name] ?: continue
        Spacer(Modifier.height(16.dp))
        Text(name, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        if (severity == 0) {
            Text("Recorded severity: ${severityLabels[0]}", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(6.dp))
        }
        AnswerGrid(name, severityLabels, severity, firstChoice = 1) { rating ->
            edit { d -> d.changeCheck(date, slot) { val value = if (it.symptoms[name] == rating) UNRATED_SYMPTOM else rating
                it.copy(symptoms = it.symptoms + (name to value)) } }
        }
    }

}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ContextOptions(day: Day?, date: String, edit: DiaryEdit) {
    val selected = day?.context.orEmpty()
    val hasComment = !day?.comment.isNullOrBlank()
    var expanded by rememberSaveable(date) { mutableStateOf(hasComment) }
    var focusOnOpen by remember { mutableStateOf(false) }
    val presets = listOf("Fighting a bug", "Unusual stress", "Change in medication", "Period")
    QuestionText("Context")
    Spacer(Modifier.height(10.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (name in (presets + selected.sorted()).distinct()) {
            val checked = name in selected
            DiaryChip(name, checked, onClick = {
                edit { d -> d.changeDay(date) { it.copy(context = it.context.toggle(name)) } }
            }, symbol = if (checked) "−" else "+", remove = checked)
        }
        DiaryChip("Personal comment", expanded || hasComment, onClick = {
            expanded = !expanded
            focusOnOpen = expanded
        }, modifier = Modifier.semantics {
            stateDescription = if (expanded) "Expanded" else if (hasComment) "Collapsed, has comment" else "Collapsed"
        }, symbol = if (expanded) "▴" else "▾")
    }
    if (expanded) {
        val focus = remember { FocusRequester() }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = day?.comment.orEmpty(),
            onValueChange = { text ->
                edit { d -> d.changeDay(date) { it.copy(comment = text.ifBlank { null }) } }
            },
            label = { Text("Personal comment") },
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
            minLines = 4,
            maxLines = 8
        )
        LaunchedEffect(Unit) {
            if (focusOnOpen) {
                focus.requestFocus()
                focusOnOpen = false
            }
        }
    }
}
