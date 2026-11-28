package pl.drugplanner.ui.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.drugplanner.R
import pl.drugplanner.domain.Dose
import pl.drugplanner.domain.DoseStatus
import pl.drugplanner.domain.Medication
import pl.drugplanner.ui.common.formatAmount
import pl.drugplanner.ui.common.formatted
import pl.drugplanner.ui.common.mealNote
import pl.drugplanner.ui.reliability.rememberReliability
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun TodayScreen(
    onOpenMedication: (Long) -> Unit,
    onOpenReliability: () -> Unit,
    viewModel: TodayViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val resources = LocalResources.current
    var showAsNeeded by rememberSaveable { mutableStateOf(false) }
    val reliability = rememberReliability()

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is TodayEvent.Recorded -> {
                    val msg =
                        resources.getString(
                            if (event.taken) R.string.today_snackbar_taken else R.string.today_snackbar_skipped,
                            event.medicationName,
                        )
                    val result = snackbar.showSnackbar(msg, resources.getString(R.string.action_undo), duration = SnackbarDuration.Long)
                    if (result == SnackbarResult.ActionPerformed) viewModel.undo(event.logId)
                }
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            if (state.asNeededOptions.isNotEmpty()) {
                ExtendedFloatingActionButton(
                    onClick = { showAsNeeded = true },
                    icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                    text = { Text(stringResource(R.string.today_as_needed_button)) },
                )
            }
        },
    ) { padding ->
        TodayContent(
            state = state,
            onTake = viewModel::take,
            onSkip = viewModel::skip,
            onUndo = viewModel::undo,
            onOpenMedication = onOpenMedication,
            contentPadding = padding,
            showPermissionBanner = reliability.hasProblem,
            onOpenReliability = onOpenReliability,
        )
    }

    if (showAsNeeded) {
        AsNeededDialog(
            options = state.asNeededOptions,
            onDismiss = { showAsNeeded = false },
            onConfirm = { medId, amount ->
                showAsNeeded = false
                viewModel.logAsNeeded(medId, amount)
            },
        )
    }
}

@Composable
fun TodayContent(
    state: TodayUiState,
    onTake: (Dose) -> Unit,
    onSkip: (Dose) -> Unit,
    onUndo: (Long) -> Unit,
    onOpenMedication: (Long) -> Unit,
    contentPadding: PaddingValues = PaddingValues(),
    showPermissionBanner: Boolean = false,
    onOpenReliability: () -> Unit = {},
) {
    val dateText = state.date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL))
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(contentPadding),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Text(
                dateText,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
        }
        if (showPermissionBanner) {
            item { PermissionBanner(onOpenReliability) }
        }
        if (state.lowStock.isNotEmpty()) {
            item { LowStockBanner(state.lowStock, onOpenMedication) }
        }
        if (!state.loading && state.groups.isEmpty()) {
            item {
                Text(
                    stringResource(R.string.today_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(vertical = 24.dp),
                )
            }
        }
        state.groups.forEach { group ->
            item(key = "h-${group.label}-${group.time}") {
                val header = group.label?.let { "$it · ${group.time.formatted()}" } ?: group.time.formatted()
                Text(
                    header,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 12.dp).semantics { heading() },
                )
            }
            items(group.doses, key = { "d-${it.schedule.id}" }) { dose ->
                DoseCard(dose, onTake = { onTake(dose) }, onSkip = { onSkip(dose) }, onUndo = { dose.log?.let { onUndo(it.id) } })
            }
        }
        if (state.asNeededToday.isNotEmpty()) {
            item {
                Text(
                    stringResource(R.string.today_as_needed_header),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 12.dp).semantics { heading() },
                )
            }
            items(state.asNeededToday, key = { "a-${it.log.id}" }) { entry ->
                AsNeededCard(entry, onUndo = { onUndo(entry.log.id) })
            }
        }
    }
}

@Composable
private fun PermissionBanner(onOpen: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.NotificationsOff, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
            Spacer(Modifier.width(12.dp))
            Text(
                stringResource(R.string.today_permission_banner),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onOpen) { Text(stringResource(R.string.action_fix)) }
        }
    }
}

@Composable
private fun LowStockBanner(
    meds: List<Medication>,
    onOpen: (Long) -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Inventory2, contentDescription = null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.today_low_stock_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
                Text(
                    meds.joinToString(", ") { it.name },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }
            if (meds.size == 1) {
                TextButton(onClick = { onOpen(meds.single().id) }) { Text(stringResource(R.string.action_refill)) }
            }
        }
    }
}

@Composable
fun statusLabel(status: DoseStatus): String =
    stringResource(
        when (status) {
            DoseStatus.UPCOMING -> R.string.status_upcoming
            DoseStatus.DUE -> R.string.status_due
            DoseStatus.OVERDUE -> R.string.status_overdue
            DoseStatus.TAKEN -> R.string.status_taken
            DoseStatus.SKIPPED -> R.string.status_skipped
            DoseStatus.SNOOZED -> R.string.status_snoozed
        },
    )

@Composable
fun DoseCard(
    dose: Dose,
    onTake: () -> Unit,
    onSkip: () -> Unit,
    onUndo: () -> Unit,
) {
    val overdue = dose.status == DoseStatus.OVERDUE
    val confirmed = dose.isConfirmed
    val container =
        when {
            overdue -> MaterialTheme.colorScheme.errorContainer
            confirmed -> MaterialTheme.colorScheme.surfaceContainerLow
            else -> MaterialTheme.colorScheme.surfaceContainerHigh
        }
    val onContainer = if (overdue) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface
    Card(colors = CardDefaults.cardColors(containerColor = container, contentColor = onContainer), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    val title = listOfNotNull(dose.medication.name, dose.medication.strength).joinToString(" ")
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    val details =
                        listOfNotNull(
                            "${formatAmount(dose.amount)} ${dose.medication.unit}",
                            mealNote(dose.schedule.mealRelation, dose.schedule.mealOffsetMinutes),
                            if (dose.effectiveTime.toLocalTime() != dose.plannedTime || dose.slot == null) {
                                dose.effectiveTime.toLocalTime().formatted()
                            } else {
                                null
                            },
                        ).joinToString(" · ")
                    Text(details, style = MaterialTheme.typography.bodyMedium)
                }
                Text(
                    statusLabel(dose.status),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            ) {
                if (confirmed) {
                    TextButton(onClick = onUndo) { Text(stringResource(R.string.action_undo)) }
                } else {
                    OutlinedButton(onClick = onSkip) { Text(stringResource(R.string.action_skip)) }
                    Button(onClick = onTake) { Text(stringResource(R.string.action_taken)) }
                }
            }
        }
    }
}

@Composable
private fun AsNeededCard(
    entry: AsNeededEntry,
    onUndo: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(entry.medication.name, style = MaterialTheme.typography.titleMedium)
                val time =
                    entry.log.actedAt
                        .atZone(java.time.ZoneId.systemDefault())
                        .toLocalTime()
                        .formatted()
                Text("${formatAmount(entry.log.amount)} ${entry.medication.unit} · $time", style = MaterialTheme.typography.bodyMedium)
            }
            TextButton(onClick = onUndo) { Text(stringResource(R.string.action_undo)) }
        }
    }
}
