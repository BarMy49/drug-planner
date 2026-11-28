package pl.drugplanner.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import pl.drugplanner.data.catalog.CatalogRepository
import pl.drugplanner.data.catalog.CatalogSyncScheduler
import pl.drugplanner.data.catalog.CatalogSyncState
import pl.drugplanner.data.repo.AppSettings
import pl.drugplanner.data.repo.ScheduleRepository
import pl.drugplanner.data.repo.SettingsRepository
import pl.drugplanner.domain.ReminderSettings
import pl.drugplanner.domain.TimeSlot
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel
    @Inject
    constructor(
        private val schedules: ScheduleRepository,
        private val settingsRepository: SettingsRepository,
        private val catalog: CatalogRepository,
        private val catalogSync: CatalogSyncScheduler,
    ) : ViewModel() {
        data class CatalogInfo(
            val version: Long,
            val productCount: Int,
            val sync: CatalogSyncState,
        )

        val catalogInfo: StateFlow<CatalogInfo?> =
            combine(settingsRepository.catalogVersionFlow, catalogSync.observeSyncNow()) { version, sync ->
                CatalogInfo(version, catalog.productCount(), sync)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

        fun syncCatalogNow() = catalogSync.syncNow()

        fun setCatalogWifiOnly(value: Boolean) = viewModelScope.launch { settingsRepository.setCatalogWifiOnly(value) }

        val settings: StateFlow<AppSettings?> =
            settingsRepository.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

        fun setReminders(value: ReminderSettings) = viewModelScope.launch { settingsRepository.setReminders(value) }

        fun setHideNames(value: Boolean) = viewModelScope.launch { settingsRepository.setHideNamesOnLockScreen(value) }

        fun finishOnboarding() = viewModelScope.launch { settingsRepository.setOnboardingDone(true) }

        val slots: StateFlow<List<TimeSlot>> =
            schedules.observeSlots().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

        fun saveSlot(slot: TimeSlot) =
            viewModelScope.launch {
                val order = if (slot.id == 0L) (slots.value.maxOfOrNull { it.sortOrder } ?: -1) + 1 else slot.sortOrder
                schedules.saveSlot(slot.copy(label = slot.label.trim(), sortOrder = order))
            }
    }
