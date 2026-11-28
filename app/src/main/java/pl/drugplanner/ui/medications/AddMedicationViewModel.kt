package pl.drugplanner.ui.medications

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pl.drugplanner.data.catalog.CatalogHit
import pl.drugplanner.data.catalog.CatalogRepository
import pl.drugplanner.data.repo.MedicationRepository
import pl.drugplanner.data.repo.ScheduleRepository
import pl.drugplanner.data.repo.TimeProvider
import pl.drugplanner.domain.MedicationForm
import pl.drugplanner.domain.TimeSlot
import pl.drugplanner.ui.common.Amounts
import pl.drugplanner.ui.common.defaultUnitRes
import javax.inject.Inject

enum class WizardStep { SOURCE, DETAILS, SCHEDULES, STOCK }

data class AddMedicationUiState(
    val step: WizardStep = WizardStep.SOURCE,
    val query: String = "",
    val suggestions: List<CatalogHit> = emptyList(),
    /** Komunikat po skanie: kod nie został znaleziony w katalogu. */
    val notFoundEan: String? = null,
    val draft: MedicationDraft = MedicationDraft(),
    val schedules: List<ScheduleDraft> = emptyList(),
    val saving: Boolean = false,
    val savedId: Long? = null,
)

@HiltViewModel
class AddMedicationViewModel
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val medications: MedicationRepository,
        scheduleRepository: ScheduleRepository,
        private val catalog: CatalogRepository,
        private val time: TimeProvider,
    ) : ViewModel() {
        private val _state = MutableStateFlow(AddMedicationUiState())
        val state: StateFlow<AddMedicationUiState> = _state.asStateFlow()
        private var searchJob: Job? = null

        private fun unitFor(form: MedicationForm) = context.getString(defaultUnitRes(form))

        fun onQueryChange(query: String) {
            _state.update { it.copy(query = query) }
            searchJob?.cancel()
            searchJob =
                viewModelScope.launch {
                    delay(SEARCH_DEBOUNCE_MS)
                    val hits = catalog.search(query)
                    _state.update { if (it.query == query) it.copy(suggestions = hits) else it }
                }
        }

        fun pick(hit: CatalogHit) =
            viewModelScope.launch {
                val match = catalog.product(hit.id) ?: return@launch
                _state.update {
                    it.copy(
                        draft = CatalogPrefill.apply(it.draft, match, ::unitFor, context.resources.configuration.locales[0]),
                        step = WizardStep.DETAILS,
                        notFoundEan = null,
                    )
                }
            }

        /** Kod z aparatu: znaleziony wypełnia formularz, nieznany zostaje zapisany przy ręcznym formularzu. */
        fun onScanned(ean: String) =
            viewModelScope.launch {
                val match = catalog.byEan(ean)
                _state.update {
                    if (match != null) {
                        it.copy(
                            draft = CatalogPrefill.apply(it.draft, match, ::unitFor, context.resources.configuration.locales[0]),
                            step = WizardStep.DETAILS,
                            notFoundEan = null,
                        )
                    } else {
                        it.copy(draft = it.draft.copy(catalogEan = ean), step = WizardStep.DETAILS, notFoundEan = ean)
                    }
                }
            }

        fun manual() = _state.update { it.copy(step = WizardStep.DETAILS, notFoundEan = null) }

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
                    WizardStep.SOURCE -> it.copy(step = WizardStep.DETAILS)
                    WizardStep.DETAILS -> if (it.draft.isDetailsValid) it.copy(step = WizardStep.SCHEDULES) else it
                    WizardStep.SCHEDULES -> it.copy(step = WizardStep.STOCK)
                    WizardStep.STOCK -> it
                }
            }

        /** Zwraca false, gdy kreator jest na pierwszym kroku (wtedy ekran się zamyka). */
        fun back(): Boolean {
            val step = _state.value.step
            if (step == WizardStep.SOURCE) return false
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

private const val SEARCH_DEBOUNCE_MS = 200L
