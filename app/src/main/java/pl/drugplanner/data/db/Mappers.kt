package pl.drugplanner.data.db

import pl.drugplanner.domain.IntakeLog
import pl.drugplanner.domain.Medication
import pl.drugplanner.domain.Schedule
import pl.drugplanner.domain.Snooze
import pl.drugplanner.domain.StockMovement
import pl.drugplanner.domain.TimeSlot

fun MedicationEntity.toDomain() =
    Medication(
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
        createdAt,
    )

fun Medication.toEntity() =
    MedicationEntity(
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
        createdAt,
    )

fun TimeSlotEntity.toDomain() = TimeSlot(id, label, time, sortOrder)

fun TimeSlot.toEntity() = TimeSlotEntity(id, label, time, sortOrder)

fun ScheduleEntity.toDomain() =
    Schedule(
        id,
        medicationId,
        doseAmount,
        timingType,
        slotId,
        exactTime,
        mealRelation,
        mealOffsetMinutes,
        recurrenceType,
        weekdaysMask,
        intervalDays,
        startDate,
        endDate,
        isActive,
    )

fun Schedule.toEntity() =
    ScheduleEntity(
        id,
        medicationId,
        doseAmount,
        timingType,
        slotId,
        exactTime,
        mealRelation,
        mealOffsetMinutes,
        recurrenceType,
        weekdaysMask,
        intervalDays,
        startDate,
        endDate,
        isActive,
    )

fun IntakeLogEntity.toDomain() = IntakeLog(id, medicationId, scheduleId, plannedDate, plannedTime, status, amount, actedAt)

fun IntakeLog.toEntity() = IntakeLogEntity(id, medicationId, scheduleId, plannedDate, plannedTime, status, amount, actedAt)

fun StockMovementEntity.toDomain() = StockMovement(id, medicationId, delta, reason, intakeLogId, at)

fun StockMovement.toEntity() = StockMovementEntity(id, medicationId, delta, reason, intakeLogId, at)

fun SnoozeEntity.toDomain() = Snooze(scheduleId, plannedDate, plannedTime, remindAt)

fun Snooze.toEntity() = SnoozeEntity(scheduleId, plannedDate, plannedTime, remindAt)
