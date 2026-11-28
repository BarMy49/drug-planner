package pl.drugplanner.ui.medications

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import pl.drugplanner.R
import pl.drugplanner.domain.RecurrenceType
import pl.drugplanner.domain.Schedule
import pl.drugplanner.domain.TimeSlot
import pl.drugplanner.domain.TimingType
import pl.drugplanner.ui.common.formatAmount
import pl.drugplanner.ui.common.formatted
import pl.drugplanner.ui.common.mealNote
import pl.drugplanner.ui.common.recurrenceLabel

@Composable
fun ScheduleCard(
    schedule: Schedule,
    slots: List<TimeSlot>,
    unit: String,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                val whenText =
                    when {
                        schedule.recurrenceType == RecurrenceType.AS_NEEDED -> null
                        schedule.timingType == TimingType.SLOT ->
                            slots.firstOrNull { it.id == schedule.slotId }?.let { "${it.label} ${it.time.formatted()}" }
                        else -> schedule.exactTime?.formatted()
                    }
                Text(
                    listOfNotNull("${formatAmount(schedule.doseAmount)} $unit", whenText).joinToString(" · "),
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    listOfNotNull(
                        recurrenceLabel(schedule),
                        mealNote(schedule.mealRelation, schedule.mealOffsetMinutes),
                        if (!schedule.isActive) stringResource(R.string.schedule_inactive) else null,
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            IconButton(onClick = onEdit) { Icon(Icons.Outlined.Edit, contentDescription = stringResource(R.string.action_edit)) }
            IconButton(onClick = onDelete) { Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.action_delete)) }
        }
    }
}
