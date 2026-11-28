package pl.drugplanner.ui.medications

import pl.drugplanner.domain.MealRelation
import pl.drugplanner.domain.RecurrenceType
import pl.drugplanner.domain.Schedule
import pl.drugplanner.domain.TimingType
import pl.drugplanner.domain.Weekdays
import java.time.LocalDate
import java.time.LocalTime

/** Edytowalna wersja harmonogramu w formularzu. [toSchedule] zwraca null, gdy dane są niepełne. */
data class ScheduleDraft(
    val id: Long = 0,
    val doseAmount: Double? = 1.0,
    val timingType: TimingType = TimingType.SLOT,
    val slotId: Long? = null,
    val exactTime: LocalTime = LocalTime.of(9, 0),
    val mealRelation: MealRelation = MealRelation.NONE,
    val mealOffsetMinutes: Int = 0,
    val recurrenceType: RecurrenceType = RecurrenceType.DAILY,
    val weekdaysMask: Int = Weekdays.ALL,
    val intervalDays: Int = 2,
    val startDate: LocalDate,
    val endDate: LocalDate? = null,
    val isActive: Boolean = true,
) {
    val isValid: Boolean
        get() =
            (doseAmount ?: 0.0) > 0 &&
                (recurrenceType == RecurrenceType.AS_NEEDED || timingType == TimingType.EXACT || slotId != null) &&
                (recurrenceType != RecurrenceType.WEEKDAYS || Weekdays.count(weekdaysMask) > 0) &&
                (recurrenceType != RecurrenceType.INTERVAL || intervalDays >= 1) &&
                (endDate == null || !endDate.isBefore(startDate))

    fun toSchedule(medicationId: Long): Schedule? {
        if (!isValid) return null
        val asNeeded = recurrenceType == RecurrenceType.AS_NEEDED
        return Schedule(
            id = id,
            medicationId = medicationId,
            doseAmount = doseAmount!!,
            timingType = timingType,
            slotId = if (timingType == TimingType.SLOT && !asNeeded) slotId else null,
            exactTime = if (timingType == TimingType.EXACT && !asNeeded) exactTime else null,
            mealRelation = mealRelation,
            mealOffsetMinutes = if (mealRelation == MealRelation.BEFORE || mealRelation == MealRelation.AFTER) mealOffsetMinutes else 0,
            recurrenceType = recurrenceType,
            weekdaysMask = if (recurrenceType == RecurrenceType.WEEKDAYS) weekdaysMask else 0,
            intervalDays = if (recurrenceType == RecurrenceType.INTERVAL) intervalDays else 1,
            startDate = startDate,
            endDate = endDate,
            isActive = isActive,
        )
    }

    companion object {
        fun from(schedule: Schedule) =
            ScheduleDraft(
                id = schedule.id,
                doseAmount = schedule.doseAmount,
                timingType = schedule.timingType,
                slotId = schedule.slotId,
                exactTime = schedule.exactTime ?: LocalTime.of(9, 0),
                mealRelation = schedule.mealRelation,
                mealOffsetMinutes = schedule.mealOffsetMinutes,
                recurrenceType = schedule.recurrenceType,
                weekdaysMask = if (schedule.recurrenceType == RecurrenceType.WEEKDAYS) schedule.weekdaysMask else Weekdays.ALL,
                intervalDays = if (schedule.recurrenceType == RecurrenceType.INTERVAL) schedule.intervalDays else 2,
                startDate = schedule.startDate,
                endDate = schedule.endDate,
                isActive = schedule.isActive,
            )
    }
}
