package pl.drugplanner.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

class DoseCalculatorTest {
    private val calc = DoseCalculator()
    private val day = START.plusDays(3)

    @Nested
    inner class MealOffsets {
        @Test
        fun `30 min before meal in morning slot gives 07_30`() {
            val s = slotSchedule(meal = MealRelation.BEFORE, offset = 30)
            val dose = calc.dosesFor(day, input(schedules = listOf(s)), at(day, 6), WARSAW).single()
            assertEquals(LocalTime.of(8, 0), dose.plannedTime)
            assertEquals(day.atTime(7, 30), dose.effectiveTime)
            assertEquals(at(day, 7, 30), dose.effectiveInstant)
        }

        @Test
        fun `after meal adds offset, with meal and none keep slot time`() {
            val after = slotSchedule(id = 1, slot = NOON, meal = MealRelation.AFTER, offset = 45)
            val with = slotSchedule(id = 2, slot = NOON, meal = MealRelation.WITH, offset = 45)
            val none = slotSchedule(id = 3, slot = NOON, meal = MealRelation.NONE, offset = 45)
            val doses = calc.dosesFor(day, input(schedules = listOf(after, with, none)), at(day, 6), WARSAW)
            val times = doses.associate { it.schedule.id to it.effectiveTime.toLocalTime() }
            assertEquals(LocalTime.of(13, 45), times[1])
            assertEquals(LocalTime.of(13, 0), times[2])
            assertEquals(LocalTime.of(13, 0), times[3])
        }

        @Test
        fun `exact time ignores meal offset`() {
            val s = exactSchedule(time = LocalTime.of(9, 15), meal = MealRelation.BEFORE, offset = 30)
            val dose = calc.dosesFor(day, input(schedules = listOf(s)), at(day, 6), WARSAW).single()
            assertEquals(day.atTime(9, 15), dose.effectiveTime)
        }

        @Test
        fun `offset may cross midnight and dose stays on its planned date`() {
            val s = slotSchedule(slot = BEDTIME, meal = MealRelation.AFTER, offset = 150)
            val dose = calc.dosesFor(day, input(schedules = listOf(s)), at(day, 6), WARSAW).single()
            assertEquals(day, dose.plannedDate)
            assertEquals(day.plusDays(1).atTime(0, 30), dose.effectiveTime)
        }

        @Test
        fun `edited slot time moves the dose`() {
            val s = slotSchedule()
            val edited = listOf(MORNING.copy(time = LocalTime.of(6, 45))) + SLOTS.drop(1)
            val dose = calc.dosesFor(day, input(schedules = listOf(s), slots = edited), at(day, 5), WARSAW).single()
            assertEquals(LocalTime.of(6, 45), dose.effectiveTime.toLocalTime())
        }
    }

    @Nested
    inner class Filtering {
        @Test
        fun `inactive schedules, archived medications and missing slots are skipped`() {
            val schedules =
                listOf(
                    slotSchedule(id = 1, medicationId = 1),
                    slotSchedule(id = 2, medicationId = 1, active = false),
                    slotSchedule(id = 3, medicationId = 2),
                    slotSchedule(id = 4, medicationId = 1).copy(slotId = 99),
                    slotSchedule(id = 5, medicationId = 404),
                )
            val meds = listOf(med(1), med(2, archived = true))
            val doses = calc.dosesFor(day, input(meds, schedules), at(day, 6), WARSAW)
            assertEquals(listOf(1L), doses.map { it.schedule.id })
        }

        @Test
        fun `doses are sorted by effective time then name`() {
            val meds = listOf(med(1, "Zyrtec"), med(2, "Apap"), med(3, "Magnez"))
            val schedules =
                listOf(
                    slotSchedule(id = 1, medicationId = 1, slot = EVENING),
                    slotSchedule(id = 2, medicationId = 2, slot = EVENING),
                    slotSchedule(id = 3, medicationId = 3, slot = MORNING),
                )
            val doses = calc.dosesFor(day, input(meds, schedules), at(day, 6), WARSAW)
            assertEquals(listOf("Magnez", "Apap", "Zyrtec"), doses.map { it.medication.name })
        }

        @Test
        fun `two schedules for one medication give two doses`() {
            val schedules = listOf(slotSchedule(id = 1, slot = MORNING), slotSchedule(id = 2, slot = EVENING, dose = 0.5))
            val doses = calc.dosesFor(day, input(schedules = schedules), at(day, 6), WARSAW)
            assertEquals(listOf(1.0, 0.5), doses.map { it.amount })
        }
    }

    @Nested
    inner class Statuses {
        private val s = slotSchedule() // 08:00

        private fun statusAt(
            h: Int,
            m: Int = 0,
            logs: List<IntakeLog> = emptyList(),
            snoozes: List<Snooze> = emptyList(),
        ) = calc
            .dosesFor(day, input(schedules = listOf(s), logs = logs, snoozes = snoozes), at(day, h, m), WARSAW)
            .single()
            .status

        @Test
        fun `upcoming before effective time`() = assertEquals(DoseStatus.UPCOMING, statusAt(7, 59))

        @Test
        fun `due from effective time`() = assertEquals(DoseStatus.DUE, statusAt(8, 0))

        @Test
        fun `due until 60 minutes after`() = assertEquals(DoseStatus.DUE, statusAt(8, 59))

        @Test
        fun `overdue after 60 minutes`() = assertEquals(DoseStatus.OVERDUE, statusAt(9, 0))

        @Test
        fun `overdue until end of day and never auto skipped`() = assertEquals(DoseStatus.OVERDUE, statusAt(23, 59))

        @Test
        fun `previous day unconfirmed dose stays overdue`() {
            val dose = calc.dosesFor(day, input(schedules = listOf(s)), at(day.plusDays(2), 10), WARSAW).single()
            assertEquals(DoseStatus.OVERDUE, dose.status)
        }

        @Test
        fun `taken and skipped come from logs`() {
            assertEquals(DoseStatus.TAKEN, statusAt(7, logs = listOf(taken(s, day, MORNING.time))))
            assertEquals(
                DoseStatus.SKIPPED,
                statusAt(9, logs = listOf(taken(s, day, MORNING.time, IntakeStatus.SKIPPED))),
            )
        }

        @Test
        fun `log from another day does not count`() {
            assertEquals(DoseStatus.OVERDUE, statusAt(10, logs = listOf(taken(s, day.minusDays(1), MORNING.time))))
        }

        @Test
        fun `log matches even after slot time was edited`() {
            assertEquals(DoseStatus.TAKEN, statusAt(10, logs = listOf(taken(s, day, LocalTime.of(7, 0)))))
        }

        @Test
        fun `snoozed until remindAt then due or overdue again`() {
            val snooze = Snooze(s.id, day, MORNING.time, at(day, 8, 15))
            assertEquals(DoseStatus.SNOOZED, statusAt(8, 5, snoozes = listOf(snooze)))
            assertEquals(DoseStatus.DUE, statusAt(8, 15, snoozes = listOf(snooze)))
        }

        @Test
        fun `taken wins over snooze`() {
            val snooze = Snooze(s.id, day, MORNING.time, at(day, 8, 15))
            assertEquals(
                DoseStatus.TAKEN,
                statusAt(8, 5, logs = listOf(taken(s, day, MORNING.time)), snoozes = listOf(snooze)),
            )
        }
    }

    @Nested
    inner class Reminders {
        private val s = slotSchedule() // 08:00

        private fun dose(
            now: java.time.Instant,
            snoozes: List<Snooze> = emptyList(),
            logs: List<IntakeLog> = emptyList(),
            c: DoseCalculator = calc,
        ) = c.dosesFor(day, input(schedules = listOf(s), snoozes = snoozes, logs = logs), now, WARSAW).single()

        @Test
        fun `default re-reminders every 15 min, max 3 times`() {
            val times = calc.reminderTimes(dose(at(day, 7)))
            assertEquals(listOf(at(day, 8), at(day, 8, 15), at(day, 8, 30), at(day, 8, 45)), times)
        }

        @Test
        fun `re-reminders are configurable`() {
            val c = DoseCalculator(ReminderSettings(repeatIntervalMinutes = 10, maxRepeats = 1))
            assertEquals(listOf(at(day, 8), at(day, 8, 10)), c.reminderTimes(dose(at(day, 7), c = c)))
        }

        @Test
        fun `zero repeats leaves only the first reminder`() {
            val c = DoseCalculator(ReminderSettings(maxRepeats = 0))
            assertEquals(listOf(at(day, 8)), c.reminderTimes(dose(at(day, 7), c = c)))
        }

        @Test
        fun `snooze restarts reminders from remindAt`() {
            val snooze = Snooze(s.id, day, MORNING.time, at(day, 8, 20))
            val times = calc.reminderTimes(dose(at(day, 8, 5), snoozes = listOf(snooze)))
            assertEquals(at(day, 8, 20), times.first())
            assertEquals(at(day, 9, 5), times.last())
        }

        @Test
        fun `confirmed doses have no reminders`() {
            assertTrue(calc.reminderTimes(dose(at(day, 7), logs = listOf(taken(s, day, MORNING.time)))).isEmpty())
        }

        @Test
        fun `doses to notify fall within the lookback window`() {
            val inp = input(schedules = listOf(s))
            assertEquals(1, calc.dosesToNotify(at(day, 8), inp, WARSAW).size)
            assertEquals(1, calc.dosesToNotify(at(day, 8, 9), inp, WARSAW).size) // alarm spóźniony (setWindow)
            assertEquals(1, calc.dosesToNotify(at(day, 8, 15), inp, WARSAW).size) // ponowne przypomnienie
            assertTrue(calc.dosesToNotify(at(day, 7, 59), inp, WARSAW).isEmpty())
            assertTrue(calc.dosesToNotify(at(day, 9, 1), inp, WARSAW).isEmpty()) // po ostatnim przypomnieniu
        }

        @Test
        fun `already processed reminders are not repeated by an unrelated alarm`() {
            val inp = input(schedules = listOf(s))
            // Alarm o 08:00 pokazał dawkę; inny alarm o 08:05 (np. drzemka innego leku) nie powtarza go.
            assertTrue(calc.dosesToNotify(at(day, 8, 5), inp, WARSAW, lastProcessed = at(day, 8)).isEmpty())
            // Ponowne przypomnienie o 08:15 przychodzi normalnie.
            assertEquals(1, calc.dosesToNotify(at(day, 8, 15), inp, WARSAW, lastProcessed = at(day, 8, 5)).size)
        }

        @Test
        fun `stale or future lastProcessed falls back to lookback`() {
            val inp = input(schedules = listOf(s))
            assertEquals(1, calc.dosesToNotify(at(day, 8, 5), inp, WARSAW, lastProcessed = at(day, 3)).size)
            // Zegar cofnięty ręcznie: lastProcessed w przyszłości.
            assertEquals(1, calc.dosesToNotify(at(day, 8, 5), inp, WARSAW, lastProcessed = at(day, 12)).size)
        }
    }

    @Nested
    inner class NextTrigger {
        private val stockCheck = MORNING.time

        @Test
        fun `next unconfirmed dose`() {
            val inp = input(schedules = listOf(slotSchedule(slot = NOON)))
            assertEquals(at(day, 13), calc.nextTriggerTime(at(day, 10), inp, WARSAW, stockCheck))
        }

        @Test
        fun `stock check when earlier than doses`() {
            val inp = input(schedules = listOf(slotSchedule(slot = NOON)))
            assertEquals(at(day, 8), calc.nextTriggerTime(at(day, 7), inp, WARSAW, stockCheck))
        }

        @Test
        fun `trigger is strictly after now`() {
            val inp = input(schedules = listOf(slotSchedule(slot = NOON)))
            assertEquals(at(day, 13, 15), calc.nextTriggerTime(at(day, 13), inp, WARSAW, stockCheck))
        }

        @Test
        fun `re-reminder for overdue dose`() {
            val inp = input(schedules = listOf(slotSchedule()))
            assertEquals(at(day, 8, 30), calc.nextTriggerTime(at(day, 8, 20), inp, WARSAW, stockCheck))
        }

        @Test
        fun `snooze is a trigger`() {
            val s = slotSchedule()
            val inp = input(schedules = listOf(s), snoozes = listOf(Snooze(s.id, day, MORNING.time, at(day, 8, 7))))
            assertEquals(at(day, 8, 7), calc.nextTriggerTime(at(day, 8, 1), inp, WARSAW, stockCheck))
        }

        @Test
        fun `midnight when everything is done`() {
            val s = slotSchedule()
            val inp = input(schedules = listOf(s), logs = listOf(taken(s, day, MORNING.time)))
            assertEquals(day.plusDays(1).atStartOfDay(WARSAW).toInstant(), calc.nextTriggerTime(at(day, 9), inp, WARSAW, stockCheck))
        }

        @Test
        fun `midnight when there are no schedules`() {
            val inp = input(schedules = emptyList())
            assertEquals(day.plusDays(1).atStartOfDay(WARSAW).toInstant(), calc.nextTriggerTime(at(day, 9), inp, WARSAW, null))
        }

        @Test
        fun `tomorrow dose shifted before midnight is found`() {
            val earlySlot = TimeSlot(9, "Nocna", LocalTime.of(0, 10), 9)
            val s = slotSchedule(slot = earlySlot, meal = MealRelation.BEFORE, offset = 30)
            val inp = input(schedules = listOf(s), slots = listOf(earlySlot))
            assertEquals(at(day, 23, 40), calc.nextTriggerTime(at(day, 23), inp, WARSAW, null))
        }

        @Test
        fun `yesterday re-reminders after midnight are found`() {
            val late = TimeSlot(9, "Późno", LocalTime.of(23, 50), 9)
            val inp = input(schedules = listOf(slotSchedule(slot = late)), slots = listOf(late))
            assertEquals(at(day.plusDays(1), 0, 5), calc.nextTriggerTime(at(day.plusDays(1), 0, 0), inp, WARSAW, null))
        }
    }

    @Nested
    inner class DaylightSaving {
        private val springForward = java.time.LocalDate.of(2027, 3, 28)
        private val fallBack = java.time.LocalDate.of(2027, 10, 31)

        @Test
        fun `nonexistent 02_30 on 28 March 2027 moves forward to 03_30 CEST`() {
            val s = exactSchedule(time = LocalTime.of(2, 30))
            val dose = calc.dosesFor(springForward, input(schedules = listOf(s)), at(springForward, 0), WARSAW).single()
            assertEquals(java.time.Instant.parse("2027-03-28T01:30:00Z"), dose.effectiveInstant)
            assertEquals(LocalTime.of(3, 30), dose.effectiveInstant.atZone(WARSAW).toLocalTime())
        }

        @Test
        fun `ambiguous 02_30 on 31 October 2027 uses the earlier instant`() {
            val s = exactSchedule(time = LocalTime.of(2, 30))
            val dose = calc.dosesFor(fallBack, input(schedules = listOf(s)), at(fallBack, 0), WARSAW).single()
            assertEquals(java.time.Instant.parse("2027-10-31T00:30:00Z"), dose.effectiveInstant)
        }

        @Test
        fun `wall clock doses keep local hour across DST`() {
            val s = slotSchedule(start = springForward.minusDays(1))
            val before = calc.dosesFor(springForward.minusDays(1), input(schedules = listOf(s)), at(springForward, 0), WARSAW).single()
            val after = calc.dosesFor(springForward, input(schedules = listOf(s)), at(springForward, 0), WARSAW).single()
            assertEquals(java.time.Instant.parse("2027-03-27T07:00:00Z"), before.effectiveInstant)
            assertEquals(java.time.Instant.parse("2027-03-28T06:00:00Z"), after.effectiveInstant)
        }

        @Test
        fun `spring forward day has 23 hours and next midnight is correct`() {
            val now = at(springForward, 1)
            assertEquals(java.time.Instant.parse("2027-03-28T22:00:00Z"), DoseCalculator.nextMidnight(now, WARSAW))
        }

        @Test
        fun `fall back day re-reminders keep real 15 minute spacing`() {
            val s = exactSchedule(time = LocalTime.of(2, 30))
            val dose = calc.dosesFor(fallBack, input(schedules = listOf(s)), at(fallBack, 0), WARSAW).single()
            val times = calc.reminderTimes(dose)
            assertEquals(java.time.Duration.ofMinutes(45), java.time.Duration.between(times.first(), times.last()))
        }

        @Test
        fun `next trigger before the gap on spring forward night`() {
            val s = exactSchedule(time = LocalTime.of(2, 30))
            val inp = input(schedules = listOf(s))
            assertEquals(
                java.time.Instant.parse("2027-03-28T01:30:00Z"),
                calc.nextTriggerTime(at(springForward, 1, 30), inp, WARSAW, null),
            )
        }
    }

    @Nested
    inner class ZoneChange {
        @Test
        fun `doses follow local wall clock in the new zone`() {
            val newYork = ZoneId.of("America/New_York")
            val s = slotSchedule()
            val dose = calc.dosesFor(day, input(schedules = listOf(s)), at(day, 5, zone = newYork), newYork).single()
            assertEquals(LocalDateTime.of(day, LocalTime.of(8, 0)).atZone(newYork).toInstant(), dose.effectiveInstant)
        }

        @Test
        fun `status is evaluated against the new zone`() {
            val tokyo = ZoneId.of("Asia/Tokyo")
            val s = slotSchedule()
            // 08:30 w Tokio to 00:30 w Warszawie: w Tokio dawka jest DUE.
            val now = at(day, 8, 30, zone = tokyo)
            assertEquals(DoseStatus.DUE, calc.dosesFor(day, input(schedules = listOf(s)), now, tokyo).single().status)
            assertEquals(DoseStatus.UPCOMING, calc.dosesFor(day, input(schedules = listOf(s)), now, WARSAW).single().status)
        }
    }

    @Test
    fun `no doses means null-safe empty list`() {
        assertTrue(calc.dosesFor(day, input(schedules = emptyList()), at(day, 8), WARSAW).isEmpty())
        assertNull(calc.dosesFor(day, input(schedules = listOf(slotSchedule())), at(day, 8), WARSAW).single().log)
    }
}
