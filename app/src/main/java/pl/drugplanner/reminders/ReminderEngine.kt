package pl.drugplanner.reminders

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import pl.drugplanner.data.repo.IntakeRepository
import pl.drugplanner.data.repo.ScheduleRepository
import pl.drugplanner.data.repo.SettingsRepository
import pl.drugplanner.data.repo.TimeProvider
import pl.drugplanner.domain.DoseCalculator
import pl.drugplanner.domain.DoseStatus
import pl.drugplanner.domain.SupplyCalculator
import pl.drugplanner.log.AppLog
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Jedno miejsce, które po alarmie, zdarzeniu systemowym albo zmianie danych publikuje
 * powiadomienia, odświeża widget i planuje następny alarm.
 */
@Singleton
class ReminderEngine
    @Inject
    constructor(
        private val intakes: IntakeRepository,
        private val schedules: ScheduleRepository,
        private val settings: SettingsRepository,
        private val time: TimeProvider,
        private val publisher: NotificationPublisher,
        private val scheduler: AlarmScheduler,
        private val listeners: Set<@JvmSuppressWildcards DataRefreshListener>,
    ) {
        private val mutex = Mutex()

        /** Po alarmie lub zdarzeniu systemowym: pokaż należne przypomnienia, sprawdź zapas, zaplanuj kolejny alarm. */
        suspend fun onAlarm() =
            mutex.withLock {
                val now = time.now()
                val zone = time.zone()
                val today = now.atZone(zone).toLocalDate()
                val appSettings = settings.current()
                val calculator = DoseCalculator(appSettings.reminders)
                val input = intakes.loadInput(today.minusDays(1), today.plusDays(1))

                val lastProcessed = settings.lastProcessedAt()
                val due = calculator.dosesToNotify(now, input, zone, lastProcessed)
                AppLog.i("Engine", "onAlarm: teraz=${now.atZone(zone).toLocalDateTime()} ostatnio=$lastProcessed należne=${due.size}")
                if (due.isNotEmpty()) {
                    val all = listOf(today.minusDays(1), today, today.plusDays(1)).flatMap { calculator.dosesFor(it, input, now, zone) }
                    due
                        .map { it.effectiveTime }
                        .distinct()
                        .forEach { timePoint ->
                            val group = all.filter { it.effectiveTime == timePoint && !it.isConfirmed && it.status != DoseStatus.SNOOZED }
                            AppLog.i(
                                "Engine",
                                "Przypomnienie $timePoint: " +
                                    group.joinToString { "${it.medication.name} (id=${it.schedule.id}, ${it.status})" },
                            )
                            publisher.postDoses(group, appSettings.hideNamesOnLockScreen)
                        }
                }
                settings.setLastProcessedAt(now)

                checkLowStock(input, now, zone)
                intakes.deleteSnoozesBefore(today.minusDays(1))
                refreshLocked()
            }

        /** Po zmianie danych: usuń nieaktualne powiadomienia, odśwież widget, przelicz alarm. */
        suspend fun onDataChanged() = mutex.withLock { refreshLocked() }

        private suspend fun refreshLocked() {
            val now = time.now()
            val zone = time.zone()
            val today = now.atZone(zone).toLocalDate()
            val calculator = DoseCalculator(settings.current().reminders)
            val input = intakes.loadInput(today.minusDays(1), today.plusDays(1))
            val doses = listOf(today.minusDays(1), today, today.plusDays(1)).flatMap { calculator.dosesFor(it, input, now, zone) }
            publisher.dismissResolved(doses.associateBy { it.key })
            listeners.forEach { it.onDataRefresh() }
            scheduler.rescheduleAll()
        }

        private suspend fun checkLowStock(
            input: DoseCalculator.Input,
            now: java.time.Instant,
            zone: java.time.ZoneId,
        ) {
            val today = now.atZone(zone).toLocalDate()
            val checkTime = schedules.getSlots().firstOrNull()?.time ?: return
            if (now.atZone(zone).toLocalTime().isBefore(checkTime)) return
            input.medications
                .filter { it.trackStock && !it.isArchived }
                .forEach { med ->
                    val forecast = SupplyCalculator.forecast(med, input.schedules, today)
                    if (SupplyCalculator.shouldNotifyLowStock(forecast.isLow, settings.lowStockNotifiedOn(med.id), today)) {
                        AppLog.i("Engine", "Niski zapas: ${med.name} (id=${med.id}), dni=${forecast.daysOfSupply}")
                        publisher.postLowStock(med, forecast.daysOfSupply)
                        settings.setLowStockNotifiedOn(med.id, today)
                    }
                }
        }
    }

/** Odbiorcy odświeżenia po zmianie danych lub alarmie (np. widget). */
fun interface DataRefreshListener {
    suspend fun onDataRefresh()
}
