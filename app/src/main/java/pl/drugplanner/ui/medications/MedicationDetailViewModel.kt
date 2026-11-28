package pl.drugplanner.ui.medications

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import pl.drugplanner.data.catalog.CatalogRepository
import pl.drugplanner.data.repo.IntakeRepository
import pl.drugplanner.data.repo.MedicationRepository
import pl.drugplanner.data.repo.ScheduleRepository
import pl.drugplanner.data.repo.TimeProvider
import pl.drugplanner.domain.IntakeLog
import pl.drugplanner.domain.Medication
import pl.drugplanner.domain.Schedule
import pl.drugplanner.domain.StockMovement
import pl.drugplanner.domain.SupplyCalculator
import pl.drugplanner.domain.SupplyForecast
import pl.drugplanner.domain.TimeSlot
import pl.drugplanner.ui.navigation.MedicationDetailRoute
import javax.inject.Inject

data class MedicationDetailUiState(
    val medication: Medication? = null,
    val schedules: List<Schedule> = emptyList(),
    val slots: List<TimeSlot> = emptyList(),
    val forecast: SupplyForecast? = null,
    val history: List<IntakeLog> = emptyList(),
    val movements: List<StockMovement> = emptyList(),
    val loading: Boolean = true,
)

@HiltViewModel
class MedicationDetailViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val medications: MedicationRepository,
        private val schedules: ScheduleRepository,
        intakes: IntakeRepository,
        private val time: TimeProvider,
        private val catalog: CatalogRepository,
    ) : ViewModel() {
        /** Wynik skanu opakowania: proponowana ilość do dodania (null, gdy kodu nie ma w katalogu). */
        data class PackScan(
            val ean: String,
            val amount: Double?,
            val productName: String?,
        )

        private val _packScan = MutableStateFlow<PackScan?>(null)
        val packScan: StateFlow<PackScan?> = _packScan

        fun onPackScanned(ean: String) =
            viewModelScope.launch {
                val match = catalog.byEan(ean)
                _packScan.value = PackScan(ean, match?.pack?.packSize, match?.product?.name)
            }

        fun dismissPackScan() {
            _packScan.value = null
        }

        val medicationId: Long = savedStateHandle.toRoute<MedicationDetailRoute>().id

        val state: StateFlow<MedicationDetailUiState> =
            combine(
                medications.observe(medicationId),
                medications.observeSchedules(medicationId),
                schedules.observeSlots(),
                intakes.observeLogsForMedication(medicationId),
                medications.observeMovements(medicationId),
            ) { med, scheduleList, slots, logs, movements ->
                MedicationDetailUiState(
                    medication = med,
                    schedules = scheduleList,
                    slots = slots,
                    forecast = med?.let { SupplyCalculator.forecast(it, scheduleList, time.today()) },
                    history = logs.take(HISTORY_LIMIT),
                    movements = movements.take(HISTORY_LIMIT),
                    loading = false,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MedicationDetailUiState())

        fun newScheduleDraft() = ScheduleDraft(startDate = time.today())

        fun saveSchedule(draft: ScheduleDraft) =
            viewModelScope.launch {
                val schedule = draft.toSchedule(medicationId) ?: return@launch
                if (schedule.id == 0L) schedules.add(schedule) else schedules.update(schedule)
            }

        fun deleteSchedule(id: Long) = viewModelScope.launch { schedules.delete(id) }

        fun updateDetails(draft: MedicationDraft) =
            viewModelScope.launch {
                val current = state.value.medication ?: return@launch
                medications.updateDetails(
                    draft.toMedication(
                        id = current.id,
                        createdAt = current.createdAt,
                        stock = current.stockQuantity,
                        archived = current.isArchived,
                    ),
                )
            }

        fun refill(amount: Double) = viewModelScope.launch { medications.refill(medicationId, amount) }

        fun correct(target: Double) = viewModelScope.launch { medications.correctStock(medicationId, target) }

        fun setArchived(archived: Boolean) = viewModelScope.launch { medications.setArchived(medicationId, archived) }

        fun delete(onDone: () -> Unit) =
            viewModelScope.launch {
                medications.delete(medicationId)
                onDone()
            }

        private companion object {
            const val HISTORY_LIMIT = 30
        }
    }
