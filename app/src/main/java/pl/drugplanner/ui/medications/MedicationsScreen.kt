package pl.drugplanner.ui.medications

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.drugplanner.R
import pl.drugplanner.ui.common.formatAmount
import pl.drugplanner.ui.common.kindLabel

@Composable
fun MedicationsScreen(
    onAdd: () -> Unit,
    onOpen: (Long) -> Unit,
    viewModel: MedicationsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Scaffold(
        floatingActionButton = {
            if (!state.showArchived) {
                ExtendedFloatingActionButton(
                    onClick = onAdd,
                    icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                    text = { Text(stringResource(R.string.medications_add)) },
                )
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !state.showArchived,
                        onClick = { viewModel.setShowArchived(false) },
                        label = { Text(stringResource(R.string.medications_active)) },
                    )
                    FilterChip(
                        selected = state.showArchived,
                        onClick = { viewModel.setShowArchived(true) },
                        label = { Text(stringResource(R.string.medications_archive, state.archivedCount)) },
                    )
                }
            }
            if (!state.loading && state.items.isEmpty()) {
                item {
                    Text(
                        stringResource(if (state.showArchived) R.string.medications_archive_empty else R.string.medications_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                }
            }
            items(state.items, key = { it.medication.id }) { item -> MedicationRow(item, onClick = { onOpen(item.medication.id) }) }
        }
    }
}

@Composable
private fun MedicationRow(
    item: MedicationListItem,
    onClick: () -> Unit,
) {
    val med = item.medication
    Card(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(12.dp)
                    .background(if (med.color != 0) Color(med.color) else MaterialTheme.colorScheme.outlineVariant, CircleShape),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(listOfNotNull(med.name, med.strength).joinToString(" "), style = MaterialTheme.typography.titleMedium)
                Text(kindLabel(med.kind), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (med.trackStock) {
                    val days = item.forecast.daysOfSupply
                    val stock = "${formatAmount(med.stockQuantity)} ${med.unit}"
                    val text =
                        if (days != null) {
                            stringResource(R.string.medications_stock_with_days, stock, pluralStringResource(R.plurals.days, days, days))
                        } else {
                            stringResource(R.string.medications_stock, stock)
                        }
                    Text(
                        text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (item.forecast.isLow) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            if (item.forecast.isLow) {
                Icon(
                    Icons.Outlined.Warning,
                    contentDescription = stringResource(R.string.medications_low_stock_cd),
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}
