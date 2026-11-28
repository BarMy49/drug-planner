package pl.drugplanner.data

import pl.drugplanner.data.db.IntakeLogEntity
import pl.drugplanner.data.db.MedicationEntity
import pl.drugplanner.data.db.ScheduleEntity
import pl.drugplanner.data.db.TimeSlotEntity
import pl.drugplanner.domain.IntakeStatus
import pl.drugplanner.domain.MealRelation
import pl.drugplanner.domain.MedicationForm
import pl.drugplanner.domain.MedicationKind
import pl.drugplanner.domain.RecurrenceType
import pl.drugplanner.domain.TimingType
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

val T0: Instant = Instant.parse("2027-01-04T07:00:00Z")
val DAY: LocalDate = LocalDate.of(2027, 1, 4)

fun medicationEntity(
    name: String = "Apap",
    stock: Double = 0.0,
    track: Boolean = true,
) = MedicationEntity(
    name = name,
    substance = "Paracetamolum",
    strength = "500 mg",
    form = MedicationForm.TABLET,
    unit = "tabl.",
    kind = MedicationKind.MEDICINE,
    stockQuantity = stock,
    trackStock = track,
    lowStockThresholdDays = 7,
    color = 0,
    notes = null,
    catalogProductId = null,
    catalogEan = null,
    isArchived = false,
    createdAt = T0,
)

fun slotEntity(
    label: String = "Rano",
    time: LocalTime = LocalTime.of(8, 0),
) = TimeSlotEntity(label = label, time = time, sortOrder = 0)

fun scheduleEntity(
    medicationId: Long,
    slotId: Long,
    dose: Double = 1.0,
) = ScheduleEntity(
    medicationId = medicationId,
    doseAmount = dose,
    timingType = TimingType.SLOT,
    slotId = slotId,
    exactTime = null,
    mealRelation = MealRelation.NONE,
    mealOffsetMinutes = 0,
    recurrenceType = RecurrenceType.DAILY,
    weekdaysMask = 0,
    intervalDays = 1,
    startDate = DAY,
    endDate = null,
    isActive = true,
)

fun logEntity(
    medicationId: Long,
    scheduleId: Long?,
    amount: Double = 1.0,
    status: IntakeStatus = IntakeStatus.TAKEN,
    date: LocalDate? = DAY,
    time: LocalTime? = LocalTime.of(8, 0),
) = IntakeLogEntity(0, medicationId, scheduleId, date, time, status, amount, T0)
