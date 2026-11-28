package pl.drugplanner.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.THURSDAY
import java.time.Instant

class SupplyCalculatorTest {
    private val today = START.plusDays(10)

    @Test
    fun `daily usage sums active schedules with frequency`() {
        val schedules =
            listOf(
                slotSchedule(id = 1, dose = 1.0),
                slotSchedule(id = 2, dose = 0.5, slot = EVENING),
                slotSchedule(id = 3, dose = 2.0, recurrence = RecurrenceType.WEEKDAYS, weekdays = Weekdays.maskOf(MONDAY, THURSDAY)),
                slotSchedule(id = 4, dose = 3.0, recurrence = RecurrenceType.INTERVAL, interval = 3),
                slotSchedule(id = 5, dose = 5.0, recurrence = RecurrenceType.AS_NEEDED),
                slotSchedule(id = 6, dose = 9.0, active = false),
                slotSchedule(id = 7, dose = 9.0, end = today.minusDays(1)),
            )
        assertEquals(1.0 + 0.5 + 2.0 * 2 / 7 + 1.0, SupplyCalculator.averageDailyUsage(schedules, today), 1e-9)
    }

    @Test
    fun `days of supply is floored`() {
        assertEquals(6, SupplyCalculator.daysOfSupply(10.0, 1.5))
        assertEquals(20, SupplyCalculator.daysOfSupply(10.0, 0.5))
    }

    @Test
    fun `interval thirds do not lose a day to rounding`() {
        assertEquals(3, SupplyCalculator.daysOfSupply(1.0, 1.0 / 3))
    }

    @Test
    fun `zero usage gives no forecast`() {
        assertNull(SupplyCalculator.daysOfSupply(10.0, 0.0))
    }

    @Test
    fun `negative or empty stock gives zero days`() {
        assertEquals(0, SupplyCalculator.daysOfSupply(-1.0, 1.0))
        assertEquals(0, SupplyCalculator.daysOfSupply(0.0, 1.0))
    }

    @Test
    fun `low stock threshold is inclusive`() {
        assertTrue(SupplyCalculator.isLowStock(7, 7))
        assertFalse(SupplyCalculator.isLowStock(8, 7))
        assertFalse(SupplyCalculator.isLowStock(null, 7))
    }

    @Test
    fun `forecast for medication`() {
        val m = med(stock = 14.0)
        val f = SupplyCalculator.forecast(m, listOf(slotSchedule(dose = 1.0), slotSchedule(id = 2, slot = EVENING)), today)
        assertEquals(2.0, f.dailyUsage)
        assertEquals(7, f.daysOfSupply)
        assertTrue(f.isLow)
    }

    @Test
    fun `forecast ignores other medications and untracked stock`() {
        val f = SupplyCalculator.forecast(med(stock = 100.0), listOf(slotSchedule(medicationId = 2)), today)
        assertNull(f.daysOfSupply)
        assertFalse(f.isLow)
        val untracked = SupplyCalculator.forecast(med(stock = 1.0, trackStock = false), listOf(slotSchedule()), today)
        assertNull(untracked.daysOfSupply)
        assertFalse(untracked.isLow)
    }

    @Test
    fun `low stock notification at most once a day`() {
        assertTrue(SupplyCalculator.shouldNotifyLowStock(true, null, today))
        assertTrue(SupplyCalculator.shouldNotifyLowStock(true, today.minusDays(1), today))
        assertFalse(SupplyCalculator.shouldNotifyLowStock(true, today, today))
        assertFalse(SupplyCalculator.shouldNotifyLowStock(false, null, today))
    }

    @Test
    fun `intake and undo restore stock exactly`() {
        val afterIntake = StockMath.apply(10.0, StockMath.intakeDelta(1.0))
        assertEquals(9.0, afterIntake)
        assertEquals(10.0, StockMath.apply(afterIntake, StockMath.undoDelta(1.0)))
    }

    @Test
    fun `fractional doses do not drift`() {
        var stock = 10.0
        repeat(10) { stock = StockMath.apply(stock, StockMath.intakeDelta(0.1)) }
        assertEquals(9.0, stock)
        repeat(3) { stock = StockMath.apply(stock, StockMath.intakeDelta(0.25)) }
        assertEquals(8.25, stock)
    }

    @Test
    fun `correction sets target and ledger sums movements`() {
        val delta = StockMath.correctionDelta(8.25, 20.0)
        assertEquals(11.75, delta)
        val movements =
            listOf(
                StockMovement(medicationId = 1, delta = 30.0, reason = StockReason.REFILL, at = Instant.EPOCH),
                StockMovement(medicationId = 1, delta = -0.5, reason = StockReason.INTAKE, at = Instant.EPOCH),
                StockMovement(medicationId = 1, delta = 0.5, reason = StockReason.UNDO, at = Instant.EPOCH),
                StockMovement(medicationId = 1, delta = -1.5, reason = StockReason.CORRECTION, at = Instant.EPOCH),
            )
        assertEquals(28.5, StockMath.sum(0.0, movements))
    }
}
