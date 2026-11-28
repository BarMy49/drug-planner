package pl.drugplanner.ui.medications

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import pl.drugplanner.R
import pl.drugplanner.domain.MedicationForm
import pl.drugplanner.domain.MedicationKind
import pl.drugplanner.ui.common.MEDICATION_COLORS
import pl.drugplanner.ui.common.UNIT_OPTIONS
import pl.drugplanner.ui.common.defaultUnitRes
import pl.drugplanner.ui.common.formLabel
import pl.drugplanner.ui.common.kindLabel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MedicationDetailsFields(
    draft: MedicationDraft,
    onChange: (MedicationDraft) -> Unit,
    resolveUnit: (Int) -> String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MedicationKind.entries.forEach { kind ->
                FilterChip(
                    selected = draft.kind == kind,
                    onClick = { onChange(draft.copy(kind = kind)) },
                    label = { Text(kindLabel(kind)) },
                )
            }
        }
        OutlinedTextField(
            value = draft.name,
            onValueChange = { onChange(draft.copy(name = it)) },
            label = { Text(stringResource(R.string.field_name)) },
            isError = draft.name.isBlank(),
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = draft.substance,
            onValueChange = { onChange(draft.copy(substance = it)) },
            label = { Text(stringResource(R.string.field_substance)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = draft.strength,
            onValueChange = { onChange(draft.copy(strength = it)) },
            label = { Text(stringResource(R.string.field_strength)) },
            placeholder = { Text(stringResource(R.string.field_strength_placeholder)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        FieldTitle(R.string.field_form)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MedicationForm.entries.forEach { form ->
                FilterChip(
                    selected = draft.form == form,
                    onClick = {
                        // Jednostka podąża za postacią, dopóki użytkownik nie wpisał własnej.
                        val autoUnit = draft.unit.isBlank() || draft.unit == resolveUnit(defaultUnitRes(draft.form))
                        onChange(draft.copy(form = form, unit = if (autoUnit) resolveUnit(defaultUnitRes(form)) else draft.unit))
                    },
                    label = { Text(formLabel(form)) },
                )
            }
        }
        FieldTitle(R.string.field_unit)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            UNIT_OPTIONS.forEach { res ->
                val unit = resolveUnit(res)
                FilterChip(selected = draft.unit == unit, onClick = { onChange(draft.copy(unit = unit)) }, label = { Text(unit) })
            }
        }
        OutlinedTextField(
            value = draft.unit,
            onValueChange = { onChange(draft.copy(unit = it)) },
            label = { Text(stringResource(R.string.field_unit_custom)) },
            isError = draft.unit.isBlank(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        FieldTitle(R.string.field_color)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MEDICATION_COLORS.forEachIndexed { index, color ->
                val selected = draft.color == color
                val description = stringResource(R.string.field_color_option, index + 1)
                Box(
                    Modifier
                        .size(48.dp)
                        .selectable(selected = selected, role = Role.RadioButton, onClick = { onChange(draft.copy(color = color)) })
                        .semantics { contentDescription = description },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .size(if (selected) 36.dp else 28.dp)
                            .background(if (color != 0) Color(color) else MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                            .border(
                                width = if (selected) 3.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                shape = CircleShape,
                            ),
                    )
                }
            }
        }
        OutlinedTextField(
            value = draft.notes,
            onValueChange = { onChange(draft.copy(notes = it)) },
            label = { Text(stringResource(R.string.field_notes)) },
            minLines = 2,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
fun StockFields(
    draft: MedicationDraft,
    onChange: (MedicationDraft) -> Unit,
    showInitialStock: Boolean,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .toggleable(value = draft.trackStock, role = Role.Switch, onValueChange = { onChange(draft.copy(trackStock = it)) }),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.field_track_stock), modifier = Modifier.weight(1f))
            Switch(checked = draft.trackStock, onCheckedChange = null)
        }
        if (draft.trackStock) {
            if (showInitialStock) {
                OutlinedTextField(
                    value = draft.initialStockText,
                    onValueChange = { onChange(draft.copy(initialStockText = it)) },
                    label = { Text(stringResource(R.string.field_initial_stock, draft.unit)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            OutlinedTextField(
                value = draft.thresholdText,
                onValueChange = { onChange(draft.copy(thresholdText = it.filter(Char::isDigit).take(3))) },
                label = { Text(stringResource(R.string.field_low_stock_threshold)) },
                isError = draft.threshold == null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun FieldTitle(res: Int) {
    Text(stringResource(res), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp).semantics { heading() })
}
