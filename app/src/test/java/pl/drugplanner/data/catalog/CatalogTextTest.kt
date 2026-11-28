package pl.drugplanner.data.catalog

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.io.File

/** Te same wektory co testy buildera w Pythonie, żeby normalizacja w aplikacji i katalogu była identyczna. */
class CatalogTextTest {
    private val vectors =
        Json.parseToJsonElement(File("../tools/catalog-builder/test_vectors.json").readText()).jsonObject

    private fun pairs(name: String) =
        vectors[name]!!.jsonArray.map {
            (it as JsonArray)[0].jsonPrimitive.content to
                it[1].takeUnless { v -> v is JsonNull }?.jsonPrimitive?.content
        }

    @Test
    fun `text normalization matches builder`() {
        pairs("text").forEach { (raw, expected) -> assertEquals(expected, CatalogText.normalize(raw), raw) }
    }

    @Test
    fun `ean normalization matches builder`() {
        pairs("ean").forEach { (raw, expected) -> assertEquals(expected, CatalogText.normalizeEan(raw), raw) }
    }

    @Test
    fun `fts query uses prefixes and needs two characters`() {
        assertNull(CatalogText.ftsQuery("ż"))
        assertEquals("zo*", CatalogText.ftsQuery("Żó"))
        assertEquals("ibu* 200*", CatalogText.ftsQuery("  Ibu  200 "))
        assertNull(CatalogText.ftsQuery("--"))
    }
}
