package pl.drugplanner.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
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
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.drugplanner.R
import pl.drugplanner.domain.TimeSlot
import pl.drugplanner.ui.common.TimePickerDialog
import pl.drugplanner.ui.common.formatted
import java.time.LocalTime

@Composable
fun SettingsScreen(viewModel: SettingsViewModel = hiltViewModel()) {
    val slots by viewModel.slots.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<TimeSlot?>(null) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            stringResource(R.string.settings_slots_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 16.dp).semantics { heading() },
        )
        Text(
            stringResource(R.string.settings_slots_hint),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        slots.forEach { slot ->
            ListItem(
                headlineContent = { Text(slot.label) },
                trailingContent = { Text(slot.time.formatted(), style = MaterialTheme.typography.titleMedium) },
                modifier = Modifier.fillMaxWidth().clickable { editing = slot },
            )
        }
        OutlinedButton(
            onClick = { editing = TimeSlot(label = "", time = LocalTime.of(12, 0), sortOrder = 0) },
            modifier = Modifier.padding(horizontal = 16.dp),
        ) {
            Icon(Icons.Outlined.Add, contentDescription = null)
            Text(stringResource(R.string.settings_slot_add))
        }
        Text(
            stringResource(R.string.settings_disclaimer),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp),
        )
    }

    editing?.let { slot ->
        SlotDialog(slot, onDismiss = { editing = null }) {
            viewModel.saveSlot(it)
            editing = null
        }
    }
}

@Composable
private fun SlotDialog(
    initial: TimeSlot,
    onDismiss: () -> Unit,
    onSave: (TimeSlot) -> Unit,
) {
    var label by remember { mutableStateOf(initial.label) }
    var time by remember { mutableStateOf(initial.time) }
    var pickTime by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial.id == 0L) R.string.settings_slot_add else R.string.settings_slot_edit)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text(stringResource(R.string.field_slot_label)) },
                    isError = label.isBlank(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedButton(onClick = { pickTime = true }) {
                    Text(stringResource(R.string.settings_slot_time, time.formatted()))
                }
                Text(stringResource(R.string.settings_slot_meal_hint), style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(enabled = label.isNotBlank(), onClick = { onSave(initial.copy(label = label, time = time)) }) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
    if (pickTime) {
        TimePickerDialog(time, onDismiss = { pickTime = false }) {
            time = it
            pickTime = false
        }
    }
}
