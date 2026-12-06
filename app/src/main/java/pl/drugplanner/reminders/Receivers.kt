package pl.drugplanner.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import pl.drugplanner.data.repo.IntakeRepository
import pl.drugplanner.di.ApplicationScope
import pl.drugplanner.log.AppLog
import java.time.Duration
import javax.inject.Inject

/** Uruchamia [block] poza wątkiem głównym i utrzymuje receiver przy życiu do końca (goAsync). */
private fun BroadcastReceiver.runAsync(
    scope: CoroutineScope,
    block: suspend () -> Unit,
) {
    val pending = goAsync()
    scope.launch {
        try {
            block()
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            AppLog.e("Receiver", "Błąd w ${this@runAsync.javaClass.simpleName}", e)
            throw e
        } finally {
            pending.finish()
        }
    }
}

@AndroidEntryPoint
class AlarmReceiver : BroadcastReceiver() {
    @Inject lateinit var engine: ReminderEngine

    @Inject @ApplicationScope
    lateinit var scope: CoroutineScope

    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        AppLog.i("Alarm", "Odebrano alarm: ${intent.action}")
        if (intent.action != ACTION_ALARM) return
        runAsync(scope) { engine.onAlarm() }
    }

    companion object {
        const val ACTION_ALARM = "pl.drugplanner.action.ALARM"
    }
}

/** Restart, zmiana czasu lub strefy, aktualizacja aplikacji, zmiana zgody na dokładne alarmy. */
@AndroidEntryPoint
class SystemEventsReceiver : BroadcastReceiver() {
    @Inject lateinit var engine: ReminderEngine

    @Inject @ApplicationScope
    lateinit var scope: CoroutineScope

    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        AppLog.i("System", "Zdarzenie systemowe: ${intent.action}")
        if (intent.action !in HANDLED) return
        runAsync(scope) { engine.onAlarm() }
    }

    private companion object {
        val HANDLED =
            setOf(
                Intent.ACTION_BOOT_COMPLETED,
                Intent.ACTION_TIME_CHANGED,
                Intent.ACTION_TIMEZONE_CHANGED,
                Intent.ACTION_MY_PACKAGE_REPLACED,
                // Stała z API 31 jest wkompilowywana jako tekst, więc działa też na starszych systemach.
                "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
            )
    }
}

@AndroidEntryPoint
class NotificationActionReceiver : BroadcastReceiver() {
    @Inject lateinit var intakes: IntakeRepository

    @Inject lateinit var engine: ReminderEngine

    @Inject lateinit var publisher: NotificationPublisher

    @Inject @ApplicationScope
    lateinit var scope: CoroutineScope

    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val keys = NotificationPublisher.keysOf(intent)
        val notificationId = intent.getIntExtra(NotificationPublisher.EXTRA_NOTIFICATION_ID, 0)
        AppLog.i("Notification", "Akcja z powiadomienia ${intent.action?.substringAfterLast('.')}: " + keys.joinToString())
        runAsync(scope) {
            keys.forEach { key ->
                when (intent.action) {
                    ACTION_TAKE -> intakes.markTaken(key.scheduleId, key.plannedDate)
                    ACTION_SKIP -> intakes.markSkipped(key.scheduleId, key.plannedDate)
                    ACTION_SNOOZE -> intakes.snooze(key.scheduleId, key.plannedDate, SNOOZE)
                }
            }
            publisher.cancelDoses(notificationId)
            engine.onDataChanged()
        }
    }

    companion object {
        const val ACTION_TAKE = "pl.drugplanner.action.TAKE"
        const val ACTION_SKIP = "pl.drugplanner.action.SKIP"
        const val ACTION_SNOOZE = "pl.drugplanner.action.SNOOZE"
        val SNOOZE: Duration = Duration.ofMinutes(15)
    }
}
