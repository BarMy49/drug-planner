package pl.drugplanner.widget

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import pl.drugplanner.domain.EVENING
import pl.drugplanner.domain.IntakeStatus
import pl.drugplanner.domain.MORNING
import pl.drugplanner.domain.START
import pl.drugplanner.domain.Snooze
import pl.drugplanner.domain.WARSAW
import pl.drugplanner.domain.at
import pl.drugplanner.domain.input
import pl.drugplanner.domain.med
import pl.drugplanner.domain.slotSchedule
import pl.drugplanner.domain.taken
import java.time.LocalTime

class WidgetModelTest {
    private val day = START.plusDays(2)
    private val meds = listOf(med(1, "Apap"), med(2, "Magnez"), med(3, "Wit. D"))
    private val schedules =
        listOf(
            slotSchedule(id = 1, medicationId = 1, slot = MORNING),
            slotSchedule(id = 2, medicationId = 2, slot = EVENING),
            slotSchedule(id = 3, medicationId = 3, slot = EVENING),
        )

    @Test
    fun `groups remaining doses by slot and skips confirmed`() {
        val inp = input(meds, schedules, logs = listOf(taken(schedules[0], day, MORNING.time)))
        val state = WidgetModel.build(inp, at(day, 10), WARSAW)
        assertEquals(1, state.groups.size)
        assertEquals("Wieczór", state.next!!.label)
        assertEquals(listOf("Magnez", "Wit. D"), state.next!!.doses.map { it.medication.name })
        assertFalse(state.allDone)
    }

    @Test
    fun `overdue group is flagged`() {
        val state = WidgetModel.build(input(meds, schedules), at(day, 10), WARSAW)
        assertTrue(state.groups.first().hasOverdue)
        assertFalse(state.groups.last().hasOverdue)
    }

    @Test
    fun `snoozed doses stay on the widget`() {
        val snooze = Snooze(1, day, MORNING.time, at(day, 8, 15))
        val state = WidgetModel.build(input(meds, schedules, snoozes = listOf(snooze)), at(day, 8, 5), WARSAW)
        assertEquals(3, state.groups.sumOf { it.doses.size })
    }

    @Test
    fun `all done shows first dose tomorrow`() {
        val logs =
            listOf(
                taken(schedules[0], day, MORNING.time),
                taken(schedules[1], day, EVENING.time),
                taken(schedules[2], day, EVENING.time, IntakeStatus.SKIPPED),
            )
        val state = WidgetModel.build(input(meds, schedules, logs = logs), at(day, 20), WARSAW)
        assertTrue(state.allDone)
        assertTrue(state.hadDosesToday)
        assertEquals(LocalTime.of(8, 0), state.tomorrowFirst)
    }

    @Test
    fun `after midnight the widget shows the new day`() {
        val logs = schedules.map { taken(it, day, MORNING.time) }
        val before = WidgetModel.build(input(meds, schedules, logs = logs), at(day, 23, 59), WARSAW)
        val after = WidgetModel.build(input(meds, schedules, logs = logs), at(day.plusDays(1), 0, 0), WARSAW)
        assertTrue(before.allDone)
        assertEquals(day.plusDays(1), after.date)
        assertEquals(3, after.groups.sumOf { it.doses.size })
    }

    @Test
    fun `no schedules means nothing today and no tomorrow`() {
        val state = WidgetModel.build(input(meds, emptyList()), at(day, 9), WARSAW)
        assertTrue(state.allDone)
        assertFalse(state.hadDosesToday)
        assertNull(state.tomorrowFirst)
    }
}
