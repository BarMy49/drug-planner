package pl.drugplanner.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.drugplanner.R
import pl.drugplanner.backup.ImportMode
import pl.drugplanner.data.catalog.CatalogProgress
import pl.drugplanner.data.catalog.CatalogSyncState
import pl.drugplanner.domain.ReminderSettings
import pl.drugplanner.domain.TimeSlot
import pl.drugplanner.ui.common.TimePickerDialog
import pl.drugplanner.ui.common.currentLocale
import pl.drugplanner.ui.common.formatted
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun SettingsScreen(
    onOpenReliability: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val slots by viewModel.slots.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val catalogInfo by viewModel.catalogInfo.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<TimeSlot?>(null) }
    val backupState by viewModel.backupState.collectAsStateWithLifecycle()
    val exportLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(BACKUP_MIME)) { uri ->
            uri?.let(viewModel::exportBackup)
        }
    val importLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri?.let(viewModel::previewBackup)
        }
    val backupFileName = stringResource(R.string.backup_file_name, LocalDate.now().toString())

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 16.dp),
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
        settings?.let { current ->
            ReminderSettingsSection(current.reminders, viewModel::setReminders)
            SectionHeader(R.string.settings_privacy_title)
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_hide_names)) },
                supportingContent = { Text(stringResource(R.string.settings_hide_names_description)) },
                trailingContent = { Switch(checked = current.hideNamesOnLockScreen, onCheckedChange = null) },
                modifier =
                    Modifier.toggleable(
                        value = current.hideNamesOnLockScreen,
                        role = Role.Switch,
                        onValueChange = viewModel::setHideNames,
                    ),
            )
        }
        SectionHeader(R.string.settings_catalog_title)
        catalogInfo?.let { info ->
            Text(
                stringResource(
                    R.string.settings_catalog_version,
                    if (info.version == 0L) stringResource(R.string.settings_catalog_builtin) else info.version.toString(),
                    info.productCount,
                ),
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            OutlinedButton(
                onClick = viewModel::syncCatalogNow,
                enabled = info.sync.state != CatalogSyncState.RUNNING,
                modifier = Modifier.padding(horizontal = 16.dp),
            ) {
                Text(
                    stringResource(
                        if (info.sync.state ==
                            CatalogSyncState.RUNNING
                        ) {
                            R.string.settings_catalog_syncing
                        } else {
                            R.string.settings_catalog_sync
                        },
                    ),
                )
            }
            if (info.sync.state == CatalogSyncState.RUNNING) CatalogSyncProgress(info.sync.progress)
            when (info.sync.state) {
                CatalogSyncState.FAILED -> R.string.settings_catalog_failed
                CatalogSyncState.REFUSED -> R.string.settings_catalog_refused
                CatalogSyncState.SUCCEEDED -> R.string.settings_catalog_done
                else -> null
            }?.let { Text(stringResource(it), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp)) }
        }
        settings?.let { current ->
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_catalog_wifi)) },
                supportingContent = { Text(stringResource(R.string.settings_catalog_wifi_description)) },
                trailingContent = { Switch(checked = current.catalogWifiOnly, onCheckedChange = null) },
                modifier =
                    Modifier.toggleable(
                        value = current.catalogWifiOnly,
                        role = Role.Switch,
                        onValueChange = viewModel::setCatalogWifiOnly,
                    ),
            )
        }
        Text(
            stringResource(R.string.settings_catalog_source),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        SectionHeader(R.string.backup_title)
        Text(
            stringResource(R.string.backup_description),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { exportLauncher.launch(backupFileName) },
                enabled = backupState != SettingsViewModel.BackupState.Working,
            ) { Text(stringResource(R.string.backup_export)) }
            OutlinedButton(
                onClick = { importLauncher.launch(BACKUP_OPEN_MIMES) },
                enabled = backupState != SettingsViewModel.BackupState.Working,
            ) { Text(stringResource(R.string.backup_import)) }
        }
        SectionHeader(R.string.reliability_title)
        ListItem(
            headlineContent = { Text(stringResource(R.string.reliability_title)) },
            supportingContent = { Text(stringResource(R.string.settings_reliability_description)) },
            modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenReliability),
        )
        SectionHeader(R.string.settings_about_title)
        Text(
            stringResource(R.string.settings_disclaimer),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp),
        )
    }

    BackupDialogs(
        state = backupState,
        onImport = viewModel::importBackup,
        onDismiss = viewModel::dismissBackup,
    )

    editing?.let { slot ->
        SlotDialog(slot, onDismiss = { editing = null }) {
            viewModel.saveSlot(it)
            editing = null
        }
    }
}

private const val BACKUP_MIME = "application/json"

// Część menedżerów plików podaje dla .json typ ogólny, więc dopuszczamy też te typy.
private val BACKUP_OPEN_MIMES = arrayOf("application/json", "application/octet-stream", "text/plain")

@Composable
private fun BackupDialogs(
    state: SettingsViewModel.BackupState,
    onImport: (ImportMode) -> Unit,
    onDismiss: () -> Unit,
) {
    when (state) {
        SettingsViewModel.BackupState.Idle, SettingsViewModel.BackupState.Working -> Unit
        is SettingsViewModel.BackupState.Done ->
            AlertDialog(
                onDismissRequest = onDismiss,
                confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_ok)) } },
                text = { Text(stringResource(state.messageRes)) },
            )
        is SettingsViewModel.BackupState.Preview -> {
            val p = state.preview
            var confirmReplace by remember { mutableStateOf(false) }
            val exported =
                p.exportedAt
                    .atZone(ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM).withLocale(currentLocale()))
            AlertDialog(
                onDismissRequest = onDismiss,
                title = {
                    Text(
                        stringResource(if (confirmReplace) R.string.backup_replace_confirm_title else R.string.backup_preview_title),
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (confirmReplace) {
                            Text(stringResource(R.string.backup_replace_confirm_text))
                        } else {
                            Text(stringResource(R.string.backup_preview_exported, exported))
                            Text(pluralStringResource(R.plurals.backup_medications, p.medications, p.medications))
                            Text(pluralStringResource(R.plurals.backup_schedules, p.schedules, p.schedules))
                            Text(pluralStringResource(R.plurals.backup_logs, p.intakeLogs, p.intakeLogs))
                            Text(stringResource(R.string.backup_mode_hint), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                },
                confirmButton = {
                    if (confirmReplace) {
                        TextButton(onClick = { onImport(ImportMode.REPLACE) }) { Text(stringResource(R.string.backup_replace_confirm)) }
                    } else {
                        TextButton(onClick = { confirmReplace = true }) { Text(stringResource(R.string.backup_mode_replace)) }
                    }
                },
                dismissButton = {
                    Row {
                        TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
                        if (!confirmReplace) {
                            TextButton(onClick = { onImport(ImportMode.MERGE) }) { Text(stringResource(R.string.backup_mode_merge)) }
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun SectionHeader(res: Int) {
    Text(
        stringResource(res),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp).semantics { heading() },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReminderSettingsSection(
    value: ReminderSettings,
    onChange: (ReminderSettings) -> Unit,
) {
    SectionHeader(R.string.settings_repeat_title)
    Text(
        stringResource(R.string.settings_repeat_hint),
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.padding(horizontal = 16.dp),
    )
    Text(stringResource(R.string.settings_repeat_interval), modifier = Modifier.padding(start = 16.dp, top = 8.dp))
    FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(5, 10, 15, 30, 60).forEach { minutes ->
            FilterChip(
                selected = value.repeatIntervalMinutes == minutes,
                onClick = { onChange(value.copy(repeatIntervalMinutes = minutes)) },
                label = { Text(stringResource(R.string.settings_minutes, minutes)) },
            )
        }
    }
    Text(stringResource(R.string.settings_repeat_count), modifier = Modifier.padding(start = 16.dp, top = 8.dp))
    FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        (0..5).forEach { count ->
            FilterChip(
                selected = value.maxRepeats == count,
                onClick = { onChange(value.copy(maxRepeats = count)) },
                label = { Text(if (count == 0) stringResource(R.string.settings_repeat_none) else count.toString()) },
            )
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

/** Pasek nieokreślony, dopóki nie płyną dane albo gdy plik okazał się większy, niż zakładaliśmy. */
@Composable
internal fun CatalogSyncProgress(progress: CatalogProgress?) {
    val modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
    if (progress != null && progress.readBytes <= progress.totalBytes) {
        LinearProgressIndicator(progress = { progress.readBytes.toFloat() / progress.totalBytes }, modifier = modifier)
    } else {
        LinearProgressIndicator(modifier = modifier)
    }
    Text(
        if (progress == null) {
            stringResource(R.string.settings_catalog_connecting)
        } else {
            stringResource(
                R.string.settings_catalog_progress,
                (progress.readBytes / BYTES_IN_MB).toInt(),
                (maxOf(progress.readBytes, progress.totalBytes) / BYTES_IN_MB).toInt(),
            )
        },
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.padding(horizontal = 16.dp),
    )
}

private const val BYTES_IN_MB = 1_000_000L
