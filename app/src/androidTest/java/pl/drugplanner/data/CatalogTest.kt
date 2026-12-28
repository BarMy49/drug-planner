package pl.drugplanner.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import pl.drugplanner.data.catalog.CatalogBuilder
import pl.drugplanner.data.catalog.CatalogDatabase
import pl.drugplanner.data.catalog.CatalogHttpException
import pl.drugplanner.data.catalog.CatalogSource
import pl.drugplanner.data.catalog.CatalogUpdateResult
import pl.drugplanner.data.catalog.CatalogUpdater
import pl.drugplanner.di.AppEntryPoint
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.SequenceInputStream

/** Budowanie katalogu z eksportu RPL, wyszukiwanie bez polskich znaków i po EAN, błąd nie psuje katalogu. */
@RunWith(AndroidJUnit4::class)
class CatalogTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val entryPoint = AppEntryPoint.get(context)
    private val store = entryPoint.catalogStore()
    private val repository = entryPoint.catalogRepository()
    private val settings = entryPoint.settingsRepository()

    private fun product(
        id: String,
        name: String,
        common: String = "",
        attributes: String = "",
        packs: String = "",
    ) = """<produktLeczniczy id="$id" nazwaProduktu="$name" nazwaPowszechnieStosowana="$common" moc="200 mg" """ +
        """rodzajPreparatu="ludzki" waznoscPozwolenia="Bezterminowe" $attributes><opakowania>$packs</opakowania></produktLeczniczy>"""

    private fun pack(gtin: String) =
        """<opakowanie kodGTIN="$gtin" kategoriaDostepnosci="OTC" skasowane="NIE"><jednostkiOpakowania>""" +
            """<jednostkaOpakowania pojemnosc="20" jednostkaPojemnosci="tabl."/></jednostkiOpakowania></opakowanie>"""

    private fun export(
        date: String,
        vararg products: String,
    ) = """<?xml version="1.0" encoding="UTF-8"?><produktyLecznicze stanNaDzien="$date" """ +
        """xmlns="http://rejestry.ezdrowie.gov.pl/rpl/eksport-danych-v6.0.0">${products.joinToString("")}</produktyLecznicze>"""

    private fun update(open: () -> InputStream): CatalogUpdateResult {
        val source =
            object : CatalogSource {
                override fun <T> read(
                    url: String,
                    block: (InputStream, Long?) -> T,
                ): T = open().use { block(it, null) }
            }
        return runBlocking { CatalogUpdater(store, settings, source, CatalogBuilder(context)).update("https://example.invalid/rpl.xml") }
    }

    private fun update(xml: String) = update { xml.byteInputStream() }

    private fun assertOldCatalogWorks() =
        runBlocking {
            assertEquals(20270104L, settings.catalogVersion())
            assertEquals(listOf("Żółtomag"), repository.search("zolto").map { it.name })
            assertFalse(File(store.downloadDir(), "catalog-build.tmp").exists())
        }

    @Before
    fun installV1() {
        runBlocking { settings.setCatalogVersion(0) }
        val result =
            update(
                export(
                    "2027-01-04",
                    product("P1", "Żółtomag", "Magnesii lactas", packs = pack("5909990733828") + pack("5909990733829")),
                    // Ten sam kod co w P1: zostaje przy pierwszym produkcie.
                    product("P2", "Testoprofen", "Ibuprofenum", packs = pack("05909990733828") + pack("96385074")),
                ),
            )
        assertEquals(CatalogUpdateResult.Updated(20270104), result)
    }

    @Test
    fun searchByFragmentWithoutPolishCharacters() =
        runBlocking {
            assertEquals(listOf("Żółtomag"), repository.search("zolto").map { it.name })
            assertEquals(listOf("Żółtomag"), repository.search("ŻÓŁT").map { it.name })
            assertEquals(listOf("Testoprofen"), repository.search("ibupro").map { it.name })
            assertTrue(repository.search("z").isEmpty())
        }

    @Test
    fun eanLookupAccepts14DigitCodes() =
        runBlocking {
            assertEquals("Żółtomag", repository.byEan("05909990733828")!!.product.name)
            assertEquals("Testoprofen", repository.byEan("96385074")!!.product.name)
            assertEquals(20.0, repository.byEan("5909990733828")!!.pack!!.packSize!!, 0.0)
            assertNull(repository.byEan("5909990733829")) // zła suma kontrolna
            assertNull(repository.byEan("5901234123457"))
        }

    @Test
    fun onlyActiveHumanProductsAreKept() =
        runBlocking {
            val result =
                update(
                    export(
                        "2027-01-11",
                        product("P1", "Ludzki"),
                        product("P2", "Zwierzol").replace("ludzki", "weterynaryjny"),
                        product("P3", "Wygaslol").replace("Bezterminowe", "2027-01-10"),
                    ),
                )
            assertEquals(CatalogUpdateResult.Updated(20270111), result)
            assertEquals(1, repository.productCount())
        }

    @Test
    fun failedUpdateKeepsExistingCatalog() {
        val v2 = export("2027-01-11", product("P9", "Nowolek"))
        val failures =
            listOf<() -> InputStream>(
                { throw CatalogHttpException(500, "https://example.invalid/rpl.xml") },
                // Połączenie zerwane w trakcie, już po zapisaniu pierwszych produktów.
                { SequenceInputStream(v2.substringBefore("</produktyLecznicze>").byteInputStream(), BrokenStream()) },
                { v2.substringBefore("</produktyLecznicze>").byteInputStream() },
                { "<!DOCTYPE html><html><body>Przerwa</body></html>".byteInputStream() },
                { export("2027-01-11").byteInputStream() },
            )
        failures.forEachIndexed { index, open ->
            assertTrue("Przypadek $index", update(open) is CatalogUpdateResult.Failed)
            assertOldCatalogWorks()
        }

        assertEquals(CatalogUpdateResult.Updated(20270111), update(v2))
        runBlocking {
            assertEquals(listOf("Nowolek"), repository.search("nowo").map { it.name })
            assertTrue(repository.search("zolto").isEmpty())
        }
    }

    private class BrokenStream : InputStream() {
        override fun read(): Int = throw IOException("Brak sieci (symulacja trybu samolotowego)")
    }

    @Test
    fun bundledAssetPassesRoomValidation() =
        runBlocking<Unit> {
            context.deleteDatabase("catalog-asset-check.db")
            val db =
                Room
                    .databaseBuilder(context, CatalogDatabase::class.java, "catalog-asset-check.db")
                    .createFromAsset(CatalogDatabase.ASSET)
                    .build()
            assertEquals(0, db.catalogDao().productCount())
            db.close()
            context.deleteDatabase("catalog-asset-check.db")
        }

    @Test
    fun sameOrOlderVersionIsSkippedAfterHeader() {
        // Reszta pliku nie jest czytana, więc nie przeszkadza, że go brakuje.
        val headerOnly = export("2027-01-04").substringBefore("</produktyLecznicze>") + " ".repeat(20_000)
        assertEquals(CatalogUpdateResult.UpToDate, update(headerOnly))
        assertOldCatalogWorks()
    }
}
