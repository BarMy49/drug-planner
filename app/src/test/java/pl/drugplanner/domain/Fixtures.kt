package pl.drugplanner.domain

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

val WARSAW: ZoneId = ZoneId.of("Europe/Warsaw")

val MORNING = TimeSlot(id = 1, label = "Rano", time = LocalTime.of(8, 0), sortOrder = 0)
val NOON = TimeSlot(id = 2, label = "Południe", time = LocalTime.of(13, 0), sortOrder = 1)
val EVENING = TimeSlot(id = 3, label = "Wieczór", time = LocalTime.of(19, 0), sortOrder = 2)
val BEDTIME = TimeSlot(id = 4, label = "Przed snem", time = LocalTime.of(22, 0), sortOrder = 3)
val SLOTS = listOf(MORNING, NOON, EVENING, BEDTIME)

val START: LocalDate = LocalDate.of(2027, 1, 4) // poniedziałek

fun med(
    id: Long = 1,
    name: String = "Lek $id",
    stock: Double = 30.0,
    trackStock: Boolean = true,
    archived: Boolean = false,
) = Medication(
    id = id,
    name = name,
    unit = "tabl.",
    stockQuantity = stock,
    trackStock = trackStock,
    isArchived = archived,
    createdAt = Instant.EPOCH,
)

fun slotSchedule(
    id: Long = 1,
    medicationId: Long = 1,
    slot: TimeSlot = MORNING,
    dose: Double = 1.0,
    meal: MealRelation = MealRelation.NONE,
    offset: Int = 0,
    recurrence: RecurrenceType = RecurrenceType.DAILY,
    weekdays: Int = 0,
    interval: Int = 1,
    start: LocalDate = START,
    end: LocalDate? = null,
    active: Boolean = true,
) = Schedule(
    id = id,
    medicationId = medicationId,
    doseAmount = dose,
    timingType = TimingType.SLOT,
    slotId = slot.id,
    mealRelation = meal,
    mealOffsetMinutes = offset,
    recurrenceType = recurrence,
    weekdaysMask = weekdays,
    intervalDays = interval,
    startDate = start,
    endDate = end,
    isActive = active,
)

fun exactSchedule(
    id: Long = 1,
    medicationId: Long = 1,
    time: LocalTime,
    dose: Double = 1.0,
    meal: MealRelation = MealRelation.NONE,
    offset: Int = 0,
    start: LocalDate = START,
) = Schedule(
    id = id,
    medicationId = medicationId,
    doseAmount = dose,
    timingType = TimingType.EXACT,
    exactTime = time,
    mealRelation = meal,
    mealOffsetMinutes = offset,
    recurrenceType = RecurrenceType.DAILY,
    startDate = start,
)

fun at(
    date: LocalDate,
    h: Int,
    m: Int = 0,
    zone: ZoneId = WARSAW,
): Instant = LocalDateTime.of(date, LocalTime.of(h, m)).atZone(zone).toInstant()

fun input(
    medications: List<Medication> = listOf(med()),
    schedules: List<Schedule>,
    slots: List<TimeSlot> = SLOTS,
    logs: List<IntakeLog> = emptyList(),
    snoozes: List<Snooze> = emptyList(),
) = DoseCalculator.Input(medications, schedules, slots, logs, snoozes)

fun taken(
    schedule: Schedule,
    date: LocalDate,
    time: LocalTime,
    status: IntakeStatus = IntakeStatus.TAKEN,
) = IntakeLog(
    id = 100 + schedule.id,
    medicationId = schedule.medicationId,
    scheduleId = schedule.id,
    plannedDate = date,
    plannedTime = time,
    status = status,
    amount = schedule.doseAmount,
    actedAt = Instant.EPOCH,
)
