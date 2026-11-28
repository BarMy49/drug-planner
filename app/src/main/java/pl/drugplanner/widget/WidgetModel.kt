package pl.drugplanner.widget

import pl.drugplanner.domain.Dose
import pl.drugplanner.domain.DoseCalculator
import pl.drugplanner.domain.DoseStatus
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Grupa pozostałych dawek jednej pory (albo jednej konkretnej godziny). */
data class WidgetGroup(
    val label: String?,
    val time: LocalTime,
    val doses: List<Dose>,
) {
    val hasOverdue: Boolean get() = doses.any { it.status == DoseStatus.OVERDUE }
}

data class WidgetState(
    val date: LocalDate,
    /** Niepotwierdzone dawki na dziś (także odłożone), pogrupowane i ułożone według czasu. */
    val groups: List<WidgetGroup>,
    /** Czy dziś były jakiekolwiek zaplanowane dawki. */
    val hadDosesToday: Boolean,
    /** Godzina pierwszej jutrzejszej dawki, pokazywana gdy na dziś wszystko wzięte. */
    val tomorrowFirst: LocalTime?,
) {
    val allDone: Boolean get() = groups.isEmpty()

    val next: WidgetGroup? get() = groups.firstOrNull()
}

/** Czysta logika widgetu, niezależna od Glance (testowana jednostkowo). */
object WidgetModel {
    fun build(
        input: DoseCalculator.Input,
        now: Instant,
        zone: ZoneId,
        calculator: DoseCalculator = DoseCalculator(),
    ): WidgetState {
        val today = now.atZone(zone).toLocalDate()
        val doses = calculator.dosesFor(today, input, now, zone)
        val open = doses.filterNot { it.isConfirmed }
        val groups =
            open
                .groupBy { it.slot?.id?.let { id -> "s$id" } ?: "t${it.plannedTime}" }
                .values
                .map { WidgetGroup(it.first().slot?.label, it.first().plannedTime, it) }
                .sortedBy { g -> g.doses.minOf { it.effectiveInstant } }
        val tomorrowFirst =
            calculator
                .dosesFor(today.plusDays(1), input, now, zone)
                .minByOrNull { it.effectiveInstant }
                ?.effectiveTime
                ?.toLocalTime()
        return WidgetState(today, groups, doses.isNotEmpty(), tomorrowFirst)
    }
}
