package pl.drugplanner.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import pl.drugplanner.domain.IntakeStatus
import pl.drugplanner.domain.MealRelation
import pl.drugplanner.domain.MedicationForm
import pl.drugplanner.domain.MedicationKind
import pl.drugplanner.domain.RecurrenceType
import pl.drugplanner.domain.StockReason
import pl.drugplanner.domain.TimingType
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

@Entity(tableName = "medication")
data class MedicationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val substance: String?,
    val strength: String?,
    val form: MedicationForm,
    val unit: String,
    val kind: MedicationKind,
    /** Cache stanu zapasu; zmieniany tylko w transakcji razem z [StockMovementEntity]. */
    val stockQuantity: Double,
    val trackStock: Boolean,
    val lowStockThresholdDays: Int,
    val color: Int,
    val notes: String?,
    val catalogProductId: String?,
    val catalogEan: String?,
    val isArchived: Boolean,
    val createdAt: Instant,
)

@Entity(tableName = "time_slot")
data class TimeSlotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String,
    val time: LocalTime,
    val sortOrder: Int,
)

@Entity(
    tableName = "schedule",
    foreignKeys = [
        ForeignKey(MedicationEntity::class, ["id"], ["medicationId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(TimeSlotEntity::class, ["id"], ["slotId"], onDelete = ForeignKey.RESTRICT),
    ],
    indices = [Index("medicationId"), Index("slotId")],
)
data class ScheduleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val medicationId: Long,
    val doseAmount: Double,
    val timingType: TimingType,
    val slotId: Long?,
    val exactTime: LocalTime?,
    val mealRelation: MealRelation,
    val mealOffsetMinutes: Int,
    val recurrenceType: RecurrenceType,
    val weekdaysMask: Int,
    val intervalDays: Int,
    val startDate: LocalDate,
    val endDate: LocalDate?,
    val isActive: Boolean,
)

@Entity(
    tableName = "intake_log",
    foreignKeys = [
        ForeignKey(MedicationEntity::class, ["id"], ["medicationId"], onDelete = ForeignKey.CASCADE),
        // Usunięcie harmonogramu nie usuwa historii.
        ForeignKey(ScheduleEntity::class, ["id"], ["scheduleId"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [
        Index(value = ["scheduleId", "plannedDate", "plannedTime"], unique = true),
        Index("medicationId"),
        Index("plannedDate"),
    ],
)
data class IntakeLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val medicationId: Long,
    val scheduleId: Long?,
    val plannedDate: LocalDate?,
    val plannedTime: LocalTime?,
    val status: IntakeStatus,
    val amount: Double,
    val actedAt: Instant,
)

@Entity(
    tableName = "stock_movement",
    foreignKeys = [
        ForeignKey(MedicationEntity::class, ["id"], ["medicationId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(IntakeLogEntity::class, ["id"], ["intakeLogId"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("medicationId"), Index("intakeLogId")],
)
data class StockMovementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val medicationId: Long,
    val delta: Double,
    val reason: StockReason,
    val intakeLogId: Long?,
    val at: Instant,
)

@Entity(
    tableName = "snooze",
    primaryKeys = ["scheduleId", "plannedDate"],
    foreignKeys = [
        ForeignKey(ScheduleEntity::class, ["id"], ["scheduleId"], onDelete = ForeignKey.CASCADE),
    ],
)
data class SnoozeEntity(
    val scheduleId: Long,
    val plannedDate: LocalDate,
    val plannedTime: LocalTime,
    val remindAt: Instant,
)
