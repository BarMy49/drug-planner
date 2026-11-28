package pl.drugplanner.ui.medications

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import pl.drugplanner.R
import pl.drugplanner.domain.MealRelation
import pl.drugplanner.domain.RecurrenceType
import pl.drugplanner.domain.TimeSlot
import pl.drugplanner.domain.TimingType
import pl.drugplanner.domain.Weekdays
import pl.drugplanner.ui.common.Amounts
import pl.drugplanner.ui.common.DatePickerDialogCompat
import pl.drugplanner.ui.common.TimePickerDialog
import pl.drugplanner.ui.common.currentLocale
import pl.drugplanner.ui.common.formatted
import pl.drugplanner.ui.common.weekdayShort
import java.time.DayOfWeek
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScheduleEditorDialog(
    initial: ScheduleDraft,
    slots: List<TimeSlot>,
    unit: String,
    onDismiss: () -> Unit,
    onSave: (ScheduleDraft) -> Unit,
) {
    val locale = currentLocale()
    var draft by remember { mutableStateOf(initial.copy(slotId = initial.slotId ?: slots.firstOrNull()?.id)) }
    var amountText by remember { mutableStateOf(initial.doseAmount?.let { Amounts.format(it, locale) } ?: "") }
    var offsetText by remember { mutableStateOf(initial.mealOffsetMinutes.takeIf { it > 0 }?.toString() ?: "") }
    var intervalText by remember { mutableStateOf(initial.intervalDays.toString()) }
    var pickTime by remember { mutableStateOf(false) }
    var pickStart by remember { mutableStateOf(false) }
    var pickEnd by remember { mutableStateOf(false) }
    val dateFormat = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    val asNeeded = draft.recurrenceType == RecurrenceType.AS_NEEDED

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial.id == 0L) R.string.schedule_add_title else R.string.schedule_edit_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = {
                        amountText = it
                        draft = draft.copy(doseAmount = Amounts.parse(it)?.takeIf { v -> v > 0 })
                    },
                    label = { Text(stringResource(R.string.field_dose_amount, unit)) },
                    isError = draft.doseAmount == null,
                    supportingText = { Text(stringResource(R.string.field_dose_amount_hint)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )

                SectionTitle(R.string.schedule_section_recurrence)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RecurrenceType.entries.forEach { type ->
                        FilterChip(
                            selected = draft.recurrenceType == type,
                            onClick = { draft = draft.copy(recurrenceType = type) },
                            label = { Text(recurrenceTypeLabel(type)) },
                        )
                    }
                }
                when (draft.recurrenceType) {
                    RecurrenceType.WEEKDAYS ->
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            DayOfWeek.entries.forEach { day ->
                                FilterChip(
                                    selected = Weekdays.contains(draft.weekdaysMask, day),
                                    onClick = { draft = draft.copy(weekdaysMask = draft.weekdaysMask xor Weekdays.bit(day)) },
                                    label = { Text(weekdayShort(day)) },
                                )
                            }
                        }
                    RecurrenceType.INTERVAL ->
                        OutlinedTextField(
                            value = intervalText,
                            onValueChange = {
                                intervalText = it.filter(Char::isDigit).take(3)
                                draft = draft.copy(intervalDays = intervalText.toIntOrNull() ?: 0)
                            },
                            label = { Text(stringResource(R.string.field_interval_days)) },
                            isError = draft.intervalDays < 1,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    RecurrenceType.AS_NEEDED ->
                        Text(stringResource(R.string.schedule_as_needed_hint), style = MaterialTheme.typography.bodySmall)
                    RecurrenceType.DAILY -> Unit
                }

                if (!asNeeded) {
                    SectionTitle(R.string.schedule_section_time)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        slots.forEach { slot ->
                            FilterChip(
                                selected = draft.timingType == TimingType.SLOT && draft.slotId == slot.id,
                                onClick = { draft = draft.copy(timingType = TimingType.SLOT, slotId = slot.id) },
                                label = { Text("${slot.label} ${slot.time.formatted()}") },
                            )
                        }
                        FilterChip(
                            selected = draft.timingType == TimingType.EXACT,
                            onClick = {
                                draft = draft.copy(timingType = TimingType.EXACT)
                                pickTime = true
                            },
                            label = {
                                Text(
                                    if (draft.timingType == TimingType.EXACT) {
                                        stringResource(R.string.schedule_exact_time_value, draft.exactTime.formatted())
                                    } else {
                                        stringResource(R.string.schedule_exact_time)
                                    },
                                )
                            },
                        )
                    }

                    SectionTitle(R.string.schedule_section_meal)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MealRelation.entries.forEach { relation ->
                            FilterChip(
                                selected = draft.mealRelation == relation,
                                onClick = { draft = draft.copy(mealRelation = relation) },
                                label = { Text(mealRelationLabel(relation)) },
                            )
                        }
                    }
                    if (draft.mealRelation == MealRelation.BEFORE || draft.mealRelation == MealRelation.AFTER) {
                        OutlinedTextField(
                            value = offsetText,
                            onValueChange = {
                                offsetText = it.filter(Char::isDigit).take(3)
                                draft = draft.copy(mealOffsetMinutes = offsetText.toIntOrNull() ?: 0)
                            },
                            label = { Text(stringResource(R.string.field_meal_offset)) },
                            supportingText = {
                                if (draft.timingType == TimingType.EXACT) Text(stringResource(R.string.schedule_meal_exact_hint))
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                SectionTitle(R.string.schedule_section_dates)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { pickStart = true }) {
                        Text(stringResource(R.string.schedule_start_date, draft.startDate.format(dateFormat)))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { pickEnd = true }) {
                        Text(
                            draft.endDate?.let { stringResource(R.string.schedule_end_date, it.format(dateFormat)) }
                                ?: stringResource(R.string.schedule_no_end_date),
                        )
                    }
                    if (draft.endDate != null) {
                        TextButton(onClick = { draft = draft.copy(endDate = null) }) { Text(stringResource(R.string.action_clear)) }
                    }
                }
                if (draft.endDate != null && draft.endDate!!.isBefore(draft.startDate)) {
                    Text(stringResource(R.string.schedule_end_before_start), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = draft.isValid, onClick = { onSave(draft) }) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )

    if (pickTime) {
        TimePickerDialog(draft.exactTime, onDismiss = { pickTime = false }) {
            draft = draft.copy(exactTime = it)
            pickTime = false
        }
    }
    if (pickStart) {
        DatePickerDialogCompat(draft.startDate, onDismiss = { pickStart = false }) {
            if (it != null) draft = draft.copy(startDate = it)
            pickStart = false
        }
    }
    if (pickEnd) {
        DatePickerDialogCompat(draft.endDate ?: draft.startDate, onDismiss = { pickEnd = false }) {
            draft = draft.copy(endDate = it)
            pickEnd = false
        }
    }
}

@Composable
private fun SectionTitle(res: Int) {
    Text(
        stringResource(res),
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(top = 8.dp).semantics { heading() },
    )
}

@Composable
fun recurrenceTypeLabel(type: RecurrenceType): String =
    stringResource(
        when (type) {
            RecurrenceType.DAILY -> R.string.recurrence_daily
            RecurrenceType.WEEKDAYS -> R.string.recurrence_weekdays
            RecurrenceType.INTERVAL -> R.string.recurrence_interval
            RecurrenceType.AS_NEEDED -> R.string.recurrence_as_needed
        },
    )

@Composable
fun mealRelationLabel(relation: MealRelation): String =
    stringResource(
        when (relation) {
            MealRelation.NONE -> R.string.meal_relation_none
            MealRelation.BEFORE -> R.string.meal_relation_before
            MealRelation.WITH -> R.string.meal_relation_with
            MealRelation.AFTER -> R.string.meal_relation_after
        },
    )
