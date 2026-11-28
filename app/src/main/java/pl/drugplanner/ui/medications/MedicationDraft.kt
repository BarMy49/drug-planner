package pl.drugplanner.ui.medications

import pl.drugplanner.domain.Medication
import pl.drugplanner.domain.MedicationForm
import pl.drugplanner.domain.MedicationKind
import java.time.Instant

/** Edytowalne dane leku w formularzu (kreator i edycja). */
data class MedicationDraft(
    val name: String = "",
    val substance: String = "",
    val strength: String = "",
    val form: MedicationForm = MedicationForm.TABLET,
    val unit: String = "",
    val kind: MedicationKind = MedicationKind.MEDICINE,
    val color: Int = 0,
    val notes: String = "",
    val trackStock: Boolean = true,
    val initialStockText: String = "",
    val thresholdText: String = Medication.DEFAULT_LOW_STOCK_THRESHOLD_DAYS.toString(),
    val catalogProductId: String? = null,
    val catalogEan: String? = null,
) {
    val isDetailsValid: Boolean get() = name.isNotBlank() && unit.isNotBlank()

    val threshold: Int? get() = thresholdText.toIntOrNull()?.takeIf { it in 0..365 }

    fun toMedication(
        id: Long = 0,
        createdAt: Instant = Instant.EPOCH,
        stock: Double = 0.0,
        archived: Boolean = false,
    ) = Medication(
        id = id,
        name = name.trim(),
        substance = substance.trim().ifEmpty { null },
        strength = strength.trim().ifEmpty { null },
        form = form,
        unit = unit.trim(),
        kind = kind,
        stockQuantity = stock,
        trackStock = trackStock,
        lowStockThresholdDays = threshold ?: Medication.DEFAULT_LOW_STOCK_THRESHOLD_DAYS,
        color = color,
        notes = notes.trim().ifEmpty { null },
        catalogProductId = catalogProductId,
        catalogEan = catalogEan,
        isArchived = archived,
        createdAt = createdAt,
    )

    companion object {
        fun from(m: Medication) =
            MedicationDraft(
                name = m.name,
                substance = m.substance.orEmpty(),
                strength = m.strength.orEmpty(),
                form = m.form,
                unit = m.unit,
                kind = m.kind,
                color = m.color,
                notes = m.notes.orEmpty(),
                trackStock = m.trackStock,
                thresholdText = m.lowStockThresholdDays.toString(),
                catalogProductId = m.catalogProductId,
                catalogEan = m.catalogEan,
            )
    }
}
