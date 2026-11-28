package pl.drugplanner

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import pl.drugplanner.data.repo.DataChanges
import pl.drugplanner.di.ApplicationScope
import pl.drugplanner.reminders.NotificationChannels
import pl.drugplanner.reminders.ReminderEngine
import javax.inject.Inject

@HiltAndroidApp
class DrugPlannerApp : Application() {
    @Inject lateinit var engine: ReminderEngine

    @Inject lateinit var dataChanges: DataChanges

    @Inject @ApplicationScope
    lateinit var scope: CoroutineScope

    @OptIn(FlowPreview::class)
    override fun onCreate() {
        super.onCreate()
        NotificationChannels.create(this)
        scope.launch {
            // Po starcie: pokaż zaległe przypomnienia i ustaw alarm.
            engine.onAlarm()
        }
        scope.launch {
            dataChanges.changes.debounce(300).collect { engine.onDataChanged() }
        }
    }
}
