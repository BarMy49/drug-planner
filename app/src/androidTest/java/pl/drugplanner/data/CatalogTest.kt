package pl.drugplanner.data

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import pl.drugplanner.data.catalog.CatalogDatabase
import pl.drugplanner.data.catalog.CatalogDownloader
import pl.drugplanner.data.catalog.CatalogPack
import pl.drugplanner.data.catalog.CatalogProduct
import pl.drugplanner.data.catalog.CatalogSearch
import pl.drugplanner.data.catalog.CatalogText
import pl.drugplanner.data.catalog.CatalogUpdateResult
import pl.drugplanner.data.catalog.CatalogUpdater
import pl.drugplanner.di.AppEntryPoint
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/** Kryteria M5: wyszukiwanie bez polskich znaków, wyszukiwanie po EAN, błąd pobierania nie psuje katalogu. */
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
        common: String,
        strength: String,
    ) = CatalogProduct(id, name, common, strength, "Tabletki", null, "OTC", "PL")

    /** Buduje plik katalogu tak jak builder: schemat Room, user_version, room_master_table. */
    private fun buildCatalogFile(
        name: String,
        products: List<CatalogProduct>,
        packs: List<CatalogPack>,
    ): File {
        context.deleteDatabase(name)
        val db =
            Room
                .databaseBuilder(context, CatalogDatabase::class.java, name)
                .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
                .build()
        runBlocking {
            db.catalogDao().insertProducts(products)
            db.catalogDao().insertPacks(packs)
            db.catalogDao().insertSearch(
                products.map {
                    CatalogSearch(
                        it.id,
                        listOf(
                            it.name,
                            it.commonName.orEmpty(),
                            it.strength.orEmpty(),
                        ).joinToString(" ", transform = CatalogText::normalize),
                    )
                },
            )
        }
        db.close()
        return context.getDatabasePath(name)
    }

    private fun sha256(file: File) = MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) }

    private inner class FakeDownloader(
        private val file: File,
        private val version: Long,
        private val failDownload: Boolean = false,
        private val wrongSha: Boolean = false,
    ) : CatalogDownloader {
        override suspend fun fetchText(url: String): String {
            val sha = if (wrongSha) "0".repeat(64) else sha256(file)
            return """{"version":$version,"schemaVersion":1,"generatedAt":"2027-01-04T00:00:00Z","country":"PL",""" +
                """"url":"catalog-$version.db","sha256":"$sha","size":${file.length()}}"""
        }

        override suspend fun download(
            url: String,
            target: File,
            maxBytes: Long,
        ) {
            if (failDownload) {
                target.writeBytes(ByteArray(100))
                throw IOException("Brak sieci (symulacja trybu samolotowego)")
            }
            file.copyTo(target, overwrite = true)
        }
    }

    private val v1 =
        listOf(product("P1", "Żółtomag", "Magnesii lactas", "48 mg"), product("P2", "Testoprofen", "Ibuprofenum", "200 mg"))

    @Before
    fun installV1() =
        runBlocking {
            settings.setCatalogVersion(0)
            val file = buildCatalogFile("catalog-test-v1.db", v1, listOf(CatalogPack("5909990733828", "P2", 20.0, "tabl.", null)))
            val result = CatalogUpdater(store, settings, FakeDownloader(file, version = 1)).update("https://example.invalid/manifest.json")
            assertEquals(CatalogUpdateResult.Updated(1), result)
        }

    @After
    fun cleanup() {
        context.deleteDatabase("catalog-test-v1.db")
        context.deleteDatabase("catalog-test-v2.db")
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
            assertEquals("Testoprofen", repository.byEan("05909990733828")!!.product.name)
            assertEquals(20.0, repository.byEan("5909990733828")!!.pack!!.packSize!!, 0.0)
            assertNull(repository.byEan("5901234123457"))
        }

    @Test
    fun failedDownloadKeepsExistingCatalog() =
        runBlocking {
            val v2 = buildCatalogFile("catalog-test-v2.db", listOf(product("P9", "Nowolek", "Novum", "1 mg")), emptyList())
            val failed =
                CatalogUpdater(
                    store,
                    settings,
                    FakeDownloader(v2, version = 2, failDownload = true),
                ).update("https://example.invalid/m.json")
            assertTrue(failed is CatalogUpdateResult.Failed)
            val badSha =
                CatalogUpdater(
                    store,
                    settings,
                    FakeDownloader(v2, version = 2, wrongSha = true),
                ).update("https://example.invalid/m.json")
            assertTrue(badSha is CatalogUpdateResult.Failed)
            assertEquals(1L, settings.catalogVersion())
            assertEquals(listOf("Żółtomag"), repository.search("zolto").map { it.name })

            val ok = CatalogUpdater(store, settings, FakeDownloader(v2, version = 2)).update("https://example.invalid/m.json")
            assertEquals(CatalogUpdateResult.Updated(2), ok)
            assertEquals(listOf("Nowolek"), repository.search("nowo").map { it.name })
            assertTrue(repository.search("zolto").isEmpty())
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
    fun sameOrOlderVersionIsSkipped() =
        runBlocking {
            val file = buildCatalogFile("catalog-test-v2.db", v1, emptyList())
            assertEquals(
                CatalogUpdateResult.UpToDate,
                CatalogUpdater(store, settings, FakeDownloader(file, version = 1)).update("https://example.invalid/m.json"),
            )
        }
}
