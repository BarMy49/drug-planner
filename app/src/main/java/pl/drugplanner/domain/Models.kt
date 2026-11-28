package pl.drugplanner.domain

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

data class Medication(
    val id: Long = 0,
    val name: String,
    val substance: String? = null,
    val strength: String? = null,
    val form: MedicationForm = MedicationForm.TABLET,
    val unit: String,
    val kind: MedicationKind = MedicationKind.MEDICINE,
    val stockQuantity: Double = 0.0,
    val trackStock: Boolean = false,
    val lowStockThresholdDays: Int = DEFAULT_LOW_STOCK_THRESHOLD_DAYS,
    val color: Int = 0,
    val notes: String? = null,
    val catalogProductId: String? = null,
    val catalogEan: String? = null,
    val isArchived: Boolean = false,
    val createdAt: Instant,
) {
    companion object {
        const val DEFAULT_LOW_STOCK_THRESHOLD_DAYS = 7
    }
}

/** Pora dnia. [time] to godzina posiłku, od której liczone są przesunięcia „przed/po jedzeniu”. */
data class TimeSlot(
    val id: Long = 0,
    val label: String,
    val time: LocalTime,
    val sortOrder: Int,
)

data class Schedule(
    val id: Long = 0,
    val medicationId: Long,
    val doseAmount: Double,
    val timingType: TimingType,
    val slotId: Long? = null,
    val exactTime: LocalTime? = null,
    val mealRelation: MealRelation = MealRelation.NONE,
    val mealOffsetMinutes: Int = 0,
    val recurrenceType: RecurrenceType = RecurrenceType.DAILY,
    /** Bit 0 = poniedziałek … bit 6 = niedziela. */
    val weekdaysMask: Int = 0,
    val intervalDays: Int = 1,
    val startDate: LocalDate,
    val endDate: LocalDate? = null,
    val isActive: Boolean = true,
) {
    init {
        require(doseAmount > 0) { "doseAmount must be positive" }
        require(mealOffsetMinutes >= 0) { "mealOffsetMinutes must not be negative" }
        require(recurrenceType != RecurrenceType.INTERVAL || intervalDays >= 1) { "intervalDays must be >= 1" }
        require(endDate == null || !endDate.isBefore(startDate)) { "endDate before startDate" }
        if (recurrenceType != RecurrenceType.AS_NEEDED) {
            when (timingType) {
                TimingType.SLOT -> require(slotId != null) { "SLOT schedule needs slotId" }
                TimingType.EXACT -> require(exactTime != null) { "EXACT schedule needs exactTime" }
            }
        }
    }
}

data class IntakeLog(
    val id: Long = 0,
    val medicationId: Long,
    val scheduleId: Long?,
    val plannedDate: LocalDate?,
    val plannedTime: LocalTime?,
    val status: IntakeStatus,
    val amount: Double,
    val actedAt: Instant,
)

data class StockMovement(
    val id: Long = 0,
    val medicationId: Long,
    val delta: Double,
    val reason: StockReason,
    val intakeLogId: Long? = null,
    val at: Instant,
)

data class Snooze(
    val scheduleId: Long,
    val plannedDate: LocalDate,
    val plannedTime: LocalTime,
    val remindAt: Instant,
)

object Weekdays {
    fun bit(day: DayOfWeek): Int = 1 shl (day.value - 1)

    fun maskOf(vararg days: DayOfWeek): Int = days.fold(0) { acc, d -> acc or bit(d) }

    fun contains(
        mask: Int,
        day: DayOfWeek,
    ): Boolean = mask and bit(day) != 0

    fun count(mask: Int): Int = Integer.bitCount(mask and ALL)

    const val ALL = 0b111_1111
}
