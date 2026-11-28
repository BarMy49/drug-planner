package pl.drugplanner.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import pl.drugplanner.data.repo.ScheduleRepository
import pl.drugplanner.domain.TimeSlot
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel
    @Inject
    constructor(
        private val schedules: ScheduleRepository,
    ) : ViewModel() {
        val slots: StateFlow<List<TimeSlot>> =
            schedules.observeSlots().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

        fun saveSlot(slot: TimeSlot) =
            viewModelScope.launch {
                val order = if (slot.id == 0L) (slots.value.maxOfOrNull { it.sortOrder } ?: -1) + 1 else slot.sortOrder
                schedules.saveSlot(slot.copy(label = slot.label.trim(), sortOrder = order))
            }
    }
