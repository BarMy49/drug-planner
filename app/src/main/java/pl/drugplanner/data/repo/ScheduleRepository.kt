package pl.drugplanner.data.repo

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import pl.drugplanner.data.db.AppDatabase
import pl.drugplanner.data.db.toDomain
import pl.drugplanner.data.db.toEntity
import pl.drugplanner.domain.Schedule
import pl.drugplanner.domain.TimeSlot
import pl.drugplanner.log.AppLog
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ScheduleRepository
    @Inject
    constructor(
        db: AppDatabase,
        private val changes: DataChanges,
    ) {
        private val scheduleDao = db.scheduleDao()
        private val slotDao = db.timeSlotDao()

        fun observeAll(): Flow<List<Schedule>> = scheduleDao.observeAll().map { list -> list.map { it.toDomain() } }

        suspend fun add(schedule: Schedule): Long =
            scheduleDao.insert(schedule.copy(id = 0).toEntity()).also {
                AppLog.i("Schedule", "Dodano harmonogram id=$it: $schedule")
                changes.notifyChanged()
            }

        /** Zmiana harmonogramu nie dotyka historii: wpisy IntakeLog pozostają bez zmian. */
        suspend fun update(schedule: Schedule) {
            scheduleDao.update(schedule.toEntity())
            AppLog.i("Schedule", "Zmieniono harmonogram: $schedule")
            changes.notifyChanged()
        }

        /** Usuwa harmonogram. Historia przyjęć zostaje (scheduleId w IntakeLog staje się null). */
        suspend fun delete(id: Long) {
            scheduleDao.delete(id)
            AppLog.i("Schedule", "Usunięto harmonogram id=$id")
            changes.notifyChanged()
        }

        fun observeSlots(): Flow<List<TimeSlot>> = slotDao.observeAll().map { list -> list.map { it.toDomain() } }

        suspend fun getSlots(): List<TimeSlot> = slotDao.getAll().map { it.toDomain() }

        suspend fun saveSlot(slot: TimeSlot): Long {
            val id = slotDao.upsert(slot.toEntity())
            changes.notifyChanged()
            return if (slot.id != 0L) slot.id else id
        }
    }
