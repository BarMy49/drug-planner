package pl.drugplanner.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import pl.drugplanner.data.db.AppDatabase
import pl.drugplanner.data.db.IntakeLogEntity
import pl.drugplanner.data.db.MedicationEntity
import pl.drugplanner.data.db.ScheduleEntity
import pl.drugplanner.data.db.StockMovementEntity
import pl.drugplanner.data.db.TimeSlotEntity
import pl.drugplanner.data.repo.DataChanges
import pl.drugplanner.data.repo.TimeProvider
import pl.drugplanner.log.AppLog
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject
import javax.inject.Singleton

enum class ImportMode {
    /** Usuwa obecne dane i wstawia dane z pliku z oryginalnymi identyfikatorami. */
    REPLACE,

    /** Dodaje leki z pliku jako nowe (nowe identyfikatory); pory dnia łączy po nazwie i godzinie. */
    MERGE,
}

data class BackupPreview(
    val backup: Backup,
    val medications: Int,
    val schedules: Int,
    val intakeLogs: Int,
    val exportedAt: Instant,
)

@Singleton
class BackupRepository
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val db: AppDatabase,
        private val time: TimeProvider,
        private val changes: DataChanges,
    ) {
        private val dao = db.backupDao()

        suspend fun createBackup(): Backup =
            db.withTransaction {
                Backup(
                    exportedAt = time.now().toEpochMilli(),
                    medications = dao.medications().map { it.toDto() },
                    timeSlots = dao.slots().map { it.toDto() },
                    schedules = dao.schedules().map { it.toDto() },
                    intakeLogs = dao.logs().map { it.toDto() },
                    stockMovements = dao.movements().map { it.toDto() },
                )
            }

        suspend fun exportTo(uri: Uri) {
            val text = BackupCodec.encode(createBackup())
            withContext(Dispatchers.IO) {
                context.contentResolver
                    .openOutputStream(uri, "wt")!!
                    .bufferedWriter(Charsets.UTF_8)
                    .use { it.write(text) }
            }
            AppLog.i("Backup", "Wyeksportowano kopię (${text.length} znaków)")
        }

        suspend fun preview(uri: Uri): BackupPreview {
            val text =
                withContext(Dispatchers.IO) {
                    context.contentResolver
                        .openInputStream(uri)!!
                        .bufferedReader(Charsets.UTF_8)
                        .use { it.readText() }
                }
            return preview(BackupCodec.decode(text))
        }

        fun preview(backup: Backup) =
            BackupPreview(
                backup,
                backup.medications.size,
                backup.schedules.size,
                backup.intakeLogs.size,
                Instant.ofEpochMilli(backup.exportedAt),
            )

        /** Cały import w jednej transakcji: błąd w połowie niczego nie zmienia. */
        suspend fun import(
            backup: Backup,
            mode: ImportMode,
        ) {
            db.withTransaction {
                when (mode) {
                    ImportMode.REPLACE -> replace(backup)
                    ImportMode.MERGE -> merge(backup)
                }
            }
            AppLog.i("Backup", "Zaimportowano kopię ($mode): leków=${backup.medications.size}, wpisów=${backup.intakeLogs.size}")
            changes.notifyChanged()
        }

        private suspend fun replace(b: Backup) {
            dao.deleteSnoozes()
            dao.deleteMovements()
            dao.deleteLogs()
            dao.deleteSchedules()
            dao.deleteSlots()
            dao.deleteMedications()
            b.medications.forEach { dao.insertMedication(it.toEntity(it.id)) }
            b.timeSlots.forEach { dao.insertSlot(it.toEntity(it.id)) }
            b.schedules.forEach { dao.insertSchedule(it.toEntity(it.id, it.medicationId, it.slotId)) }
            b.intakeLogs.forEach { dao.insertLog(it.toEntity(it.id, it.medicationId, it.scheduleId)) }
            b.stockMovements.forEach { dao.insertMovement(it.toEntity(it.id, it.medicationId, it.intakeLogId)) }
        }

        private suspend fun merge(b: Backup) {
            val existingSlots = dao.slots()
            val slotIds =
                b.timeSlots.associate { slot ->
                    val match = existingSlots.firstOrNull { it.label == slot.label && it.time.toString() == slot.time }
                    slot.id to (match?.id ?: dao.insertSlot(slot.toEntity(0).copy(sortOrder = existingSlots.size + slot.sortOrder)))
                }
            val medIds = b.medications.associate { it.id to dao.insertMedication(it.toEntity(0)) }
            val scheduleIds =
                b.schedules.associate {
                    it.id to dao.insertSchedule(it.toEntity(0, medIds.getValue(it.medicationId), it.slotId?.let(slotIds::getValue)))
                }
            val logIds =
                b.intakeLogs.associate {
                    it.id to dao.insertLog(it.toEntity(0, medIds.getValue(it.medicationId), it.scheduleId?.let(scheduleIds::getValue)))
                }
            b.stockMovements.forEach {
                dao.insertMovement(it.toEntity(0, medIds.getValue(it.medicationId), it.intakeLogId?.let(logIds::getValue)))
            }
        }
    }

private fun MedicationEntity.toDto() =
    MedicationDto(
        id,
        name,
        substance,
        strength,
        form,
        unit,
        kind,
        stockQuantity,
        trackStock,
        lowStockThresholdDays,
        color,
        notes,
        catalogProductId,
        catalogEan,
        isArchived,
        createdAt.toEpochMilli(),
    )

private fun MedicationDto.toEntity(newId: Long) =
    MedicationEntity(
        newId,
        name,
        substance,
        strength,
        form,
        unit,
        kind,
        stockQuantity,
        trackStock,
        lowStockThresholdDays,
        color,
        notes,
        catalogProductId,
        catalogEan,
        isArchived,
        Instant.ofEpochMilli(createdAt),
    )

private fun TimeSlotEntity.toDto() = TimeSlotDto(id, label, time.toString(), sortOrder)

private fun TimeSlotDto.toEntity(newId: Long) = TimeSlotEntity(newId, label, LocalTime.parse(time), sortOrder)

private fun ScheduleEntity.toDto() =
    ScheduleDto(
        id,
        medicationId,
        doseAmount,
        timingType,
        slotId,
        exactTime?.toString(),
        mealRelation,
        mealOffsetMinutes,
        recurrenceType,
        weekdaysMask,
        intervalDays,
        startDate.toString(),
        endDate?.toString(),
        isActive,
    )

private fun ScheduleDto.toEntity(
    newId: Long,
    medicationId: Long,
    slotId: Long?,
) = ScheduleEntity(
    newId,
    medicationId,
    doseAmount,
    timingType,
    slotId,
    exactTime?.let(LocalTime::parse),
    mealRelation,
    mealOffsetMinutes,
    recurrenceType,
    weekdaysMask,
    intervalDays,
    LocalDate.parse(startDate),
    endDate?.let(LocalDate::parse),
    isActive,
)

private fun IntakeLogEntity.toDto() =
    IntakeLogDto(id, medicationId, scheduleId, plannedDate?.toString(), plannedTime?.toString(), status, amount, actedAt.toEpochMilli())

private fun IntakeLogDto.toEntity(
    newId: Long,
    medicationId: Long,
    scheduleId: Long?,
) = IntakeLogEntity(
    newId,
    medicationId,
    scheduleId,
    plannedDate?.let(LocalDate::parse),
    plannedTime?.let(LocalTime::parse),
    status,
    amount,
    Instant.ofEpochMilli(actedAt),
)

private fun StockMovementEntity.toDto() = StockMovementDto(id, medicationId, delta, reason, intakeLogId, at.toEpochMilli())

private fun StockMovementDto.toEntity(
    newId: Long,
    medicationId: Long,
    intakeLogId: Long?,
) = StockMovementEntity(newId, medicationId, delta, reason, intakeLogId, Instant.ofEpochMilli(at))
