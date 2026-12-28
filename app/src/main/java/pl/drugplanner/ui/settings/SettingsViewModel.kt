package pl.drugplanner.ui.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import pl.drugplanner.R
import pl.drugplanner.backup.BackupFormatException
import pl.drugplanner.backup.BackupPreview
import pl.drugplanner.backup.BackupRepository
import pl.drugplanner.backup.ImportMode
import pl.drugplanner.data.catalog.CatalogRepository
import pl.drugplanner.data.catalog.CatalogSyncScheduler
import pl.drugplanner.data.catalog.CatalogSyncStatus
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
        private val backups: BackupRepository,
    ) : ViewModel() {
        /** Stan eksportu i importu kopii zapasowej. */
        sealed interface BackupState {
            data object Idle : BackupState

            data object Working : BackupState

            data class Preview(
                val preview: BackupPreview,
            ) : BackupState

            data class Done(
                val messageRes: Int,
            ) : BackupState
        }

        private val _backupState = MutableStateFlow<BackupState>(BackupState.Idle)
        val backupState: StateFlow<BackupState> = _backupState.asStateFlow()

        fun exportBackup(uri: Uri) =
            runBackup {
                backups.exportTo(uri)
                BackupState.Done(R.string.backup_export_done)
            }

        fun previewBackup(uri: Uri) = runBackup { BackupState.Preview(backups.preview(uri)) }

        fun importBackup(mode: ImportMode) {
            val current = _backupState.value as? BackupState.Preview ?: return
            runBackup {
                backups.import(current.preview.backup, mode)
                BackupState.Done(R.string.backup_import_done)
            }
        }

        fun dismissBackup() {
            _backupState.value = BackupState.Idle
        }

        private fun runBackup(block: suspend () -> BackupState) {
            _backupState.value = BackupState.Working
            viewModelScope.launch {
                _backupState.value =
                    try {
                        block()
                    } catch (e: BackupFormatException) {
                        BackupState.Done(R.string.backup_error_format)
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        // Brak dostępu do pliku, pełny dysk, uszkodzony JSON itp.
                        BackupState.Done(R.string.backup_error_io)
                    }
            }
        }

        data class CatalogInfo(
            val version: Long,
            val productCount: Int,
            val sync: CatalogSyncStatus,
        )

        val catalogInfo: StateFlow<CatalogInfo?> =
            combine(
                // Liczba produktów zmienia się tylko z wersją; postęp przychodzi często i nie powinien pytać bazy.
                settingsRepository.catalogVersionFlow.map { it to catalog.productCount() },
                catalogSync.observeSyncNow(),
            ) { (version, productCount), sync ->
                CatalogInfo(version, productCount, sync)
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
