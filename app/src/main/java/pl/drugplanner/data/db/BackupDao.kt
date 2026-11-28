package pl.drugplanner.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query

/** Masowy odczyt i zapis dla kopii zapasowej (z zachowaniem identyfikatorów). */
@Dao
interface BackupDao {
    @Query("SELECT * FROM medication ORDER BY id")
    suspend fun medications(): List<MedicationEntity>

    @Query("SELECT * FROM time_slot ORDER BY id")
    suspend fun slots(): List<TimeSlotEntity>

    @Query("SELECT * FROM schedule ORDER BY id")
    suspend fun schedules(): List<ScheduleEntity>

    @Query("SELECT * FROM intake_log ORDER BY id")
    suspend fun logs(): List<IntakeLogEntity>

    @Query("SELECT * FROM stock_movement ORDER BY id")
    suspend fun movements(): List<StockMovementEntity>

    @Insert suspend fun insertMedication(item: MedicationEntity): Long

    @Insert suspend fun insertSlot(item: TimeSlotEntity): Long

    @Insert suspend fun insertSchedule(item: ScheduleEntity): Long

    @Insert suspend fun insertLog(item: IntakeLogEntity): Long

    @Insert suspend fun insertMovement(item: StockMovementEntity): Long

    @Query("DELETE FROM snooze")
    suspend fun deleteSnoozes()

    @Query("DELETE FROM stock_movement")
    suspend fun deleteMovements()

    @Query("DELETE FROM intake_log")
    suspend fun deleteLogs()

    @Query("DELETE FROM schedule")
    suspend fun deleteSchedules()

    @Query("DELETE FROM time_slot")
    suspend fun deleteSlots()

    @Query("DELETE FROM medication")
    suspend fun deleteMedications()
}
