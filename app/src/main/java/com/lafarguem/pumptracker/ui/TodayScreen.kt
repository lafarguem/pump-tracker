package com.lafarguem.pumptracker.ui

import androidx.compose.animation.core.animateIntAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lafarguem.pumptracker.R
import com.lafarguem.pumptracker.data.Change
import com.lafarguem.pumptracker.data.Direction
import com.lafarguem.pumptracker.data.Entry
import com.lafarguem.pumptracker.data.Exercise
import com.lafarguem.pumptracker.data.Recent
import com.lafarguem.pumptracker.data.formatCount
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private val headerFormat = DateTimeFormatter.ofPattern("EEEE d MMMM")
private val timeFormat = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
private const val MAX_AMOUNT = 9999

@Composable
fun TodayScreen(
    date: LocalDate,
    entries: List<Entry>,
    recent: Map<Exercise, Recent>,
    presets: Map<Exercise, List<Int>>,
    onAdd: (Exercise, Int) -> Unit,
    onDelete: (Long) -> Unit,
    onSavePresets: (Map<Exercise, List<Int>>) -> Unit,
    modifier: Modifier = Modifier,
) {
    var customFor by rememberSaveable { mutableStateOf<Exercise?>(null) }
    var editingPresets by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(Modifier.padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Today", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        date.format(headerFormat),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { editingPresets = true }) {
                    Icon(
                        painterResource(R.drawable.ic_tune),
                        contentDescription = "Edit quick-add amounts",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        items(Exercise.entries, key = { it.name }) { exercise ->
            ExerciseCard(
                exercise = exercise,
                recent = recent[exercise],
                steps = presets[exercise] ?: exercise.defaultSteps,
                onAdd = { onAdd(exercise, it) },
                onCustom = { customFor = exercise },
            )
        }
        if (entries.isNotEmpty()) {
            item {
                Text(
                    "Log",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            items(entries, key = { it.id }) { entry ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        Instant.ofEpochMilli(entry.timestamp).atZone(ZoneId.systemDefault()).format(timeFormat),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = 16.dp),
                    )
                    Text(
                        "+${entry.amount} ${stringResource(entry.exercise.label).lowercase()}",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { onDelete(entry.id) }) {
                        Icon(
                            painterResource(R.drawable.ic_delete),
                            contentDescription = "Delete entry",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }

    customFor?.let { exercise ->
        CustomAmountDialog(
            exercise = exercise,
            onConfirm = {
                onAdd(exercise, it)
                customFor = null
            },
            onDismiss = { customFor = null },
        )
    }
    if (editingPresets) {
        PresetsDialog(
            presets = presets,
            onSave = {
                onSavePresets(it)
                editingPresets = false
            },
            onDismiss = { editingPresets = false },
        )
    }
}

@Composable
fun ExerciseDot(exercise: Exercise, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(10.dp)
            .background(exercise.accent, CircleShape)
    )
}

/** "▲ 12%" in green, "▼ 8%" in red; renders nothing when there is nothing to compare. */
@Composable
fun TrendText(
    change: Change,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    textAlign: TextAlign? = null,
) {
    val label = change.label()
    Text(
        text = label ?: placeholder ?: return,
        modifier = modifier,
        style = MaterialTheme.typography.labelLarge,
        color = trendColor(change.takeIf { label != null }),
        textAlign = textAlign,
    )
}

@Composable
fun trendColor(change: Change?): Color = when (change?.direction) {
    Direction.UP -> TrendUp
    Direction.DOWN -> TrendDown
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

@Composable
private fun ExerciseCard(
    exercise: Exercise,
    recent: Recent?,
    steps: List<Int>,
    onAdd: (Int) -> Unit,
    onCustom: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val total by animateIntAsState(recent?.today ?: 0, label = "today")

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ExerciseDot(exercise)
                        Text(
                            stringResource(exercise.label),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                    if (recent != null) {
                        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "${formatCount(recent.week.current)} in 7 days",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            TrendText(recent.week, Modifier.padding(start = 8.dp))
                        }
                    }
                }
                Text(
                    formatCount(total),
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val tight = PaddingValues(horizontal = 4.dp)
                steps.forEach { step ->
                    FilledTonalButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onAdd(step)
                        },
                        modifier = Modifier.weight(1f),
                        contentPadding = tight,
                    ) { Text("+$step") }
                }
                OutlinedButton(
                    onClick = onCustom,
                    modifier = Modifier.weight(1f),
                    contentPadding = tight,
                ) { Text("Other") }
            }
        }
    }
}

@Composable
private fun CustomAmountDialog(exercise: Exercise, onConfirm: (Int) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val amount = text.toIntOrNull()?.takeIf { it in 1..MAX_AMOUNT }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add ${stringResource(exercise.label).lowercase()}") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { new -> text = new.filter(Char::isDigit).take(4) },
                label = { Text("Reps") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { amount?.let(onConfirm) }),
                modifier = Modifier.focusRequester(focus),
            )
        },
        confirmButton = {
            TextButton(onClick = { amount?.let(onConfirm) }, enabled = amount != null) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun PresetsDialog(
    presets: Map<Exercise, List<Int>>,
    onSave: (Map<Exercise, List<Int>>) -> Unit,
    onDismiss: () -> Unit,
) {
    val fields = remember {
        Exercise.entries.associateWith { exercise ->
            (presets[exercise] ?: exercise.defaultSteps).map(Int::toString).toMutableStateList()
        }
    }
    val parsed = fields.mapValues { (_, texts) ->
        texts.map { text -> text.toIntOrNull()?.takeIf { it in 1..MAX_AMOUNT } }
    }
    val valid = parsed.values.all { steps -> steps.all { it != null } }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Quick-add amounts") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "Small widgets keep only the first amounts.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Exercise.entries.forEach { exercise ->
                    val texts = fields.getValue(exercise)
                    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        ExerciseDot(exercise)
                        Text(
                            stringResource(exercise.label),
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        texts.forEachIndexed { i, text ->
                            OutlinedTextField(
                                value = text,
                                onValueChange = { new -> texts[i] = new.filter(Char::isDigit).take(4) },
                                prefix = { Text("+") },
                                singleLine = true,
                                isError = parsed.getValue(exercise)[i] == null,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(parsed.mapValues { (_, steps) -> steps.filterNotNull() }) },
                enabled = valid,
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
