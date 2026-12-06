package pl.drugplanner.data.repo

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import pl.drugplanner.data.db.AppDatabase
import pl.drugplanner.data.db.IntakeLogEntity
import pl.drugplanner.data.db.SnoozeEntity
import pl.drugplanner.data.db.toDomain
import pl.drugplanner.domain.Dose
import pl.drugplanner.domain.DoseCalculator
import pl.drugplanner.domain.IntakeLog
import pl.drugplanner.domain.IntakeStatus
import pl.drugplanner.log.AppLog
import java.time.Duration
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** Działania użytkownika na dawkach oraz dane wejściowe dla [DoseCalculator]. */
@Singleton
class IntakeRepository
    @Inject
    constructor(
        db: AppDatabase,
        private val time: TimeProvider,
        private val changes: DataChanges,
    ) {
        private val medicationDao = db.medicationDao()
        private val scheduleDao = db.scheduleDao()
        private val slotDao = db.timeSlotDao()
        private val logDao = db.intakeLogDao()
        private val snoozeDao = db.snoozeDao()
        private val stockDao = db.stockDao()

        suspend fun markTaken(dose: Dose): Long = record(dose, IntakeStatus.TAKEN)

        suspend fun markSkipped(dose: Dose): Long = record(dose, IntakeStatus.SKIPPED)

        /** Wersja dla powiadomień i widgetu, które znają tylko klucz dawki. */
        suspend fun markTaken(
            scheduleId: Long,
            plannedDate: LocalDate,
        ): Long? = recordByKey(scheduleId, plannedDate, IntakeStatus.TAKEN)

        suspend fun markSkipped(
            scheduleId: Long,
            plannedDate: LocalDate,
        ): Long? = recordByKey(scheduleId, plannedDate, IntakeStatus.SKIPPED)

        suspend fun snooze(
            scheduleId: Long,
            plannedDate: LocalDate,
            duration: Duration = Duration.ofMinutes(15),
        ) {
            val (schedule, plannedTime) = resolve(scheduleId) ?: return
            snoozeDao.put(SnoozeEntity(schedule.id, plannedDate, plannedTime, time.now().plus(duration)))
            AppLog.i("Intake", "Odłożono dawkę schedule=$scheduleId dzień=$plannedDate o ${duration.toMinutes()} min")
            changes.notifyChanged()
        }

        suspend fun deleteSnoozesBefore(date: LocalDate) = snoozeDao.deleteOlderThan(date)

        private suspend fun resolve(scheduleId: Long): Pair<pl.drugplanner.domain.Schedule, java.time.LocalTime>? {
            val schedule = scheduleDao.get(scheduleId)?.toDomain() ?: return null
            val slot = schedule.slotId?.let { id -> slotDao.getAll().firstOrNull { it.id == id }?.toDomain() }
            val plannedTime = DoseCalculator.plannedTimeOf(schedule, slot) ?: return null
            return schedule to plannedTime
        }

        private suspend fun recordByKey(
            scheduleId: Long,
            plannedDate: LocalDate,
            status: IntakeStatus,
        ): Long? {
            val (schedule, plannedTime) =
                resolve(scheduleId) ?: run {
                    AppLog.w("Intake", "Nie znaleziono harmonogramu $scheduleId ($status, $plannedDate)")
                    return null
                }
            return insert(schedule.medicationId, scheduleId, plannedDate, plannedTime, status, schedule.doseAmount)
        }

        /** Dawka doraźna: bez harmonogramu i planowanej godziny. */
        suspend fun logAsNeeded(
            medicationId: Long,
            amount: Double,
        ): Long {
            require(amount > 0)
            return insert(medicationId, null, null, null, IntakeStatus.TAKEN, amount)
        }

        suspend fun undo(logId: Long) {
            stockDao.undoIntake(logId, time.now())
            AppLog.i("Intake", "Cofnięto wpis id=$logId")
            changes.notifyChanged()
        }

        suspend fun snooze(
            dose: Dose,
            duration: Duration = Duration.ofMinutes(15),
        ) {
            snoozeDao.put(SnoozeEntity(dose.schedule.id, dose.plannedDate, dose.plannedTime, time.now().plus(duration)))
            AppLog.i("Intake", "Odłożono ${dose.medication.name} (schedule=${dose.schedule.id}) o ${duration.toMinutes()} min")
            changes.notifyChanged()
        }

        fun observeLogsForMedication(medicationId: Long): Flow<List<IntakeLog>> =
            logDao.observeForMedication(medicationId).map { list -> list.map { it.toDomain() } }

        /** Wszystko, czego potrzebuje [DoseCalculator] dla dni z zakresu [from]..[to]. */
        fun observeInput(
            from: LocalDate,
            to: LocalDate,
        ): Flow<DoseCalculator.Input> {
            val zone = time.zone()
            val logs =
                logDao.observeBetween(
                    from,
                    to,
                    from.atStartOfDay(zone).toInstant().toEpochMilli(),
                    to
                        .plusDays(1)
                        .atStartOfDay(zone)
                        .toInstant()
                        .toEpochMilli() - 1,
                )
            return combine(
                medicationDao.observeAll(),
                scheduleDao.observeAll(),
                slotDao.observeAll(),
                logs,
                snoozeDao.observeAll(),
            ) { meds, schedules, slots, logList, snoozes ->
                DoseCalculator.Input(
                    medications = meds.map { it.toDomain() },
                    schedules = schedules.map { it.toDomain() },
                    slots = slots.map { it.toDomain() },
                    logs = logList.map { it.toDomain() },
                    snoozes = snoozes.map { it.toDomain() },
                )
            }
        }

        suspend fun loadInput(
            from: LocalDate,
            to: LocalDate,
        ): DoseCalculator.Input =
            DoseCalculator.Input(
                medications = medicationDao.getAll().map { it.toDomain() },
                schedules = scheduleDao.getAll().map { it.toDomain() },
                slots = slotDao.getAll().map { it.toDomain() },
                logs = logDao.getPlannedBetween(from, to).map { it.toDomain() },
                snoozes = snoozeDao.getAll().map { it.toDomain() },
            )

        private suspend fun record(
            dose: Dose,
            status: IntakeStatus,
        ): Long = insert(dose.medication.id, dose.schedule.id, dose.plannedDate, dose.plannedTime, status, dose.amount)

        private suspend fun insert(
            medicationId: Long,
            scheduleId: Long?,
            plannedDate: LocalDate?,
            plannedTime: java.time.LocalTime?,
            status: IntakeStatus,
            amount: Double,
        ): Long {
            val id =
                stockDao.recordIntake(
                    IntakeLogEntity(0, medicationId, scheduleId, plannedDate, plannedTime, status, amount, time.now()),
                )
            AppLog.i(
                "Intake",
                "Zapisano $status lek=$medicationId schedule=$scheduleId dzień=$plannedDate godz=$plannedTime ilość=$amount (wpis id=$id)",
            )
            changes.notifyChanged()
            return id
        }
    }
