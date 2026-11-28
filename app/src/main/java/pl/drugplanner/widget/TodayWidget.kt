package pl.drugplanner.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.components.CircleIconButton
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import pl.drugplanner.MainActivity
import pl.drugplanner.R
import pl.drugplanner.di.AppEntryPoint
import pl.drugplanner.domain.Dose
import pl.drugplanner.domain.DoseCalculator
import pl.drugplanner.domain.DoseStatus
import pl.drugplanner.reminders.DataRefreshListener
import pl.drugplanner.reminders.DoseText
import pl.drugplanner.ui.common.formatted
import pl.drugplanner.ui.common.ticker
import java.time.LocalDate
import javax.inject.Inject

class TodayWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(SMALL, MEDIUM, LARGE))

    override suspend fun provideGlance(
        context: Context,
        id: GlanceId,
    ) {
        val entryPoint = AppEntryPoint.get(context)
        val flow = stateFlow(entryPoint)
        provideContent {
            val state by remember { flow }.collectAsState(initial = null)
            GlanceTheme {
                WidgetContent(state)
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun stateFlow(entryPoint: AppEntryPoint): Flow<WidgetState> {
        val time = entryPoint.timeProvider()
        val intakes = entryPoint.intakeRepository()
        val settings = entryPoint.settingsRepository()
        val clock = ticker(periodMillis = 60_000) { time.now() }
        return clock
            .map { it.atZone(time.zone()).toLocalDate() }
            .distinctUntilChanged()
            .flatMapLatest { date: LocalDate ->
                combine(intakes.observeInput(date, date.plusDays(1)), settings.settings, clock) { input, s, now ->
                    WidgetModel.build(input, now, time.zone(), DoseCalculator(s.reminders))
                }
            }
    }

    companion object {
        val SMALL = DpSize(110.dp, 48.dp)
        val MEDIUM = DpSize(200.dp, 110.dp)
        val LARGE = DpSize(250.dp, 220.dp)
    }
}

class TodayWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TodayWidget()
}

/** ✓ na widgecie: zapis przez repozytorium, potem odświeżenie powiadomień, widgetu i alarmu. */
class MarkTakenAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val scheduleId = parameters[SCHEDULE_ID] ?: return
        val date = parameters[DATE]?.let(LocalDate::parse) ?: return
        val entryPoint = AppEntryPoint.get(context)
        entryPoint.intakeRepository().markTaken(scheduleId, date)
        entryPoint.reminderEngine().onDataChanged()
    }

    companion object {
        val SCHEDULE_ID = ActionParameters.Key<Long>("scheduleId")
        val DATE = ActionParameters.Key<String>("date")
    }
}

/** Odświeża wszystkie instancje widgetu po zmianie danych, alarmie, o północy i po zmianie czasu lub strefy. */
class WidgetRefresher
    @Inject
    constructor(
        @dagger.hilt.android.qualifiers.ApplicationContext private val context: Context,
    ) : DataRefreshListener {
        override suspend fun onDataRefresh() {
            runCatching { TodayWidget().updateAll(context) }
        }
    }

@Composable
private fun WidgetContent(state: WidgetState?) {
    val context = LocalContext.current
    val size = LocalSize.current
    Column(
        modifier =
            GlanceModifier
                .fillMaxSize()
                .background(GlanceTheme.colors.widgetBackground)
                .cornerRadius(16.dp)
                .padding(12.dp)
                .clickable(actionStartActivity<MainActivity>()),
    ) {
        when {
            state == null -> Text(context.getString(R.string.widget_loading), style = bodyStyle())
            state.allDone -> AllDone(state)
            size.height < TodayWidget.MEDIUM.height || size.width < TodayWidget.MEDIUM.width -> SmallContent(state)
            else -> ListContent(state)
        }
    }
}

@Composable
private fun AllDone(state: WidgetState) {
    val context = LocalContext.current
    Text(
        context.getString(if (state.hadDosesToday) R.string.widget_all_done else R.string.widget_nothing_today),
        style = TextStyle(color = GlanceTheme.colors.primary, fontWeight = FontWeight.Bold, fontSize = 16.sp),
    )
    state.tomorrowFirst?.let {
        Text(context.getString(R.string.widget_tomorrow_first, it.formatted()), style = bodyStyle())
    }
}

/** Mały rozmiar: najbliższa pora i liczba dawek, np. „Wieczór 19:00 · 2 leki”. */
@Composable
private fun SmallContent(state: WidgetState) {
    val context = LocalContext.current
    val next = state.next ?: return
    val count = context.resources.getQuantityString(R.plurals.widget_meds, next.doses.size, next.doses.size)
    val label = listOfNotNull(next.label, next.time.formatted()).joinToString(" ")
    Text(
        "$label · $count",
        style =
            TextStyle(
                color = if (next.hasOverdue) GlanceTheme.colors.error else GlanceTheme.colors.onSurface,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
            ),
        maxLines = 2,
    )
}

@Composable
private fun ListContent(state: WidgetState) {
    val context = LocalContext.current
    Text(
        context.getString(R.string.widget_title),
        style = TextStyle(color = GlanceTheme.colors.primary, fontWeight = FontWeight.Bold, fontSize = 14.sp),
    )
    Spacer(GlanceModifier.height(4.dp))
    LazyColumn(GlanceModifier.fillMaxWidth()) {
        state.groups.forEach { group ->
            item(itemId = group.time.toSecondOfDay().toLong() * -1 - (group.label?.hashCode() ?: 0)) {
                Text(
                    listOfNotNull(group.label, group.time.formatted()).joinToString(" · "),
                    style =
                        TextStyle(
                            color = if (group.hasOverdue) GlanceTheme.colors.error else GlanceTheme.colors.secondary,
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.sp,
                        ),
                    modifier = GlanceModifier.padding(top = 6.dp, bottom = 2.dp),
                )
            }
            items(group.doses, itemId = { it.schedule.id * 100_000 + it.plannedDate.toEpochDay() % 100_000 }) { dose ->
                DoseRow(dose)
            }
        }
    }
}

@Composable
private fun DoseRow(dose: Dose) {
    val context = LocalContext.current
    val overdue = dose.status == DoseStatus.OVERDUE
    val color = if (overdue) GlanceTheme.colors.error else GlanceTheme.colors.onSurface
    val details =
        listOfNotNull(
            DoseText.amount(context, dose),
            DoseText.mealNote(context, dose.schedule.mealRelation, dose.schedule.mealOffsetMinutes),
            if (dose.status == DoseStatus.SNOOZED) context.getString(R.string.status_snoozed) else null,
            if (overdue) context.getString(R.string.status_overdue) else null,
        ).joinToString(" · ")
    Row(GlanceModifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(GlanceModifier.defaultWeight()) {
            Text(DoseText.title(dose), style = TextStyle(color = color, fontWeight = FontWeight.Medium, fontSize = 14.sp), maxLines = 1)
            Text(details, style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp), maxLines = 1)
        }
        Spacer(GlanceModifier.width(8.dp))
        CircleIconButton(
            imageProvider = ImageProvider(R.drawable.ic_check),
            contentDescription = context.getString(R.string.widget_mark_taken_cd, dose.medication.name),
            onClick =
                actionRunCallback<MarkTakenAction>(
                    actionParametersOf(
                        MarkTakenAction.SCHEDULE_ID to dose.schedule.id,
                        MarkTakenAction.DATE to dose.plannedDate.toString(),
                    ),
                ),
            modifier = GlanceModifier.size(48.dp),
            backgroundColor = if (overdue) GlanceTheme.colors.errorContainer else GlanceTheme.colors.primaryContainer,
            contentColor = if (overdue) GlanceTheme.colors.onErrorContainer else GlanceTheme.colors.onPrimaryContainer,
        )
    }
}

@Composable
private fun bodyStyle() = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 13.sp)
