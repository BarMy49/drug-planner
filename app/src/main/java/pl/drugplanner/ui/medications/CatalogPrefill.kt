package pl.drugplanner.ui.medications

import pl.drugplanner.data.catalog.CatalogMatch
import pl.drugplanner.data.catalog.CatalogText
import pl.drugplanner.domain.MedicationForm
import pl.drugplanner.ui.common.Amounts
import java.util.Locale

/** Wypełnienie formularza danymi z katalogu (nazwa, moc, postać, wielkość opakowania jako zapas początkowy). */
object CatalogPrefill {
    private val FORM_KEYWORDS =
        listOf(
            MedicationForm.CAPSULE to listOf("kaps"),
            MedicationForm.TABLET to listOf("tablet", "drazet", "pastyl"),
            MedicationForm.DROPS to listOf("krople"),
            MedicationForm.SACHET to listOf("saszet", "granulat", "proszek"),
            MedicationForm.INJECTION to listOf("wstrzyk", "iniekc", "infuzj", "ampul"),
            MedicationForm.LIQUID to listOf("syrop", "roztwor", "zawiesin", "plyn", "emulsj"),
        )

    /** Postać z opisu w rejestrze (np. „Tabletki powlekane”). Nieznany opis daje OTHER. */
    fun formOf(text: String?): MedicationForm {
        val normalized = text?.let(CatalogText::normalize).orEmpty()
        if (normalized.isEmpty()) return MedicationForm.OTHER
        return FORM_KEYWORDS.firstOrNull { (_, keys) -> keys.any { normalized.contains(it) } }?.first ?: MedicationForm.OTHER
    }

    fun apply(
        draft: MedicationDraft,
        match: CatalogMatch,
        unitFor: (MedicationForm) -> String,
        locale: Locale = Locale.getDefault(),
    ): MedicationDraft {
        val product = match.product
        val form = formOf(product.form)
        val packSize = match.pack?.packSize?.takeIf { it > 0 }
        return draft.copy(
            name = product.name,
            substance = product.commonName.orEmpty(),
            strength = product.strength.orEmpty(),
            form = form,
            unit = match.pack?.packUnit?.takeIf { it.isNotBlank() } ?: unitFor(form),
            trackStock = draft.trackStock || packSize != null,
            initialStockText = packSize?.let { Amounts.format(it, locale) } ?: draft.initialStockText,
            catalogProductId = product.id,
            catalogEan = match.pack?.ean ?: draft.catalogEan,
        )
    }
}
