package pl.drugplanner.ui.medications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import pl.drugplanner.data.repo.MedicationRepository
import pl.drugplanner.data.repo.ScheduleRepository
import pl.drugplanner.data.repo.TimeProvider
import pl.drugplanner.domain.Medication
import pl.drugplanner.domain.SupplyCalculator
import pl.drugplanner.domain.SupplyForecast
import javax.inject.Inject

data class MedicationListItem(
    val medication: Medication,
    val forecast: SupplyForecast,
)

data class MedicationsUiState(
    val items: List<MedicationListItem> = emptyList(),
    val showArchived: Boolean = false,
    val archivedCount: Int = 0,
    val loading: Boolean = true,
)

@HiltViewModel
class MedicationsViewModel
    @Inject
    constructor(
        medications: MedicationRepository,
        schedules: ScheduleRepository,
        time: TimeProvider,
    ) : ViewModel() {
        private val showArchived = MutableStateFlow(false)

        val state: StateFlow<MedicationsUiState> =
            combine(medications.observeAll(), schedules.observeAll(), showArchived) { meds, allSchedules, archived ->
                val today = time.today()
                MedicationsUiState(
                    items =
                        meds
                            .filter { it.isArchived == archived }
                            .map { MedicationListItem(it, SupplyCalculator.forecast(it, allSchedules, today)) },
                    showArchived = archived,
                    archivedCount = meds.count { it.isArchived },
                    loading = false,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MedicationsUiState())

        fun setShowArchived(value: Boolean) {
            showArchived.value = value
        }
    }
