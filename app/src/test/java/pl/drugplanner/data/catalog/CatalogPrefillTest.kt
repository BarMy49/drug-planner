package pl.drugplanner.data.catalog

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import pl.drugplanner.domain.MedicationForm
import pl.drugplanner.ui.medications.CatalogPrefill
import pl.drugplanner.ui.medications.MedicationDraft
import java.util.Locale

class CatalogPrefillTest {
    private val product = CatalogProduct("T1", "Testoprofen", "Ibuprofenum", "200 mg", "Tabletki powlekane", null, "OTC", "PL")
    private val pack = CatalogPack("5909990733828", "T1", 20.0, "tabl.", "20 tabl.")

    @Test
    fun `scan fills name, strength, form and initial stock`() {
        val draft = CatalogPrefill.apply(MedicationDraft(), CatalogMatch(product, pack), { "szt." }, Locale.forLanguageTag("pl"))
        assertEquals("Testoprofen", draft.name)
        assertEquals("Ibuprofenum", draft.substance)
        assertEquals("200 mg", draft.strength)
        assertEquals(MedicationForm.TABLET, draft.form)
        assertEquals("tabl.", draft.unit)
        assertEquals("20", draft.initialStockText)
        assertTrue(draft.trackStock)
        assertEquals("T1", draft.catalogProductId)
        assertEquals("5909990733828", draft.catalogEan)
    }

    @Test
    fun `product without pack keeps previous stock and uses form unit`() {
        val draft =
            CatalogPrefill.apply(
                MedicationDraft(initialStockText = "7", trackStock = false),
                CatalogMatch(product.copy(form = "Syrop"), null),
                { if (it == MedicationForm.LIQUID) "ml" else "?" },
            )
        assertEquals(MedicationForm.LIQUID, draft.form)
        assertEquals("ml", draft.unit)
        assertEquals("7", draft.initialStockText)
    }

    @Test
    fun `form keywords`() {
        assertEquals(MedicationForm.CAPSULE, CatalogPrefill.formOf("Kapsułki twarde"))
        assertEquals(MedicationForm.DROPS, CatalogPrefill.formOf("Krople do oczu, roztwór"))
        assertEquals(MedicationForm.SACHET, CatalogPrefill.formOf("Granulat w saszetce"))
        assertEquals(MedicationForm.INJECTION, CatalogPrefill.formOf("Roztwór do wstrzykiwań"))
        assertEquals(MedicationForm.LIQUID, CatalogPrefill.formOf("Zawiesina doustna"))
        assertEquals(MedicationForm.OTHER, CatalogPrefill.formOf("Maść"))
        assertEquals(MedicationForm.OTHER, CatalogPrefill.formOf(null))
    }
}
