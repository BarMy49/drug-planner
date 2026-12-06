package pl.drugplanner

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import pl.drugplanner.data.catalog.CatalogSyncScheduler
import pl.drugplanner.data.repo.DataChanges
import pl.drugplanner.data.repo.SettingsRepository
import pl.drugplanner.di.ApplicationScope
import pl.drugplanner.log.AppLog
import pl.drugplanner.reminders.NotificationChannels
import pl.drugplanner.reminders.ReminderEngine
import javax.inject.Inject

@HiltAndroidApp
class DrugPlannerApp :
    Application(),
    Configuration.Provider {
    @Inject lateinit var workerFactory: HiltWorkerFactory

    @Inject lateinit var settings: SettingsRepository

    @Inject lateinit var catalogSync: CatalogSyncScheduler

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    @Inject lateinit var engine: ReminderEngine

    @Inject lateinit var dataChanges: DataChanges

    @Inject @ApplicationScope
    lateinit var scope: CoroutineScope

    @OptIn(FlowPreview::class)
    override fun onCreate() {
        AppLog.init(this)
        super.onCreate()
        NotificationChannels.create(this)
        scope.launch {
            // Po starcie: pokaż zaległe przypomnienia i ustaw alarm.
            engine.onAlarm()
        }
        scope.launch {
            dataChanges.changes.debounce(300).collect {
                AppLog.d("Data", "Zmiana danych: przeliczam przypomnienia")
                engine.onDataChanged()
            }
        }
        scope.launch {
            settings.settings
                .map { it.catalogWifiOnly }
                .distinctUntilChanged()
                .collect { catalogSync.schedulePeriodic(wifiOnly = it) }
        }
    }
}
