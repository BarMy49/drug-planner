package pl.drugplanner.ui.history

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.drugplanner.R
import pl.drugplanner.domain.DayMark
import pl.drugplanner.domain.HistoryEntry
import pl.drugplanner.domain.HistoryStatus
import pl.drugplanner.ui.common.TIME_FORMAT
import pl.drugplanner.ui.common.currentLocale
import pl.drugplanner.ui.common.formatAmount
import pl.drugplanner.ui.common.formatted
import pl.drugplanner.ui.common.weekdayShort
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun HistoryScreen(viewModel: HistoryViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    HistoryContent(
        state = state,
        onMonth = viewModel::showMonth,
        onSelect = viewModel::select,
    )
}

@Composable
fun HistoryContent(
    state: HistoryUiState,
    onMonth: (YearMonth) -> Unit,
    onSelect: (LocalDate) -> Unit,
) {
    val locale = currentLocale()
    val dayFormat = DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale)
    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Text(
                stringResource(R.string.history_title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() },
            )
        }
        item { MonthHeader(state.month, onMonth, canGoForward = state.month < YearMonth.from(state.today)) }
        item { CalendarGrid(state, onSelect) }
        item { Legend() }
        item { HorizontalDivider() }
        item {
            Text(
                state.selected.format(dayFormat),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
        }
        val day = state.day
        when {
            state.selected.isAfter(state.today) -> item { Text(stringResource(R.string.history_future_day)) }
            day == null || day.entries.isEmpty() -> item { Text(stringResource(R.string.history_empty_day)) }
            else -> items(day.entries, key = { "${it.logId}-${it.medication?.id}-${it.plannedTime}" }) { HistoryRow(it) }
        }
    }
}

@Composable
private fun MonthHeader(
    month: YearMonth,
    onMonth: (YearMonth) -> Unit,
    canGoForward: Boolean,
) {
    val title = month.format(DateTimeFormatter.ofPattern("LLLL yyyy", currentLocale()))
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        IconButton(onClick = { onMonth(month.minusMonths(1)) }) {
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = stringResource(R.string.history_prev_month))
        }
        Text(
            title.replaceFirstChar { it.titlecase(currentLocale()) },
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        IconButton(onClick = { onMonth(month.plusMonths(1)) }, enabled = canGoForward) {
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = stringResource(R.string.history_next_month))
        }
    }
}

@Composable
private fun CalendarGrid(
    state: HistoryUiState,
    onSelect: (LocalDate) -> Unit,
) {
    val first = state.month.atDay(1)
    // Tydzień zaczyna się w poniedziałek, jak w polskim kalendarzu.
    val leading = first.dayOfWeek.value - 1
    val cells: List<LocalDate?> = List(leading) { null } + (1..state.month.lengthOfMonth()).map { state.month.atDay(it) }
    val rows = cells.chunked(7)
    val dateFormat = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(currentLocale())
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth().clearAndSetSemantics { }) {
            DayOfWeek.entries.forEach { d ->
                Text(
                    weekdayShort(d),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
        rows.forEach { week ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                (0 until 7).forEach { i ->
                    val date = week.getOrNull(i)
                    Box(Modifier.weight(1f).aspectRatio(1f)) {
                        if (date != null) {
                            val mark = state.marks[date] ?: DayMark.NONE
                            val description =
                                stringResource(R.string.history_day_cd, date.format(dateFormat), stringResource(markLabel(mark)))
                            DayCell(
                                date = date,
                                mark = mark,
                                selected = date == state.selected,
                                isToday = date == state.today,
                                description = description,
                                onClick = { onSelect(date) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(
    date: LocalDate,
    mark: DayMark,
    selected: Boolean,
    isToday: Boolean,
    description: String,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val background = if (selected) colors.primaryContainer else Color.Transparent
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .fillMaxSize()
                .background(background, MaterialTheme.shapes.small)
                .then(if (isToday) Modifier.border(1.dp, colors.primary, MaterialTheme.shapes.small) else Modifier)
                .selectable(selected = selected, onClick = onClick, role = Role.Button)
                .clearAndSetSemantics {
                    contentDescription = description
                    this.selected = selected
                },
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                date.dayOfMonth.toString(),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
            )
            MarkGlyph(mark)
        }
    }
}

/** Kształt znacznika różni się dla każdego stanu, żeby nie polegać tylko na kolorze. */
@Composable
private fun MarkGlyph(mark: DayMark) {
    val (glyph, color) = markStyle(mark)
    Text(glyph, color = color, style = MaterialTheme.typography.labelMedium)
}

@Composable
private fun markStyle(mark: DayMark): Pair<String, Color> {
    val c = MaterialTheme.colorScheme
    return when (mark) {
        DayMark.ALL_TAKEN -> "●" to c.primary
        DayMark.PARTIAL -> "◐" to c.tertiary
        DayMark.SKIPPED -> "○" to c.outline
        DayMark.MISSED -> "✕" to c.error
        DayMark.PENDING -> "·" to c.secondary
        DayMark.NONE -> " " to Color.Transparent
    }
}

private fun markLabel(mark: DayMark): Int =
    when (mark) {
        DayMark.ALL_TAKEN -> R.string.history_mark_all_taken
        DayMark.PARTIAL -> R.string.history_mark_partial
        DayMark.SKIPPED -> R.string.history_mark_skipped
        DayMark.MISSED -> R.string.history_mark_missed
        DayMark.PENDING -> R.string.history_mark_pending
        DayMark.NONE -> R.string.history_mark_none
    }

@Composable
private fun Legend() {
    val marks = listOf(DayMark.ALL_TAKEN, DayMark.PARTIAL, DayMark.SKIPPED, DayMark.MISSED)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        marks.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth()) {
                pair.forEach { mark ->
                    Row(Modifier.weight(1f).semantics(mergeDescendants = true) { }, verticalAlignment = Alignment.CenterVertically) {
                        MarkGlyph(mark)
                        Text(
                            stringResource(markLabel(mark)),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(start = 6.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryRow(entry: HistoryEntry) {
    val name = entry.medication?.name ?: stringResource(R.string.history_removed_medication)
    val unit = entry.medication?.unit.orEmpty()
    val time =
        when {
            entry.asNeeded -> stringResource(R.string.detail_history_as_needed)
            entry.plannedTime != null -> entry.plannedTime.formatted()
            else -> ""
        }
    val (statusRes, statusColor) =
        when (entry.status) {
            HistoryStatus.TAKEN -> R.string.status_taken to MaterialTheme.colorScheme.primary
            HistoryStatus.SKIPPED -> R.string.status_skipped to MaterialTheme.colorScheme.outline
            HistoryStatus.MISSED -> R.string.history_status_missed to MaterialTheme.colorScheme.error
            HistoryStatus.PENDING -> R.string.history_status_pending to MaterialTheme.colorScheme.secondary
        }
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).semantics(mergeDescendants = true) { },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .padding(end = 12.dp)
                .background(statusColor, CircleShape)
                .padding(5.dp),
        )
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge)
            Text(
                listOf(time, "${formatAmount(entry.amount)} $unit".trim()).filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(stringResource(statusRes), color = statusColor, style = MaterialTheme.typography.labelLarge)
            entry.actedAt?.let { at ->
                val local = at.atZone(java.time.ZoneId.systemDefault()).toLocalTime()
                Text(
                    stringResource(R.string.history_acted_at, local.format(TIME_FORMAT)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
