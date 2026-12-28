package pl.drugplanner.data.catalog

import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.SAXException
import org.xml.sax.helpers.DefaultHandler
import java.io.IOException
import java.io.InputStream
import java.io.StringReader
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.format.DateTimeParseException
import javax.xml.parsers.SAXParserFactory

/** Produkt z eksportu RPL po odrzuceniu skasowanych opakowań. */
data class RplProduct(
    val id: String,
    val name: String,
    val commonName: String?,
    val strength: String?,
    val form: String?,
    val atc: String?,
    val rxStatus: String?,
    val isHuman: Boolean,
    val authorizationActive: Boolean,
    val packs: List<RplPack>,
)

data class RplPack(
    /** Kod z rejestru, jeszcze bez normalizacji i sprawdzenia sumy kontrolnej. */
    val gtin: String,
    val size: Double?,
    val unit: String?,
    val description: String?,
)

/** Plik nie jest eksportem RPL w obsługiwanej wersji albo jest uszkodzony. */
class RplFormatException(
    message: String,
    cause: Throwable? = null,
) : IOException(message, cause)

/**
 * Czyta pełny eksport XML Rejestru Produktów Leczniczych v6.0.0. Plik ma ok. 75 MB, więc jest czytany
 * strumieniowo (SAX), a produkty są oddawane pojedynczo. Te same reguły ma tools/catalog-builder/rpl_source.py
 * (wspólny plik testowy tools/catalog-builder/fixtures/rpl_sample.xml).
 */
object RplExportParser {
    private const val NAMESPACE = "http://rejestry.ezdrowie.gov.pl/rpl/eksport-danych-v6.0.0"

    /**
     * [onHeader] dostaje datę stanu danych, zanim przeczytany zostanie pierwszy produkt. Wyjątek rzucony z [onHeader]
     * albo [onProduct] przerywa czytanie i trafia do wywołującego.
     */
    fun parse(
        input: InputStream,
        today: LocalDate = LocalDate.now(),
        onHeader: (LocalDate) -> Unit = {},
        onProduct: (RplProduct) -> Unit,
    ) {
        val parser = SAXParserFactory.newInstance().apply { isNamespaceAware = true }.newSAXParser()
        try {
            parser.parse(input, Handler(today, onHeader, onProduct))
        } catch (e: SAXException) {
            throw RplFormatException("Uszkodzony plik XML: ${e.message}", e)
        }
    }

    private class Handler(
        today: LocalDate,
        private val onHeader: (LocalDate) -> Unit,
        private val onProduct: (RplProduct) -> Unit,
    ) : DefaultHandler() {
        private var asOf = today
        private var rootSeen = false
        private var product: ProductBuilder? = null
        private var pack: PackBuilder? = null
        private var atcText: StringBuilder? = null

        override fun startElement(
            uri: String,
            localName: String,
            qName: String,
            attributes: Attributes,
        ) {
            if (!rootSeen) {
                if (uri != NAMESPACE || localName != "produktyLecznicze") {
                    throw RplFormatException("Nieobsługiwany format eksportu RPL: {$uri}$localName")
                }
                rootSeen = true
                attributes.text("stanNaDzien")?.let(::dateOrNull)?.let { asOf = it }
                onHeader(asOf)
                return
            }
            if (uri != NAMESPACE) return
            when (localName) {
                "produktLeczniczy" -> product = ProductBuilder(attributes, asOf)
                "opakowanie" -> pack = PackBuilder(attributes)
                "jednostkaOpakowania" -> pack?.addUnit(attributes)
                "kodATC" -> atcText = StringBuilder()
            }
        }

        override fun characters(
            ch: CharArray,
            start: Int,
            length: Int,
        ) {
            atcText?.append(ch, start, length)
        }

        override fun endElement(
            uri: String,
            localName: String,
            qName: String,
        ) {
            if (uri != NAMESPACE) return
            when (localName) {
                "kodATC" -> {
                    product?.let { if (it.atc == null) it.atc = atcText?.trim()?.toString()?.ifEmpty { null } }
                    atcText = null
                }

                "opakowanie" -> {
                    pack?.takeUnless { it.deleted }?.let { product?.packs?.add(it) }
                    pack = null
                }

                "produktLeczniczy" -> {
                    product?.build()?.let(onProduct)
                    product = null
                }
            }
        }

        /** Eksport nie używa zewnętrznych encji; niczego nie dociągamy z sieci. */
        override fun resolveEntity(
            publicId: String?,
            systemId: String?,
        ) = InputSource(StringReader(""))
    }

    private class ProductBuilder(
        attributes: Attributes,
        asOf: LocalDate,
    ) {
        private val id = attributes.text("id")
        private val name = attributes.text("nazwaProduktu")
        private val commonName = attributes.text("nazwaPowszechnieStosowana")
        private val strength = attributes.text("moc")
        private val form = attributes.text("nazwaPostaciFarmaceutycznej")
        private val isHuman = attributes.text("rodzajPreparatu").equals("ludzki", ignoreCase = true)
        private val active = isActive(attributes.text("waznoscPozwolenia"), asOf)
        var atc: String? = null
        val packs = mutableListOf<PackBuilder>()

        fun build(): RplProduct? {
            if (id == null || name == null) return null
            // Najczęstsza kategoria dostępności wśród opakowań (zwykle wszystkie mają tę samą).
            val rxStatus =
                packs
                    .mapNotNull { it.rxStatus }
                    .groupingBy { it }
                    .eachCount()
                    .maxByOrNull { it.value }
                    ?.key
            return RplProduct(id, name, commonName, strength, form, atc, rxStatus, isHuman, active, packs.map { it.build() })
        }
    }

    /** Wielkość i jednostka pochodzą z pierwszej jednostki opakowania, która je podaje (np. 10 × 2,5 ml = 25 ml). */
    private class PackBuilder(
        attributes: Attributes,
    ) {
        private val gtin = attributes.text("kodGTIN").orEmpty()
        val rxStatus = attributes.text("kategoriaDostepnosci")
        val deleted = attributes.text("skasowane").equals("TAK", ignoreCase = true)
        private val parts = mutableListOf<String>()
        private var size: Double? = null
        private var unit: String? = null

        fun addUnit(attributes: Attributes) {
            val countText = attributes.text("liczbaOpakowan")
            val capacityText = attributes.text("pojemnosc")
            val count = number(countText)
            val capacity = number(capacityText)
            val kind = attributes.text("rodzajOpakowania")
            val capacityUnit = attributes.text("jednostkaPojemnosci")
            listOfNotNull(
                countText.takeIf { count != null },
                kind,
                capacityText.takeIf { capacity != null },
                capacityUnit.takeIf { capacity != null },
                attributes.text("informacjeDodatkowe"),
            ).joinToString(" ").takeIf { it.isNotEmpty() }?.let(parts::add)
            if (size != null) return
            if (capacity != null && capacityUnit != null) {
                size = (count ?: 1.0) * capacity
                unit = capacityUnit
            } else if (count != null && kind != null) {
                size = count
                unit = kind
            }
        }

        fun build() =
            RplPack(
                gtin = gtin,
                size = size?.let { BigDecimal(it).setScale(3, RoundingMode.HALF_EVEN).toDouble() },
                unit = unit,
                description = parts.joinToString(" + ").ifEmpty { null },
            )
    }

    private fun Attributes.text(name: String): String? = getValue("", name)?.trim()?.ifEmpty { null }

    /** „2,5” → 2.5; puste, nieliczbowe albo niedodatnie → null. */
    private fun number(text: String?): Double? = text?.replace(',', '.')?.toDoubleOrNull()?.takeIf { it > 0 && it.isFinite() }

    /** `waznoscPozwolenia`: „Bezterminowe”, data RRRR-MM-DD, puste albo „Pozwolenie zawieszone”. */
    private fun isActive(
        validity: String?,
        asOf: LocalDate,
    ): Boolean {
        if (validity == null) return true
        if (validity.startsWith("pozwolenie zawieszone", ignoreCase = true)) return false
        return dateOrNull(validity)?.let { it >= asOf } ?: true
    }

    private fun dateOrNull(text: String): LocalDate? =
        try {
            LocalDate.parse(text)
        } catch (_: DateTimeParseException) {
            null
        }
}
