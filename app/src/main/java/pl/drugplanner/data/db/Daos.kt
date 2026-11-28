package pl.drugplanner.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import pl.drugplanner.domain.IntakeStatus
import pl.drugplanner.domain.MedicationForm
import pl.drugplanner.domain.MedicationKind
import pl.drugplanner.domain.StockMath
import pl.drugplanner.domain.StockReason
import java.time.Instant
import java.time.LocalDate

@Dao
interface MedicationDao {
    @Query("SELECT * FROM medication ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<MedicationEntity>>

    @Query("SELECT * FROM medication WHERE id = :id")
    fun observe(id: Long): Flow<MedicationEntity?>

    @Query("SELECT * FROM medication WHERE id = :id")
    suspend fun get(id: Long): MedicationEntity?

    @Query("SELECT * FROM medication")
    suspend fun getAll(): List<MedicationEntity>

    @Insert
    suspend fun insert(entity: MedicationEntity): Long

    /** Aktualizuje dane leku bez ruszania zapasu (zapas zmienia tylko [StockDao]). */
    @Query(
        """UPDATE medication SET name = :name, substance = :substance, strength = :strength, form = :form,
        unit = :unit, kind = :kind, trackStock = :trackStock, lowStockThresholdDays = :lowStockThresholdDays,
        color = :color, notes = :notes, catalogProductId = :catalogProductId, catalogEan = :catalogEan
        WHERE id = :id""",
    )
    suspend fun updateDetails(
        id: Long,
        name: String,
        substance: String?,
        strength: String?,
        form: MedicationForm,
        unit: String,
        kind: MedicationKind,
        trackStock: Boolean,
        lowStockThresholdDays: Int,
        color: Int,
        notes: String?,
        catalogProductId: String?,
        catalogEan: String?,
    )

    @Query("UPDATE medication SET isArchived = :archived WHERE id = :id")
    suspend fun setArchived(
        id: Long,
        archived: Boolean,
    )

    @Query("DELETE FROM medication WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface TimeSlotDao {
    @Query("SELECT * FROM time_slot ORDER BY sortOrder, time")
    fun observeAll(): Flow<List<TimeSlotEntity>>

    @Query("SELECT * FROM time_slot ORDER BY sortOrder, time")
    suspend fun getAll(): List<TimeSlotEntity>

    @Upsert
    suspend fun upsert(entity: TimeSlotEntity): Long

    @Insert
    suspend fun insertAll(entities: List<TimeSlotEntity>)

    @Delete
    suspend fun delete(entity: TimeSlotEntity)
}

@Dao
interface ScheduleDao {
    @Query("SELECT * FROM schedule")
    fun observeAll(): Flow<List<ScheduleEntity>>

    @Query("SELECT * FROM schedule")
    suspend fun getAll(): List<ScheduleEntity>

    @Query("SELECT * FROM schedule WHERE medicationId = :medicationId ORDER BY id")
    fun observeForMedication(medicationId: Long): Flow<List<ScheduleEntity>>

    @Query("SELECT * FROM schedule WHERE id = :id")
    suspend fun get(id: Long): ScheduleEntity?

    @Insert
    suspend fun insert(entity: ScheduleEntity): Long

    @Update
    suspend fun update(entity: ScheduleEntity)

    @Query("DELETE FROM schedule WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface IntakeLogDao {
    @Query(
        "SELECT * FROM intake_log WHERE plannedDate BETWEEN :from AND :to OR (plannedDate IS NULL AND actedAt BETWEEN :fromMillis AND :toMillis)",
    )
    fun observeBetween(
        from: LocalDate,
        to: LocalDate,
        fromMillis: Long,
        toMillis: Long,
    ): Flow<List<IntakeLogEntity>>

    @Query("SELECT * FROM intake_log WHERE plannedDate BETWEEN :from AND :to")
    suspend fun getPlannedBetween(
        from: LocalDate,
        to: LocalDate,
    ): List<IntakeLogEntity>

    @Query("SELECT * FROM intake_log WHERE medicationId = :medicationId ORDER BY actedAt DESC")
    fun observeForMedication(medicationId: Long): Flow<List<IntakeLogEntity>>

    @Query("SELECT * FROM intake_log WHERE scheduleId = :scheduleId AND plannedDate = :date")
    suspend fun findPlanned(
        scheduleId: Long,
        date: LocalDate,
    ): IntakeLogEntity?

    @Query("SELECT * FROM intake_log WHERE id = :id")
    suspend fun get(id: Long): IntakeLogEntity?

    @Query("SELECT * FROM intake_log ORDER BY actedAt")
    suspend fun getAll(): List<IntakeLogEntity>
}

@Dao
interface SnoozeDao {
    @Query("SELECT * FROM snooze")
    fun observeAll(): Flow<List<SnoozeEntity>>

    @Query("SELECT * FROM snooze")
    suspend fun getAll(): List<SnoozeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(entity: SnoozeEntity)

    @Query("DELETE FROM snooze WHERE scheduleId = :scheduleId AND plannedDate = :date")
    suspend fun delete(
        scheduleId: Long,
        date: LocalDate,
    )

    @Query("DELETE FROM snooze WHERE plannedDate < :before")
    suspend fun deleteOlderThan(before: LocalDate)
}

/**
 * Operacje zmieniające zapas. Każda zapisuje [StockMovementEntity] i aktualizuje
 * [MedicationEntity.stockQuantity] w jednej transakcji.
 */
@Dao
abstract class StockDao {
    @Query("SELECT * FROM stock_movement WHERE medicationId = :medicationId ORDER BY at DESC, id DESC")
    abstract fun observeMovements(medicationId: Long): Flow<List<StockMovementEntity>>

    @Query("SELECT * FROM stock_movement WHERE medicationId = :medicationId ORDER BY at, id")
    abstract suspend fun getMovements(medicationId: Long): List<StockMovementEntity>

    @Query("SELECT * FROM stock_movement ORDER BY at, id")
    abstract suspend fun getAllMovements(): List<StockMovementEntity>

    @Query("SELECT * FROM stock_movement WHERE intakeLogId = :intakeLogId")
    abstract suspend fun movementsForLog(intakeLogId: Long): List<StockMovementEntity>

    @Insert
    protected abstract suspend fun insertMovement(entity: StockMovementEntity): Long

    @Insert
    protected abstract suspend fun insertLog(entity: IntakeLogEntity): Long

    @Query("DELETE FROM intake_log WHERE id = :id")
    protected abstract suspend fun deleteLog(id: Long)

    @Query("DELETE FROM snooze WHERE scheduleId = :scheduleId AND plannedDate = :date")
    protected abstract suspend fun deleteSnooze(
        scheduleId: Long,
        date: LocalDate,
    )

    @Query("SELECT * FROM medication WHERE id = :id")
    protected abstract suspend fun medication(id: Long): MedicationEntity?

    @Query("SELECT * FROM intake_log WHERE scheduleId = :scheduleId AND plannedDate = :date")
    protected abstract suspend fun findPlanned(
        scheduleId: Long,
        date: LocalDate,
    ): IntakeLogEntity?

    @Query("SELECT * FROM intake_log WHERE id = :id")
    protected abstract suspend fun log(id: Long): IntakeLogEntity?

    @Query("UPDATE medication SET stockQuantity = :stock WHERE id = :id")
    protected abstract suspend fun setStock(
        id: Long,
        stock: Double,
    )

    /** Dodaje ruch i przelicza cache zapasu. */
    @Transaction
    open suspend fun addMovement(movement: StockMovementEntity): Long {
        val med = medication(movement.medicationId) ?: error("Medication ${movement.medicationId} not found")
        val id = insertMovement(movement)
        setStock(med.id, StockMath.apply(med.stockQuantity, movement.delta))
        return id
    }

    /**
     * Zapisuje działanie użytkownika (TAKEN/SKIPPED). Dla TAKEN przy śledzonym zapasie dodaje ruch INTAKE.
     * Gdy dawka z harmonogramu ma już wpis, zwraca istniejący i niczego nie zmienia (idempotentne, np. podwójne stuknięcie).
     */
    @Transaction
    open suspend fun recordIntake(log: IntakeLogEntity): Long {
        if (log.scheduleId != null && log.plannedDate != null) {
            findPlanned(log.scheduleId, log.plannedDate)?.let { return it.id }
            deleteSnooze(log.scheduleId, log.plannedDate)
        }
        val med = medication(log.medicationId) ?: error("Medication ${log.medicationId} not found")
        val logId = insertLog(log)
        if (log.status == IntakeStatus.TAKEN && med.trackStock) {
            val delta = StockMath.intakeDelta(log.amount)
            insertMovement(
                StockMovementEntity(
                    medicationId = med.id,
                    delta = delta,
                    reason = StockReason.INTAKE,
                    intakeLogId = logId,
                    at = log.actedAt,
                ),
            )
            setStock(med.id, StockMath.apply(med.stockQuantity, delta))
        }
        return logId
    }

    /** Cofnięcie: usuwa wpis i oddaje zapas ruchem UNDO (jeśli przyjęcie go zmniejszyło). */
    @Transaction
    open suspend fun undoIntake(
        logId: Long,
        at: Instant,
    ): Boolean {
        val entry = log(logId) ?: return false
        val intakeDelta = movementsForLog(logId).filter { it.reason == StockReason.INTAKE }.sumOf { it.delta }
        deleteLog(logId)
        if (intakeDelta != 0.0) {
            val med = medication(entry.medicationId) ?: return true
            val delta = StockMath.round(-intakeDelta)
            insertMovement(
                StockMovementEntity(
                    medicationId = med.id,
                    delta = delta,
                    reason = StockReason.UNDO,
                    intakeLogId = null,
                    at = at,
                ),
            )
            setStock(med.id, StockMath.apply(med.stockQuantity, delta))
        }
        return true
    }
}
