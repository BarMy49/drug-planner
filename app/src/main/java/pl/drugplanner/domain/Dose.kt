package pl.drugplanner.domain

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Identyfikuje zaplanowaną dawkę: harmonogram ma najwyżej jedną dawkę dziennie. */
data class DoseKey(
    val scheduleId: Long,
    val plannedDate: LocalDate,
)

data class Dose(
    val medication: Medication,
    val schedule: Schedule,
    /** Pora dnia, gdy harmonogram jest typu SLOT. */
    val slot: TimeSlot?,
    val plannedDate: LocalDate,
    /** Godzina z harmonogramu (pora dnia albo konkretna godzina), bez przesunięcia posiłkowego. */
    val plannedTime: LocalTime,
    /** Lokalny czas przyjęcia po uwzględnieniu przesunięcia posiłkowego (może wypaść poza [plannedDate]). */
    val effectiveTime: LocalDateTime,
    /** [effectiveTime] przeliczony na chwilę w strefie użytej do obliczeń (z regułami zmiany czasu). */
    val effectiveInstant: Instant,
    val amount: Double,
    val status: DoseStatus,
    val log: IntakeLog? = null,
    val snooze: Snooze? = null,
) {
    val key: DoseKey get() = DoseKey(schedule.id, plannedDate)

    val isConfirmed: Boolean get() = status == DoseStatus.TAKEN || status == DoseStatus.SKIPPED
}

/** Ponowne przypomnienia o zaległej dawce. */
data class ReminderSettings(
    val repeatIntervalMinutes: Int = 15,
    val maxRepeats: Int = 3,
) {
    init {
        require(repeatIntervalMinutes >= 1)
        require(maxRepeats >= 0)
    }
}
