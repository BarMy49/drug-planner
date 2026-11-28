package pl.drugplanner.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SUNDAY
import java.time.DayOfWeek.WEDNESDAY

class RecurrenceTest {
    @Test
    fun `DAILY occurs every day from start date`() {
        val s = slotSchedule()
        assertFalse(Recurrence.occursOn(s, START.minusDays(1)))
        (0L..10L).forEach { assertTrue(Recurrence.occursOn(s, START.plusDays(it))) }
    }

    @Test
    fun `end date is inclusive`() {
        val s = slotSchedule(end = START.plusDays(2))
        assertTrue(Recurrence.occursOn(s, START.plusDays(2)))
        assertFalse(Recurrence.occursOn(s, START.plusDays(3)))
    }

    @Test
    fun `WEEKDAYS uses bit 0 as Monday`() {
        val mask = Weekdays.maskOf(MONDAY, WEDNESDAY, FRIDAY)
        assertEquals(0b0010101, mask)
        val s = slotSchedule(recurrence = RecurrenceType.WEEKDAYS, weekdays = mask)
        val week = (0L..6L).map { START.plusDays(it) }.filter { Recurrence.occursOn(s, it) }.map { it.dayOfWeek }
        assertEquals(listOf(MONDAY, WEDNESDAY, FRIDAY), week)
    }

    @Test
    fun `WEEKDAYS Sunday is bit 6`() {
        assertEquals(0b1000000, Weekdays.bit(SUNDAY))
        val s = slotSchedule(recurrence = RecurrenceType.WEEKDAYS, weekdays = Weekdays.bit(SUNDAY))
        assertTrue(Recurrence.occursOn(s, START.plusDays(6)))
        assertFalse(Recurrence.occursOn(s, START.plusDays(5)))
    }

    @Test
    fun `INTERVAL counts from start date`() {
        val s = slotSchedule(recurrence = RecurrenceType.INTERVAL, interval = 3)
        val days = (0L..9L).filter { Recurrence.occursOn(s, START.plusDays(it)) }
        assertEquals(listOf(0L, 3L, 6L, 9L), days)
    }

    @Test
    fun `INTERVAL never before start date`() {
        val s = slotSchedule(recurrence = RecurrenceType.INTERVAL, interval = 2)
        assertFalse(Recurrence.occursOn(s, START.minusDays(2)))
    }

    @Test
    fun `AS_NEEDED never produces planned doses`() {
        val s = slotSchedule(recurrence = RecurrenceType.AS_NEEDED)
        assertFalse(Recurrence.occursOn(s, START))
    }

    @Test
    fun `invalid schedules are rejected`() {
        assertThrows<IllegalArgumentException> { slotSchedule(dose = 0.0) }
        assertThrows<IllegalArgumentException> { slotSchedule(recurrence = RecurrenceType.INTERVAL, interval = 0) }
        assertThrows<IllegalArgumentException> { slotSchedule(end = START.minusDays(1)) }
        assertThrows<IllegalArgumentException> { slotSchedule(offset = -5) }
    }
}
