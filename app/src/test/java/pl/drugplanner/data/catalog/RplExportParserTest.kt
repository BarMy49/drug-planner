package pl.drugplanner.data.catalog

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File
import java.time.LocalDate

/** Ten sam plik testowy co testy buildera w Pythonie, żeby oba odczyty eksportu dawały to samo. */
class RplExportParserTest {
    private val sample = File("../tools/catalog-builder/fixtures/rpl_sample.xml")

    private fun parse(xml: String): List<RplProduct> = buildList { RplExportParser.parse(xml.byteInputStream()) { add(it) } }

    private fun export(products: String) =
        """<produktyLecznicze stanNaDzien="2027-01-04" xmlns="http://rejestry.ezdrowie.gov.pl/rpl/eksport-danych-v6.0.0">""" +
            "$products</produktyLecznicze>"

    private val products = parse(sample.readText()).associateBy { it.id }

    @Test
    fun `maps fields and skips deleted packs`() {
        assertEquals(
            RplProduct(
                id = "900001",
                name = "Testoprofen",
                commonName = "Ibuprofenum",
                strength = "200 mg",
                form = "Tabletki powlekane",
                atc = "M01AE01",
                rxStatus = "OTC",
                isHuman = true,
                authorizationActive = true,
                packs = listOf(RplPack("05909990733828", 20.0, "tabl.", "20 tabl. w blistrze")),
            ),
            products["900001"],
        )
    }

    @Test
    fun `pack size comes from first unit with capacity`() {
        assertEquals(
            listOf(RplPack("5909990000012", 25.0, "ml", "10 amp.-strzyk. 2,5 ml + 1 igła")),
            products.getValue("900002").packs,
        )
    }

    @Test
    fun `authorization and kind`() {
        assertTrue(products.getValue("900002").authorizationActive)
        assertFalse(products.getValue("900003").authorizationActive) // data ważności przed stanNaDzien
        assertFalse(products.getValue("900004").authorizationActive)
        assertFalse(products.getValue("900005").isHuman)
    }

    @Test
    fun `missing values become null and unnamed products are skipped`() {
        val result = parse(export("""<produktLeczniczy id="1" nazwaProduktu="A" moc=" "/><produktLeczniczy id="2" nazwaProduktu=""/>"""))
        val only = result.single()
        assertEquals("1", only.id)
        assertNull(only.strength)
        assertNull(only.atc)
        assertNull(only.rxStatus)
    }

    @Test
    fun `header date comes before products and can stop reading`() {
        val stop = IllegalStateException("stop")
        val seen = mutableListOf<LocalDate>()
        val thrown =
            assertThrows(IllegalStateException::class.java) {
                RplExportParser.parse(sample.inputStream(), onHeader = {
                    seen += it
                    throw stop
                }) { error("Nie powinno być produktów") }
            }
        assertEquals(stop, thrown)
        assertEquals(listOf(LocalDate.of(2027, 1, 4)), seen)
    }

    @Test
    fun `rejects other formats, web pages and truncated files`() {
        listOf(
            """<?xml version="1.0"?><produktyLecznicze xmlns="urn:inna-wersja"/>""",
            """<!DOCTYPE html><html lang="pl"><body>Przerwa techniczna</body></html>""",
            sample.readText().substringBefore("</produktyLecznicze>"),
            "",
        ).forEach { xml -> assertThrows(RplFormatException::class.java, { parse(xml) }, xml.take(60)) }
    }
}
