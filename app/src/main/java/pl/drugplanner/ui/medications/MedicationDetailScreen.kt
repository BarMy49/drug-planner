package pl.drugplanner.ui.medications

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.drugplanner.R
import pl.drugplanner.domain.IntakeStatus
import pl.drugplanner.domain.StockReason
import pl.drugplanner.ui.common.Amounts
import pl.drugplanner.ui.common.currentLocale
import pl.drugplanner.ui.common.formLabel
import pl.drugplanner.ui.common.formatAmount
import pl.drugplanner.ui.common.formatted
import pl.drugplanner.ui.common.kindLabel
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private enum class DetailDialog { EDIT, REFILL, CORRECT, DELETE }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MedicationDetailScreen(
    onBack: () -> Unit,
    onScan: () -> Unit,
    scannedEan: String?,
    onScannedConsumed: () -> Unit,
    viewModel: MedicationDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val packScan by viewModel.packScan.collectAsStateWithLifecycle()
    LaunchedEffect(scannedEan) {
        scannedEan?.let {
            viewModel.onPackScanned(it)
            onScannedConsumed()
        }
    }
    var dialog by remember { mutableStateOf<DetailDialog?>(null) }
    var editingSchedule by remember { mutableStateOf<ScheduleDraft?>(null) }
    val med = state.medication
    val locale = currentLocale()
    val dateTimeFormat = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).withLocale(locale)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(med?.name.orEmpty()) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                actions = {
                    if (med != null) {
                        IconButton(onClick = { dialog = DetailDialog.EDIT }) {
                            Icon(Icons.Outlined.Edit, contentDescription = stringResource(R.string.action_edit))
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (med == null) {
            if (!state.loading) {
                Text(stringResource(R.string.detail_not_found), Modifier.padding(padding).padding(16.dp))
            }
            return@Scaffold
        }
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                listOfNotNull(kindLabel(med.kind), formLabel(med.form), med.strength, med.substance).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
            )
            med.notes?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }

            Section(R.string.detail_section_schedules)
            state.schedules.forEach { schedule ->
                ScheduleCard(
                    schedule,
                    state.slots,
                    med.unit,
                    onEdit = { editingSchedule = ScheduleDraft.from(schedule) },
                    onDelete = { viewModel.deleteSchedule(schedule.id) },
                )
            }
            if (state.schedules.isEmpty()) Text(stringResource(R.string.detail_no_schedules))
            OutlinedButton(onClick = { editingSchedule = viewModel.newScheduleDraft() }) {
                Icon(Icons.Outlined.Add, contentDescription = null)
                Text(stringResource(R.string.schedule_add))
            }

            Section(R.string.detail_section_stock)
            if (med.trackStock) {
                Text(
                    stringResource(R.string.detail_stock_value, "${formatAmount(med.stockQuantity)} ${med.unit}"),
                    style = MaterialTheme.typography.titleMedium,
                    color = if (state.forecast?.isLow == true) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                )
                val days = state.forecast?.daysOfSupply
                Text(
                    if (days != null) {
                        stringResource(R.string.detail_forecast, pluralStringResource(R.plurals.days, days, days))
                    } else {
                        stringResource(R.string.detail_no_forecast)
                    },
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { dialog = DetailDialog.REFILL }) { Text(stringResource(R.string.action_refill)) }
                    OutlinedButton(onClick = { dialog = DetailDialog.CORRECT }) { Text(stringResource(R.string.action_correct)) }
                    OutlinedButton(onClick = onScan) { Text(stringResource(R.string.detail_scan_pack)) }
                }
                state.movements.take(10).forEach { m ->
                    Text(
                        "${m.at.atZone(ZoneId.systemDefault()).format(dateTimeFormat)} · ${stockReasonLabel(m.reason)} · " +
                            (if (m.delta > 0) "+" else "") + formatAmount(m.delta),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            } else {
                Text(stringResource(R.string.detail_stock_not_tracked))
            }

            Section(R.string.detail_section_history)
            if (state.history.isEmpty()) Text(stringResource(R.string.detail_no_history))
            state.history.forEach { log ->
                val planned =
                    log.plannedDate?.let { d ->
                        stringResource(
                            R.string.detail_history_planned,
                            d.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT)),
                            log.plannedTime?.formatted().orEmpty(),
                        )
                    } ?: stringResource(R.string.detail_history_as_needed)
                Text(
                    "${log.actedAt.atZone(ZoneId.systemDefault()).format(dateTimeFormat)} · " +
                        stringResource(if (log.status == IntakeStatus.TAKEN) R.string.status_taken else R.string.status_skipped) +
                        " · ${formatAmount(log.amount)} ${med.unit} · $planned",
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { viewModel.setArchived(!med.isArchived) }) {
                    Text(stringResource(if (med.isArchived) R.string.action_unarchive else R.string.action_archive))
                }
                TextButton(onClick = { dialog = DetailDialog.DELETE }) {
                    Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }

    val resources = LocalResources.current
    when (dialog) {
        DetailDialog.EDIT ->
            med?.let { current ->
                var draft by remember { mutableStateOf(MedicationDraft.from(current)) }
                AlertDialog(
                    onDismissRequest = { dialog = null },
                    title = { Text(stringResource(R.string.detail_edit_title)) },
                    text = {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            MedicationDetailsFields(draft, { draft = it }, resolveUnit = { resources.getString(it) })
                            StockFields(draft, { draft = it }, showInitialStock = false)
                        }
                    },
                    confirmButton = {
                        TextButton(enabled = draft.isDetailsValid && draft.threshold != null, onClick = {
                            viewModel.updateDetails(draft)
                            dialog = null
                        }) { Text(stringResource(R.string.action_save)) }
                    },
                    dismissButton = { TextButton(onClick = { dialog = null }) { Text(stringResource(R.string.action_cancel)) } },
                )
            }
        DetailDialog.REFILL ->
            AmountDialog(R.string.detail_refill_title, R.string.field_refill_amount, null, { dialog = null }) {
                if (it > 0) viewModel.refill(it)
                dialog = null
            }
        DetailDialog.CORRECT ->
            AmountDialog(R.string.detail_correct_title, R.string.field_correct_amount, med?.stockQuantity, { dialog = null }) {
                viewModel.correct(it)
                dialog = null
            }
        DetailDialog.DELETE ->
            AlertDialog(
                onDismissRequest = { dialog = null },
                title = { Text(stringResource(R.string.detail_delete_title)) },
                text = { Text(stringResource(R.string.detail_delete_message, med?.name.orEmpty())) },
                confirmButton = {
                    TextButton(onClick = {
                        dialog = null
                        viewModel.delete(onBack)
                    }) { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) }
                },
                dismissButton = { TextButton(onClick = { dialog = null }) { Text(stringResource(R.string.action_cancel)) } },
            )
        null -> Unit
    }

    packScan?.let { scan ->
        val title =
            if (scan.amount != null) {
                stringResource(R.string.detail_scan_found, scan.productName.orEmpty())
            } else {
                stringResource(R.string.detail_scan_not_found, scan.ean)
            }
        AmountDialog(title, R.string.field_refill_amount, scan.amount, viewModel::dismissPackScan) {
            if (it > 0) viewModel.refill(it)
            viewModel.dismissPackScan()
        }
    }

    editingSchedule?.let { draft ->
        ScheduleEditorDialog(
            initial = draft,
            slots = state.slots,
            unit = med?.unit.orEmpty(),
            onDismiss = { editingSchedule = null },
            onSave = {
                viewModel.saveSchedule(it)
                editingSchedule = null
            },
        )
    }
}

@Composable
private fun Section(res: Int) {
    Text(
        stringResource(res),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 16.dp).semantics { heading() },
    )
}

@Composable
fun stockReasonLabel(reason: StockReason): String =
    stringResource(
        when (reason) {
            StockReason.INTAKE -> R.string.stock_reason_intake
            StockReason.UNDO -> R.string.stock_reason_undo
            StockReason.REFILL -> R.string.stock_reason_refill
            StockReason.CORRECTION -> R.string.stock_reason_correction
        },
    )

@Composable
private fun AmountDialog(
    titleRes: Int,
    labelRes: Int,
    initial: Double?,
    onDismiss: () -> Unit,
    onConfirm: (Double) -> Unit,
) = AmountDialog(stringResource(titleRes), labelRes, initial, onDismiss, onConfirm)

@Composable
private fun AmountDialog(
    title: String,
    labelRes: Int,
    initial: Double?,
    onDismiss: () -> Unit,
    onConfirm: (Double) -> Unit,
) {
    val locale = currentLocale()
    var text by remember { mutableStateOf(initial?.let { Amounts.format(it, locale) } ?: "") }
    val value = Amounts.parse(text)?.takeIf { it >= 0 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(stringResource(labelRes)) },
                isError = value == null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(enabled = value != null, onClick = { value?.let(onConfirm) }) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
