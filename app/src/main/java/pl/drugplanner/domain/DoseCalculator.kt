package pl.drugplanner.domain

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/**
 * Wylicza dawki na dany dzień z harmonogramów i działań użytkownika. Przyszłe dawki nie są
 * zapisywane w bazie, tylko liczone tutaj. Klasa jest bezstanowa i nie zależy od Androida.
 */
class DoseCalculator(
    private val reminderSettings: ReminderSettings = ReminderSettings(),
) {
    /** Wszystkie dane potrzebne do obliczeń, żeby nie przekazywać ich osobno do każdej funkcji. */
    data class Input(
        val medications: List<Medication>,
        val schedules: List<Schedule>,
        val slots: List<TimeSlot>,
        val logs: List<IntakeLog>,
        val snoozes: List<Snooze>,
    )

    fun dosesFor(
        date: LocalDate,
        input: Input,
        now: Instant,
        zone: ZoneId,
    ): List<Dose> {
        val medsById = input.medications.associateBy { it.id }
        val slotsById = input.slots.associateBy { it.id }
        val logsByKey =
            input.logs
                .filter { it.scheduleId != null && it.plannedDate == date }
                .associateBy { DoseKey(it.scheduleId!!, it.plannedDate!!) }
        val snoozesByKey =
            input.snoozes
                .filter { it.plannedDate == date }
                .associateBy { DoseKey(it.scheduleId, it.plannedDate) }

        return input.schedules
            .asSequence()
            .filter { it.isActive && Recurrence.occursOn(it, date) }
            .mapNotNull { schedule ->
                val medication = medsById[schedule.medicationId]?.takeUnless { it.isArchived } ?: return@mapNotNull null
                val slot = schedule.slotId?.let { slotsById[it] }
                val plannedTime = plannedTimeOf(schedule, slot) ?: return@mapNotNull null
                val effective = effectiveDateTime(date, plannedTime, schedule)
                val effectiveInstant = toInstant(effective, zone)
                val key = DoseKey(schedule.id, date)
                val log = logsByKey[key]
                val snooze = snoozesByKey[key]
                Dose(
                    medication = medication,
                    schedule = schedule,
                    slot = slot,
                    plannedDate = date,
                    plannedTime = plannedTime,
                    effectiveTime = effective,
                    effectiveInstant = effectiveInstant,
                    amount = schedule.doseAmount,
                    status = statusOf(effectiveInstant, log, snooze, now),
                    log = log,
                    snooze = snooze,
                )
            }.sortedWith(compareBy<Dose>({ it.effectiveInstant }, { it.medication.name.lowercase() }, { it.schedule.id }))
            .toList()
    }

    /**
     * Chwile, w których dla niepotwierdzonej dawki trzeba (ponownie) pokazać powiadomienie:
     * czas przyjęcia albo koniec drzemki, a potem kolejne przypomnienia co [ReminderSettings.repeatIntervalMinutes].
     */
    fun reminderTimes(dose: Dose): List<Instant> {
        if (dose.isConfirmed) return emptyList()
        val first = dose.snooze?.remindAt ?: dose.effectiveInstant
        val step = Duration.ofMinutes(reminderSettings.repeatIntervalMinutes.toLong())
        return (0..reminderSettings.maxRepeats).map { first.plus(step.multipliedBy(it.toLong())) }
    }

    /**
     * Najbliższa chwila (ściśle po [now]), w której aplikacja musi się obudzić: dawka, drzemka,
     * ponowne przypomnienie, północ (odświeżenie widgetu) albo dzienne sprawdzenie zapasu.
     * Wynik nigdy nie jest późniejszy niż najbliższa północ, więc wystarczy przejrzeć wczoraj, dziś i jutro.
     */
    fun nextTriggerTime(
        now: Instant,
        input: Input,
        zone: ZoneId,
        stockCheckTime: LocalTime?,
    ): Instant {
        val today = now.atZone(zone).toLocalDate()
        val candidates = mutableListOf<Instant>()
        candidates += nextMidnight(now, zone)
        if (stockCheckTime != null) {
            val check = toInstant(today.atTime(stockCheckTime), zone)
            if (check.isAfter(now)) candidates += check
        }
        for (date in listOf(today.minusDays(1), today, today.plusDays(1))) {
            for (dose in dosesFor(date, input, now, zone)) {
                reminderTimes(dose).firstOrNull { it.isAfter(now) }?.let { candidates += it }
            }
        }
        return candidates.min()
    }

    /**
     * Dawki, o których trzeba teraz przypomnieć: któryś z [reminderTimes] wypadł w przedziale (from, now].
     * [from] to chwila poprzedniego przetworzenia alarmu, ograniczona do [maxLookback] wstecz, co pokrywa
     * opóźnienie alarmu w trybie Doze lub oknie setWindow i nie powtarza przypomnień już pokazanych.
     */
    fun dosesToNotify(
        now: Instant,
        input: Input,
        zone: ZoneId,
        lastProcessed: Instant? = null,
        maxLookback: Duration = DEFAULT_LOOKBACK,
    ): List<Dose> {
        val earliest = now.minus(maxLookback)
        val from = if (lastProcessed != null && lastProcessed.isAfter(earliest) && !lastProcessed.isAfter(now)) lastProcessed else earliest
        val today = now.atZone(zone).toLocalDate()
        return listOf(today.minusDays(1), today, today.plusDays(1))
            .flatMap { dosesFor(it, input, now, zone) }
            .filter { dose -> reminderTimes(dose).any { it.isAfter(from) && !it.isAfter(now) } }
    }

    companion object {
        val DUE_WINDOW: Duration = Duration.ofMinutes(60)
        val DEFAULT_LOOKBACK: Duration = Duration.ofMinutes(15)

        fun plannedTimeOf(
            schedule: Schedule,
            slot: TimeSlot?,
        ): LocalTime? =
            when (schedule.timingType) {
                TimingType.SLOT -> slot?.time
                TimingType.EXACT -> schedule.exactTime
            }

        /**
         * Przesunięcie posiłkowe dotyczy tylko pór dnia, bo godzina pory oznacza godzinę posiłku.
         * Przy konkretnej godzinie (EXACT) relacja do posiłku jest tylko informacją dla użytkownika.
         */
        fun effectiveDateTime(
            date: LocalDate,
            plannedTime: LocalTime,
            schedule: Schedule,
        ): LocalDateTime {
            val base = date.atTime(plannedTime)
            if (schedule.timingType != TimingType.SLOT) return base
            val offset = schedule.mealOffsetMinutes.toLong()
            return when (schedule.mealRelation) {
                MealRelation.NONE, MealRelation.WITH -> base
                MealRelation.BEFORE -> base.minusMinutes(offset)
                MealRelation.AFTER -> base.plusMinutes(offset)
            }
        }

        /**
         * Lokalny czas → chwila. Godzina nieistniejąca (przejście na czas letni) przesuwa się do przodu
         * o długość luki, a przy godzinie podwójnej (powrót na czas zimowy) wybierana jest wcześniejsza.
         */
        fun toInstant(
            local: LocalDateTime,
            zone: ZoneId,
        ): Instant = ZonedDateTime.ofLocal(local, zone, null).withEarlierOffsetAtOverlap().toInstant()

        fun nextMidnight(
            now: Instant,
            zone: ZoneId,
        ): Instant =
            now
                .atZone(zone)
                .toLocalDate()
                .plusDays(1)
                .atStartOfDay(zone)
                .toInstant()

        fun statusOf(
            effective: Instant,
            log: IntakeLog?,
            snooze: Snooze?,
            now: Instant,
        ): DoseStatus =
            when {
                log?.status == IntakeStatus.TAKEN -> DoseStatus.TAKEN
                log?.status == IntakeStatus.SKIPPED -> DoseStatus.SKIPPED
                snooze != null && snooze.remindAt.isAfter(now) -> DoseStatus.SNOOZED
                now.isBefore(effective) -> DoseStatus.UPCOMING
                now.isBefore(effective.plus(DUE_WINDOW)) -> DoseStatus.DUE
                else -> DoseStatus.OVERDUE
            }
    }
}

object Recurrence {
    fun occursOn(
        schedule: Schedule,
        date: LocalDate,
    ): Boolean {
        if (date.isBefore(schedule.startDate)) return false
        if (schedule.endDate != null && date.isAfter(schedule.endDate)) return false
        return when (schedule.recurrenceType) {
            RecurrenceType.DAILY -> true
            RecurrenceType.WEEKDAYS -> Weekdays.contains(schedule.weekdaysMask, date.dayOfWeek)
            RecurrenceType.INTERVAL -> ChronoUnit.DAYS.between(schedule.startDate, date) % schedule.intervalDays == 0L
            RecurrenceType.AS_NEEDED -> false
        }
    }
}
