package pl.drugplanner.ui.medications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pl.drugplanner.data.repo.MedicationRepository
import pl.drugplanner.data.repo.ScheduleRepository
import pl.drugplanner.data.repo.TimeProvider
import pl.drugplanner.domain.TimeSlot
import pl.drugplanner.ui.common.Amounts
import javax.inject.Inject

enum class WizardStep { DETAILS, SCHEDULES, STOCK }

data class AddMedicationUiState(
    val step: WizardStep = WizardStep.DETAILS,
    val draft: MedicationDraft = MedicationDraft(),
    val schedules: List<ScheduleDraft> = emptyList(),
    val saving: Boolean = false,
    val savedId: Long? = null,
)

@HiltViewModel
class AddMedicationViewModel
    @Inject
    constructor(
        private val medications: MedicationRepository,
        scheduleRepository: ScheduleRepository,
        private val time: TimeProvider,
    ) : ViewModel() {
        private val _state = MutableStateFlow(AddMedicationUiState())
        val state: StateFlow<AddMedicationUiState> = _state.asStateFlow()

        val slots: StateFlow<List<TimeSlot>> =
            scheduleRepository.observeSlots().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

        fun newScheduleDraft() = ScheduleDraft(startDate = time.today())

        fun initUnit(defaultUnit: String) =
            _state.update { if (it.draft.unit.isEmpty()) it.copy(draft = it.draft.copy(unit = defaultUnit)) else it }

        fun updateDraft(draft: MedicationDraft) = _state.update { it.copy(draft = draft) }

        fun upsertSchedule(
            index: Int?,
            draft: ScheduleDraft,
        ) = _state.update {
            val list = it.schedules.toMutableList()
            if (index == null) list += draft else list[index] = draft
            it.copy(schedules = list)
        }

        fun removeSchedule(index: Int) = _state.update { it.copy(schedules = it.schedules.filterIndexed { i, _ -> i != index }) }

        fun next() =
            _state.update {
                when (it.step) {
                    WizardStep.DETAILS -> if (it.draft.isDetailsValid) it.copy(step = WizardStep.SCHEDULES) else it
                    WizardStep.SCHEDULES -> it.copy(step = WizardStep.STOCK)
                    WizardStep.STOCK -> it
                }
            }

        /** Zwraca false, gdy kreator jest na pierwszym kroku (wtedy ekran się zamyka). */
        fun back(): Boolean {
            val step = _state.value.step
            if (step == WizardStep.DETAILS) return false
            _state.update { it.copy(step = WizardStep.entries[step.ordinal - 1]) }
            return true
        }

        val initialStock: Double?
            get() =
                _state.value.draft.initialStockText
                    .let { if (it.isBlank()) 0.0 else Amounts.parse(it) }
                    ?.takeIf { it >= 0 }

        fun save() {
            val s = _state.value
            if (s.saving || !s.draft.isDetailsValid) return
            val stock = if (s.draft.trackStock) initialStock ?: return else 0.0
            _state.update { it.copy(saving = true) }
            viewModelScope.launch {
                val schedules = s.schedules.mapNotNull { it.toSchedule(medicationId = 0) }
                val id = medications.add(s.draft.toMedication(), schedules, stock)
                _state.update { it.copy(saving = false, savedId = id) }
            }
        }
    }
