package pl.drugplanner.ui.medications

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.drugplanner.R
import pl.drugplanner.data.catalog.CatalogHit
import pl.drugplanner.ui.common.defaultUnitRes

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddMedicationScreen(
    onClose: () -> Unit,
    onSaved: (Long) -> Unit,
    onScan: () -> Unit,
    scannedEan: String?,
    onScannedConsumed: () -> Unit,
    viewModel: AddMedicationViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val slots by viewModel.slots.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    var editing by remember { mutableStateOf<Pair<Int?, ScheduleDraft>?>(null) }

    LaunchedEffect(Unit) { viewModel.initUnit(resources.getString(defaultUnitRes(state.draft.form))) }
    LaunchedEffect(state.savedId) { state.savedId?.let(onSaved) }
    LaunchedEffect(scannedEan) {
        scannedEan?.let {
            viewModel.onScanned(it)
            onScannedConsumed()
        }
    }
    BackHandler { if (!viewModel.back()) onClose() }

    val stepTitle =
        stringResource(
            when (state.step) {
                WizardStep.SOURCE -> R.string.wizard_step_source
                WizardStep.DETAILS -> R.string.wizard_step_details
                WizardStep.SCHEDULES -> R.string.wizard_step_schedules
                WizardStep.STOCK -> R.string.wizard_step_stock
            },
        )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.wizard_title, state.step.ordinal + 1, WizardStep.entries.size, stepTitle)) },
                navigationIcon = {
                    IconButton(onClick = { if (!viewModel.back()) onClose() }) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
        bottomBar = {
            Row(
                Modifier.fillMaxWidth().padding(16.dp).imePadding(),
                horizontalArrangement = Arrangement.End,
            ) {
                when (state.step) {
                    WizardStep.SOURCE -> Unit
                    WizardStep.STOCK ->
                        Button(
                            enabled =
                                !state.saving &&
                                    (!state.draft.trackStock || (viewModel.initialStock != null && state.draft.threshold != null)),
                            onClick = viewModel::save,
                        ) { Text(stringResource(R.string.action_save)) }
                    else ->
                        Button(
                            enabled = state.step != WizardStep.DETAILS || state.draft.isDetailsValid,
                            onClick = viewModel::next,
                        ) { Text(stringResource(R.string.action_next)) }
                }
            }
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LinearProgressIndicator(
                progress = { (state.step.ordinal + 1) / WizardStep.entries.size.toFloat() },
                modifier = Modifier.fillMaxWidth(),
            )
            when (state.step) {
                WizardStep.SOURCE ->
                    SourceStep(
                        query = state.query,
                        suggestions = state.suggestions,
                        onQueryChange = viewModel::onQueryChange,
                        onPick = viewModel::pick,
                        onScan = onScan,
                        onManual = viewModel::manual,
                    )
                WizardStep.DETAILS -> {
                    state.notFoundEan?.let {
                        Text(
                            stringResource(R.string.wizard_ean_not_found, it),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.tertiary,
                        )
                    }
                    MedicationDetailsFields(state.draft, viewModel::updateDraft, resolveUnit = { resources.getString(it) })
                }
                WizardStep.SCHEDULES -> {
                    Text(stringResource(R.string.wizard_schedules_hint), style = MaterialTheme.typography.bodyMedium)
                    state.schedules.forEachIndexed { index, draft ->
                        val schedule = draft.toSchedule(0)
                        if (schedule != null) {
                            ScheduleCard(
                                schedule,
                                slots,
                                state.draft.unit,
                                onEdit = { editing = index to draft },
                                onDelete = { viewModel.removeSchedule(index) },
                            )
                        }
                    }
                    OutlinedButton(onClick = { editing = null to viewModel.newScheduleDraft() }) {
                        Icon(Icons.Outlined.Add, contentDescription = null)
                        Text(stringResource(R.string.schedule_add))
                    }
                }
                WizardStep.STOCK -> StockFields(state.draft, viewModel::updateDraft, showInitialStock = true)
            }
        }
    }

    editing?.let { (index, draft) ->
        ScheduleEditorDialog(
            initial = draft,
            slots = slots,
            unit = state.draft.unit,
            onDismiss = { editing = null },
            onSave = {
                viewModel.upsertSchedule(index, it)
                editing = null
            },
        )
    }
}

@Composable
private fun SourceStep(
    query: String,
    suggestions: List<CatalogHit>,
    onQueryChange: (String) -> Unit,
    onPick: (CatalogHit) -> Unit,
    onScan: () -> Unit,
    onManual: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            label = { Text(stringResource(R.string.wizard_search_label)) },
            supportingText = { Text(stringResource(R.string.wizard_search_hint)) },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        suggestions.forEach { hit ->
            ListItem(
                headlineContent = { Text(listOfNotNull(hit.name, hit.strength).joinToString(" ")) },
                supportingContent = { Text(listOfNotNull(hit.commonName, hit.form).joinToString(" · ")) },
                modifier = Modifier.fillMaxWidth().clickable { onPick(hit) },
            )
        }
        if (query.length >= 2 && suggestions.isEmpty()) {
            Text(stringResource(R.string.wizard_search_empty), style = MaterialTheme.typography.bodyMedium)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onScan) {
                Icon(Icons.Outlined.QrCodeScanner, contentDescription = null)
                Text(stringResource(R.string.wizard_scan))
            }
            OutlinedButton(onClick = onManual) { Text(stringResource(R.string.wizard_manual)) }
        }
    }
}
