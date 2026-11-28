package pl.drugplanner.reminders

import android.content.Context
import pl.drugplanner.R
import pl.drugplanner.domain.Dose
import pl.drugplanner.domain.MealRelation
import pl.drugplanner.ui.common.Amounts
import java.util.Locale

/** Teksty dawek poza Compose (powiadomienia, widget). */
object DoseText {
    fun locale(context: Context): Locale = context.resources.configuration.locales[0]

    fun mealNote(
        context: Context,
        relation: MealRelation,
        offset: Int,
    ): String? =
        when (relation) {
            MealRelation.NONE -> null
            MealRelation.WITH -> context.getString(R.string.meal_with)
            MealRelation.BEFORE ->
                if (offset >
                    0
                ) {
                    context.getString(R.string.meal_before_minutes, offset)
                } else {
                    context.getString(R.string.meal_before)
                }
            MealRelation.AFTER ->
                if (offset >
                    0
                ) {
                    context.getString(R.string.meal_after_minutes, offset)
                } else {
                    context.getString(R.string.meal_after)
                }
        }

    fun amount(
        context: Context,
        dose: Dose,
    ): String = "${Amounts.format(dose.amount, locale(context))} ${dose.medication.unit}"

    fun title(dose: Dose): String = listOfNotNull(dose.medication.name, dose.medication.strength).joinToString(" ")

    /** „Apap 500 mg · 1 tabl. · 30 min przed jedzeniem”. */
    fun line(
        context: Context,
        dose: Dose,
    ): String =
        listOfNotNull(
            title(dose),
            amount(context, dose),
            mealNote(context, dose.schedule.mealRelation, dose.schedule.mealOffsetMinutes),
        ).joinToString(" · ")
}
