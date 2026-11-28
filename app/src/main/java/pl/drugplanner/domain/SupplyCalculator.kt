package pl.drugplanner.domain

import java.time.LocalDate
import kotlin.math.floor
import kotlin.math.roundToLong

/** Prognoza zapasu. Liczy tylko z harmonogramów, nie z historii przyjęć. */
object SupplyCalculator {
    /** Średnie dzienne zużycie z aktywnych harmonogramów (trwających w dniu [today]). */
    fun averageDailyUsage(
        schedules: List<Schedule>,
        today: LocalDate,
    ): Double =
        schedules
            .filter { it.isActive && (it.endDate == null || !it.endDate.isBefore(today)) }
            .sumOf { it.doseAmount * frequencyPerDay(it) }

    fun frequencyPerDay(schedule: Schedule): Double =
        when (schedule.recurrenceType) {
            RecurrenceType.DAILY -> 1.0
            RecurrenceType.WEEKDAYS -> Weekdays.count(schedule.weekdaysMask) / 7.0
            RecurrenceType.INTERVAL -> 1.0 / schedule.intervalDays
            RecurrenceType.AS_NEEDED -> 0.0
        }

    /** floor(stock / zużycie); null, gdy zużycie jest zerowe (brak prognozy). Ujemny zapas daje 0. */
    fun daysOfSupply(
        stock: Double,
        dailyUsage: Double,
    ): Int? {
        if (dailyUsage <= EPSILON) return null
        if (stock <= 0.0) return 0
        // Drobna tolerancja, żeby 1.0 / (1/3) nie dało 2.9999 → 2.
        return floor(stock / dailyUsage + EPSILON).toInt()
    }

    fun isLowStock(
        daysOfSupply: Int?,
        thresholdDays: Int,
    ): Boolean = daysOfSupply != null && daysOfSupply <= thresholdDays

    fun forecast(
        medication: Medication,
        schedules: List<Schedule>,
        today: LocalDate,
    ): SupplyForecast {
        val usage = averageDailyUsage(schedules.filter { it.medicationId == medication.id }, today)
        val days = if (medication.trackStock) daysOfSupply(medication.stockQuantity, usage) else null
        return SupplyForecast(
            dailyUsage = usage,
            daysOfSupply = days,
            isLow = medication.trackStock && isLowStock(days, medication.lowStockThresholdDays),
        )
    }

    /** Ostrzeżenie o niskim zapasie najwyżej raz dziennie na lek. */
    fun shouldNotifyLowStock(
        isLow: Boolean,
        lastNotifiedOn: LocalDate?,
        today: LocalDate,
    ): Boolean = isLow && (lastNotifiedOn == null || lastNotifiedOn.isBefore(today))

    private const val EPSILON = 1e-9
}

data class SupplyForecast(
    val dailyUsage: Double,
    val daysOfSupply: Int?,
    val isLow: Boolean,
)

/** Arytmetyka zapasu z zaokrągleniem do 0,001, żeby sumy ułamków (0,5 + 0,25 …) nie dryfowały. */
object StockMath {
    private const val SCALE = 1000.0

    fun round(value: Double): Double = (value * SCALE).roundToLong() / SCALE

    fun apply(
        stock: Double,
        delta: Double,
    ): Double = round(stock + delta)

    /** Ruch zapasu dla przyjęcia dawki (ujemny) i jego cofnięcia (dodatni). */
    fun intakeDelta(amount: Double): Double = -round(amount)

    fun undoDelta(amount: Double): Double = round(amount)

    /** Korekta ustawia zapas na podaną wartość; ruch to różnica. */
    fun correctionDelta(
        current: Double,
        target: Double,
    ): Double = round(target - current)

    fun sum(
        initial: Double,
        movements: List<StockMovement>,
    ): Double = movements.fold(initial) { acc, m -> apply(acc, m.delta) }
}
