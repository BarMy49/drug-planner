package pl.drugplanner.domain

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId

/** Stan pojedynczej pozycji w historii dnia. */
enum class HistoryStatus { TAKEN, SKIPPED, MISSED, PENDING }

/** Znacznik dnia w kalendarzu historii. */
enum class DayMark {
    /** Brak zaplanowanych dawek (albo dzień w przyszłości). */
    NONE,

    /** Wszystkie zaplanowane dawki przyjęte. */
    ALL_TAKEN,

    /** Część przyjęta, część pominięta. */
    PARTIAL,

    /** Wszystkie zaplanowane dawki pominięte. */
    SKIPPED,

    /** Co najmniej jedna dawka bez potwierdzenia po upływie okna przyjęcia. */
    MISSED,

    /** Dzień jeszcze trwa i są dawki, na które wciąż jest czas. */
    PENDING,
}

data class HistoryEntry(
    /** Null, gdy lek został usunięty (wpis zostaje w historii bez nazwy). */
    val medication: Medication?,
    val plannedTime: LocalTime?,
    val status: HistoryStatus,
    val amount: Double,
    val actedAt: Instant?,
    val asNeeded: Boolean,
    val logId: Long?,
)

data class DayHistory(
    val date: LocalDate,
    val entries: List<HistoryEntry>,
    val mark: DayMark,
)

/**
 * Historia przyjęć budowana z dziennika i z bieżących harmonogramów. Dawki przeszłe bez wpisu
 * w dzienniku są liczone jako pominięte bez potwierdzenia („missed”), dawki jutrzejsze i dalsze nie są pokazywane.
 */
class HistoryCalculator(
    private val doseCalculator: DoseCalculator = DoseCalculator(),
) {
    fun day(
        date: LocalDate,
        input: DoseCalculator.Input,
        now: Instant,
        zone: ZoneId,
    ): DayHistory {
        val today = now.atZone(zone).toLocalDate()
        if (date.isAfter(today)) return DayHistory(date, emptyList(), DayMark.NONE)

        val medsById = input.medications.associateBy { it.id }
        val doses = doseCalculator.dosesFor(date, input, now, zone)
        val scheduled =
            doses.map { dose ->
                HistoryEntry(
                    medication = dose.medication,
                    plannedTime = dose.plannedTime,
                    status = dose.status.toHistoryStatus(),
                    amount = dose.log?.amount ?: dose.amount,
                    actedAt = dose.log?.actedAt,
                    asNeeded = false,
                    logId = dose.log?.id,
                )
            }
        val usedLogIds = doses.mapNotNull { it.log?.id }.toSet()
        // Wpisy, które nie pasują do żadnej bieżącej dawki: doraźne, z usuniętych lub zmienionych harmonogramów,
        // z zarchiwizowanych leków.
        val orphans =
            input.logs
                .filter { it.id !in usedLogIds && it.dayIn(zone) == date }
                .map { log ->
                    HistoryEntry(
                        medication = medsById[log.medicationId],
                        plannedTime = log.plannedTime,
                        status = if (log.status == IntakeStatus.TAKEN) HistoryStatus.TAKEN else HistoryStatus.SKIPPED,
                        amount = log.amount,
                        actedAt = log.actedAt,
                        asNeeded = log.plannedDate == null,
                        logId = log.id,
                    )
                }
        val entries =
            (scheduled + orphans).sortedWith(
                compareBy<HistoryEntry>(
                    { it.plannedTime ?: it.actedAt?.atZone(zone)?.toLocalTime() },
                    { it.medication?.name?.lowercase() },
                ),
            )
        return DayHistory(date, entries, markOf(entries.filterNot { it.asNeeded }))
    }

    fun month(
        month: YearMonth,
        input: DoseCalculator.Input,
        now: Instant,
        zone: ZoneId,
    ): Map<LocalDate, DayMark> =
        (1..month.lengthOfMonth()).associate { d ->
            val date = month.atDay(d)
            date to day(date, input, now, zone).mark
        }

    companion object {
        fun markOf(planned: List<HistoryEntry>): DayMark {
            if (planned.isEmpty()) return DayMark.NONE
            val statuses = planned.map { it.status }.toSet()
            return when {
                HistoryStatus.MISSED in statuses -> DayMark.MISSED
                HistoryStatus.PENDING in statuses -> DayMark.PENDING
                statuses == setOf(HistoryStatus.TAKEN) -> DayMark.ALL_TAKEN
                statuses == setOf(HistoryStatus.SKIPPED) -> DayMark.SKIPPED
                else -> DayMark.PARTIAL
            }
        }

        private fun DoseStatus.toHistoryStatus(): HistoryStatus =
            when (this) {
                DoseStatus.TAKEN -> HistoryStatus.TAKEN
                DoseStatus.SKIPPED -> HistoryStatus.SKIPPED
                DoseStatus.OVERDUE -> HistoryStatus.MISSED
                DoseStatus.UPCOMING, DoseStatus.DUE, DoseStatus.SNOOZED -> HistoryStatus.PENDING
            }

        /** Dzień, do którego należy wpis: planowany dzień dawki albo, dla dawek doraźnych, dzień przyjęcia. */
        private fun IntakeLog.dayIn(zone: ZoneId): LocalDate = plannedDate ?: actedAt.atZone(zone).toLocalDate()
    }
}
