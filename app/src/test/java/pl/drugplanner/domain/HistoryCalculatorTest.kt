package pl.drugplanner.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

class HistoryCalculatorTest {
    private val calc = HistoryCalculator()
    private val morning = slotSchedule(id = 1, slot = MORNING)
    private val evening = slotSchedule(id = 2, slot = EVENING)
    private var nextId = 1L

    private fun log(
        schedule: Schedule?,
        date: LocalDate?,
        status: IntakeStatus = IntakeStatus.TAKEN,
        medicationId: Long = 1,
        actedAt: java.time.Instant = at(date ?: START, 9),
        time: LocalTime? = schedule?.let { s -> SLOTS.first { it.id == s.slotId }.time },
    ) = IntakeLog(nextId++, medicationId, schedule?.id, date, time, status, 1.0, actedAt)

    private fun mark(
        date: LocalDate,
        logs: List<IntakeLog>,
        now: java.time.Instant = at(date.plusDays(1), 12),
    ) = calc.day(date, input(schedules = listOf(morning, evening), logs = logs), now, WARSAW).mark

    @Test
    fun `all taken`() {
        val d = START
        assertEquals(DayMark.ALL_TAKEN, mark(d, listOf(log(morning, d), log(evening, d))))
    }

    @Test
    fun `taken and skipped is partial`() {
        val d = START
        assertEquals(DayMark.PARTIAL, mark(d, listOf(log(morning, d), log(evening, d, IntakeStatus.SKIPPED))))
    }

    @Test
    fun `all skipped`() {
        val d = START
        val logs = listOf(log(morning, d, IntakeStatus.SKIPPED), log(evening, d, IntakeStatus.SKIPPED))
        assertEquals(DayMark.SKIPPED, mark(d, logs))
    }

    @Test
    fun `unconfirmed past dose is missed`() {
        val d = START
        assertEquals(DayMark.MISSED, mark(d, listOf(log(morning, d))))
    }

    @Test
    fun `today with dose still ahead is pending, past unconfirmed one already missed`() {
        val d = START
        assertEquals(DayMark.PENDING, mark(d, listOf(log(morning, d)), now = at(d, 12)))
        assertEquals(DayMark.MISSED, mark(d, emptyList(), now = at(d, 12)))
    }

    @Test
    fun `future days and days before schedule start have no mark`() {
        assertEquals(DayMark.NONE, mark(START.plusDays(5), emptyList(), now = at(START, 12)))
        assertEquals(DayMark.NONE, mark(START.minusDays(1), emptyList()))
    }

    @Test
    fun `as needed only day has no mark but lists the entry`() {
        val d = START.minusDays(1)
        val asNeeded = log(null, null, actedAt = at(d, 15))
        val day = calc.day(d, input(schedules = listOf(morning), logs = listOf(asNeeded)), at(START, 12), WARSAW)
        assertEquals(DayMark.NONE, day.mark)
        assertTrue(day.entries.single().asNeeded)
    }

    @Test
    fun `log of deleted schedule and of removed medication stays in history`() {
        val d = START
        val orphan = log(null, d, medicationId = 99, time = LocalTime.of(10, 0))
        val day =
            calc.day(
                d,
                input(schedules = listOf(morning), logs = listOf(log(morning, d), orphan)),
                at(d.plusDays(1), 12),
                WARSAW,
            )
        assertEquals(2, day.entries.size)
        val removed = day.entries.single { it.logId == orphan.id }
        assertNull(removed.medication)
        assertEquals(false, removed.asNeeded)
        assertEquals(DayMark.ALL_TAKEN, day.mark)
    }

    @Test
    fun `entries are sorted by time`() {
        val d = START
        val day =
            calc.day(d, input(schedules = listOf(evening, morning), logs = emptyList()), at(d.plusDays(1), 12), WARSAW)
        assertEquals(listOf(LocalTime.of(8, 0), LocalTime.of(19, 0)), day.entries.map { it.plannedTime })
        assertTrue(day.entries.all { it.status == HistoryStatus.MISSED })
    }

    @Test
    fun `month covers every day`() {
        val month = YearMonth.of(2027, 1)
        val marks = calc.month(month, input(schedules = listOf(morning), logs = emptyList()), at(START.plusDays(2), 12), WARSAW)
        assertEquals(31, marks.size)
        assertEquals(DayMark.NONE, marks[LocalDate.of(2027, 1, 3)])
        assertEquals(DayMark.MISSED, marks[START])
        assertEquals(DayMark.NONE, marks[LocalDate.of(2027, 1, 20)])
    }
}
