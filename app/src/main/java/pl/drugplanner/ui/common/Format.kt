package pl.drugplanner.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import pl.drugplanner.R
import pl.drugplanner.domain.MealRelation
import pl.drugplanner.domain.MedicationForm
import pl.drugplanner.domain.MedicationKind
import pl.drugplanner.domain.RecurrenceType
import pl.drugplanner.domain.Schedule
import pl.drugplanner.domain.Weekdays
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

object Amounts {
    fun format(
        value: Double,
        locale: Locale = Locale.getDefault(),
    ): String =
        NumberFormat
            .getNumberInstance(locale)
            .apply {
                maximumFractionDigits = 3
                minimumFractionDigits = 0
            }.format(value)

    /** Przyjmuje przecinek i kropkę jako separator dziesiętny. Zwraca null dla niepoprawnych wartości. */
    fun parse(text: String): Double? =
        text
            .trim()
            .replace(',', '.')
            .replace(" ", "")
            .toDoubleOrNull()
            ?.takeIf { it.isFinite() }
}

val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

fun LocalTime.formatted(): String = format(TIME_FORMAT)

@Composable
fun currentLocale(): Locale = LocalConfiguration.current.locales[0]

@Composable
fun formatAmount(value: Double): String = Amounts.format(value, currentLocale())

@Composable
fun formLabel(form: MedicationForm): String =
    stringResource(
        when (form) {
            MedicationForm.TABLET -> R.string.form_tablet
            MedicationForm.CAPSULE -> R.string.form_capsule
            MedicationForm.LIQUID -> R.string.form_liquid
            MedicationForm.DROPS -> R.string.form_drops
            MedicationForm.SACHET -> R.string.form_sachet
            MedicationForm.INJECTION -> R.string.form_injection
            MedicationForm.OTHER -> R.string.form_other
        },
    )

/** Domyślna jednostka wyświetlana dla postaci leku. */
fun defaultUnitRes(form: MedicationForm): Int =
    when (form) {
        MedicationForm.TABLET -> R.string.unit_tablet
        MedicationForm.CAPSULE -> R.string.unit_capsule
        MedicationForm.LIQUID -> R.string.unit_ml
        MedicationForm.DROPS -> R.string.unit_drops
        MedicationForm.SACHET -> R.string.unit_sachet
        MedicationForm.INJECTION -> R.string.unit_piece
        MedicationForm.OTHER -> R.string.unit_piece
    }

val UNIT_OPTIONS =
    listOf(R.string.unit_tablet, R.string.unit_capsule, R.string.unit_ml, R.string.unit_drops, R.string.unit_sachet, R.string.unit_piece)

@Composable
fun kindLabel(kind: MedicationKind): String =
    stringResource(if (kind == MedicationKind.MEDICINE) R.string.kind_medicine else R.string.kind_supplement)

@Composable
fun mealNote(
    relation: MealRelation,
    offsetMinutes: Int,
): String? =
    when (relation) {
        MealRelation.NONE -> null
        MealRelation.WITH -> stringResource(R.string.meal_with)
        MealRelation.BEFORE ->
            if (offsetMinutes > 0) stringResource(R.string.meal_before_minutes, offsetMinutes) else stringResource(R.string.meal_before)
        MealRelation.AFTER ->
            if (offsetMinutes > 0) stringResource(R.string.meal_after_minutes, offsetMinutes) else stringResource(R.string.meal_after)
    }

@Composable
fun weekdayShort(day: DayOfWeek): String = day.getDisplayName(TextStyle.SHORT_STANDALONE, currentLocale())

@Composable
fun recurrenceLabel(schedule: Schedule): String =
    when (schedule.recurrenceType) {
        RecurrenceType.DAILY -> stringResource(R.string.recurrence_daily)
        RecurrenceType.AS_NEEDED -> stringResource(R.string.recurrence_as_needed)
        RecurrenceType.INTERVAL ->
            if (schedule.intervalDays == 1) {
                stringResource(R.string.recurrence_daily)
            } else {
                pluralStringResource(R.plurals.every_n_days, schedule.intervalDays, schedule.intervalDays)
            }
        RecurrenceType.WEEKDAYS ->
            DayOfWeek.entries
                .filter { Weekdays.contains(schedule.weekdaysMask, it) }
                .map { weekdayShort(it) }
                .joinToString(", ")
    }

/** Paleta kolorów leków (ARGB). Indeks 0 = brak koloru. */
val MEDICATION_COLORS =
    listOf(
        0x00000000,
        0xFF2E6B5E.toInt(),
        0xFF3F51B5.toInt(),
        0xFFC2185B.toInt(),
        0xFFF57C00.toInt(),
        0xFF7B1FA2.toInt(),
        0xFF0288D1.toInt(),
        0xFF689F38.toInt(),
    )
