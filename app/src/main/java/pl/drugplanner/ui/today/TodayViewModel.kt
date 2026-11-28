package pl.drugplanner.ui.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import pl.drugplanner.data.repo.IntakeRepository
import pl.drugplanner.data.repo.TimeProvider
import pl.drugplanner.domain.Dose
import pl.drugplanner.domain.DoseCalculator
import pl.drugplanner.domain.IntakeLog
import pl.drugplanner.domain.Medication
import pl.drugplanner.domain.RecurrenceType
import pl.drugplanner.domain.SupplyCalculator
import pl.drugplanner.ui.common.ticker
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject

data class DoseGroup(
    /** Etykieta pory dnia albo null dla dawek o konkretnej godzinie. */
    val label: String?,
    val time: LocalTime,
    val doses: List<Dose>,
)

data class AsNeededEntry(
    val log: IntakeLog,
    val medication: Medication,
)

data class TodayUiState(
    val date: LocalDate,
    val groups: List<DoseGroup> = emptyList(),
    val asNeededToday: List<AsNeededEntry> = emptyList(),
    val asNeededOptions: List<AsNeededOption> = emptyList(),
    val lowStock: List<Medication> = emptyList(),
    val loading: Boolean = true,
)

data class AsNeededOption(
    val medication: Medication,
    val defaultAmount: Double,
)

sealed interface TodayEvent {
    data class Recorded(
        val logId: Long,
        val taken: Boolean,
        val medicationName: String,
    ) : TodayEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TodayViewModel
    @Inject
    constructor(
        private val intakes: IntakeRepository,
        private val time: TimeProvider,
    ) : ViewModel() {
        private val calculator = DoseCalculator()
        private val _events = MutableSharedFlow<TodayEvent>(extraBufferCapacity = 4)
        val events: SharedFlow<TodayEvent> = _events

        private val clock = ticker { time.now() }

        val state: StateFlow<TodayUiState> =
            clock
                .map { it.atZone(time.zone()).toLocalDate() }
                .distinctUntilChanged()
                .flatMapLatest { date ->
                    combine(intakes.observeInput(date, date), clock) { input, now ->
                        build(date, input, now)
                    }
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayUiState(date = time.today()))

        private fun build(
            date: LocalDate,
            input: DoseCalculator.Input,
            now: java.time.Instant,
        ): TodayUiState {
            val zone = time.zone()
            val doses = calculator.dosesFor(date, input, now, zone)
            val groups =
                doses
                    .groupBy { it.slot?.id?.let { id -> "slot-$id" } ?: "time-${it.plannedTime}" }
                    .values
                    .map { list -> DoseGroup(list.first().slot?.label, list.first().plannedTime, list) }
                    .sortedBy { group -> group.doses.minOf { it.effectiveInstant } }
            val medsById = input.medications.associateBy { it.id }
            val asNeeded =
                input.logs
                    .filter { it.scheduleId == null && it.plannedDate == null && it.actedAt.atZone(zone).toLocalDate() == date }
                    .sortedByDescending { it.actedAt }
                    .mapNotNull { log -> medsById[log.medicationId]?.let { AsNeededEntry(log, it) } }
            val active = input.medications.filterNot { it.isArchived }
            val options =
                active.map { med ->
                    val asNeededSchedule =
                        input.schedules.firstOrNull { it.medicationId == med.id && it.recurrenceType == RecurrenceType.AS_NEEDED }
                    AsNeededOption(med, asNeededSchedule?.doseAmount ?: 1.0)
                }
            val lowStock = active.filter { SupplyCalculator.forecast(it, input.schedules, date).isLow }
            return TodayUiState(date, groups, asNeeded, options, lowStock, loading = false)
        }

        fun take(dose: Dose) =
            viewModelScope.launch {
                val id = intakes.markTaken(dose)
                _events.tryEmit(TodayEvent.Recorded(id, taken = true, medicationName = dose.medication.name))
            }

        fun skip(dose: Dose) =
            viewModelScope.launch {
                val id = intakes.markSkipped(dose)
                _events.tryEmit(TodayEvent.Recorded(id, taken = false, medicationName = dose.medication.name))
            }

        fun undo(logId: Long) = viewModelScope.launch { intakes.undo(logId) }

        fun logAsNeeded(
            medicationId: Long,
            amount: Double,
        ) = viewModelScope.launch {
            val id = intakes.logAsNeeded(medicationId, amount)
            val name =
                state.value.asNeededOptions
                    .firstOrNull { it.medication.id == medicationId }
                    ?.medication
                    ?.name
                    .orEmpty()
            _events.tryEmit(TodayEvent.Recorded(id, taken = true, medicationName = name))
        }
    }
