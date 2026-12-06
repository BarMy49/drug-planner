package pl.drugplanner.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.content.getSystemService
import dagger.hilt.android.qualifiers.ApplicationContext
import pl.drugplanner.data.repo.IntakeRepository
import pl.drugplanner.data.repo.ScheduleRepository
import pl.drugplanner.data.repo.SettingsRepository
import pl.drugplanner.data.repo.TimeProvider
import pl.drugplanner.domain.DoseCalculator
import pl.drugplanner.log.AppLog
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Utrzymuje dokładnie jeden alarm: najbliższy moment z [DoseCalculator.nextTriggerTime].
 * Stały requestCode sprawia, że każde ustawienie zastępuje poprzednie.
 */
@Singleton
class AlarmScheduler
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val intakes: IntakeRepository,
        private val schedules: ScheduleRepository,
        private val settings: SettingsRepository,
        private val time: TimeProvider,
    ) {
        private val alarmManager = context.getSystemService<AlarmManager>()!!

        suspend fun rescheduleAll(): Instant {
            val now = time.now()
            val zone = time.zone()
            val today = now.atZone(zone).toLocalDate()
            val input = intakes.loadInput(today.minusDays(1), today.plusDays(1))
            val calculator = DoseCalculator(settings.current().reminders)
            val stockCheck = schedules.getSlots().firstOrNull()?.time
            val trigger = calculator.nextTriggerTime(now, input, zone, stockCheck)
            set(trigger)
            return trigger
        }

        private fun set(trigger: Instant) {
            val pending = pendingIntent()
            val at = trigger.toEpochMilli()
            val exact = ReminderPermissions.exactAlarmsAllowed(context)
            AppLog.i(
                "Alarm",
                "Następny alarm: ${trigger.atZone(time.zone()).toLocalDateTime()} (${if (exact) "dokładny" else "okno 10 min"})",
            )
            if (exact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
            } else {
                // Bez zgody na dokładne alarmy: okno 10 minut (w aplikacji pokazujemy baner).
                alarmManager.setWindow(AlarmManager.RTC_WAKEUP, at, WINDOW_MILLIS, pending)
            }
        }

        private fun pendingIntent(): PendingIntent =
            PendingIntent.getBroadcast(
                context,
                REQUEST_CODE,
                Intent(context, AlarmReceiver::class.java).setAction(AlarmReceiver.ACTION_ALARM),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        private companion object {
            const val REQUEST_CODE = 1001
            const val WINDOW_MILLIS = 10 * 60 * 1000L
        }
    }
