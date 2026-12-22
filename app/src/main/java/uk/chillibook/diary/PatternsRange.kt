package uk.chillibook.diary

import android.app.DatePickerDialog
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

private val fullDate = DateTimeFormatter.ofPattern("d MMM yyyy")
private val briefDate = DateTimeFormatter.ofPattern("d MMM")

@Composable
internal fun PatternsRange(
    start: LocalDate, end: LocalDate, first: LocalDate, today: LocalDate,
    choose: (LocalDate, LocalDate) -> Unit
) {
    var editing by rememberSaveable { mutableStateOf(false) }
    val days = ChronoUnit.DAYS.between(start, end) + 1
    val from = start.format(if (start.year == end.year) briefDate else fullDate)
    val to = end.format(if (end.year == today.year && start.year == end.year) briefDate else fullDate)
    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.primary) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = { choose(start.minusDays(days), start.minusDays(1)) },
                enabled = start > first,
                modifier = Modifier.semantics { contentDescription = "Previous period" }
            ) { RangeChevron(180f) }
            Row(Modifier.weight(1f).clickable(role = Role.Button, onClickLabel = "Change date range") {
                editing = true
            }.heightIn(min = 52.dp).padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Text(if (start == end) to else "$from – $to", Modifier.weight(1f, fill = false),
                    textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.width(6.dp))
                RangeChevron(90f)
            }
            IconButton(
                onClick = {
                    val nextEnd = minOf(today, end.plusDays(days))
                    choose(nextEnd.minusDays(days - 1), nextEnd)
                },
                enabled = end < today,
                modifier = Modifier.semantics { contentDescription = "Next period" }
            ) { RangeChevron(0f) }
        }
    }
    if (editing) RangeDialog(start, end, first, today, dismiss = { editing = false }) { a, b ->
        editing = false
        choose(a, b)
    }
}

@Composable
private fun RangeChevron(angle: Float) {
    val color = LocalContentColor.current
    Canvas(Modifier.size(18.dp).rotate(angle)) {
        val tip = Offset(size.width * .65f, center.y)
        for (y in listOf(.2f, .8f)) {
            drawLine(color, Offset(size.width * .35f, size.height * y), tip, 2.dp.toPx(), StrokeCap.Round)
        }
    }
}

@Composable
private fun RangeDialog(
    start: LocalDate, end: LocalDate, first: LocalDate, today: LocalDate,
    dismiss: () -> Unit, choose: (LocalDate, LocalDate) -> Unit
) {
    var from by rememberSaveable { mutableStateOf(start) }
    var to by rememberSaveable { mutableStateOf(end) }
    val error = when {
        from > to -> "Choose a From date on or before the To date."
        to > today -> "Choose an end date on or before today."
        else -> null
    }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text("Date range") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Ending today")
                for (pair in listOf(7, 28, 90, 0).chunked(2)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (days in pair) {
                            val date = if (days == 0) first else today.minusDays(days - 1L)
                            FilterChip(
                                selected = from == date && to == today,
                                onClick = { from = date; to = today },
                                label = { Text(if (days == 0) "All time" else "$days days") },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            )
                        }
                    }
                }
                RangeDate("From", from, today) { from = it }
                RangeDate("To", to, today) { to = it }
                if (error != null) Text(error, color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = { Button(enabled = error == null, onClick = { choose(from, to) }) { Text("Apply") } },
        dismissButton = { TextButton(onClick = dismiss) { Text("Cancel") } }
    )
}

@Composable
private fun RangeDate(label: String, date: LocalDate, today: LocalDate, update: (LocalDate) -> Unit) {
    val context = LocalContext.current
    OutlinedButton(
        onClick = {
            DatePickerDialog(context, { _, year, month, day ->
                update(LocalDate.of(year, month + 1, day))
            }, date.year, date.monthValue - 1, date.dayOfMonth).apply {
                datePicker.maxDate = today.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            }.show()
        },
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        shape = RoundedCornerShape(14.dp)
    ) {
        Text("$label  ${date.format(fullDate)}")
    }
}
