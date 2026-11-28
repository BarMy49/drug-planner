package pl.drugplanner.data.catalog

import java.text.Normalizer

/**
 * Normalizacja tekstu i kodów EAN. Te same reguły stosuje tools/catalog-builder
 * (wspólne wektory testowe w tools/catalog-builder/test_vectors.json).
 */
object CatalogText {
    private val NON_ALNUM = Regex("[^a-z0-9]+")
    private val COMBINING = Regex("\\p{Mn}+")

    /** Małe litery, bez polskich znaków i akcentów, tylko litery i cyfry rozdzielone pojedynczą spacją. */
    fun normalize(text: String): String {
        val lower = text.lowercase().replace('ł', 'l')
        val stripped = COMBINING.replace(Normalizer.normalize(lower, Normalizer.Form.NFD), "")
        return NON_ALNUM.replace(stripped, " ").trim()
    }

    /** Zapytanie FTS4: każde słowo jako prefiks, np. „ibu 200” → `ibu* 200*`. Null, gdy zapytanie za krótkie. */
    fun ftsQuery(
        query: String,
        minLength: Int = 2,
    ): String? {
        val normalized = normalize(query)
        if (normalized.length < minLength) return null
        return normalized.split(' ').filter { it.isNotEmpty() }.joinToString(" ") { "$it*" }
    }

    /**
     * EAN do 13 cyfr: usuwa znaki inne niż cyfry, obcina wiodące zero z kodu 14-cyfrowego (GTIN-14 z zerem),
     * zostawia EAN-8. Zwraca null dla niepoprawnych kodów (zła długość albo suma kontrolna).
     */
    fun normalizeEan(raw: String): String? {
        var digits = raw.filter { it in '0'..'9' }
        if (digits.length == 14 && digits.startsWith('0')) digits = digits.substring(1)
        if (digits.length == 12) digits = "0$digits" // UPC-A jako EAN-13
        if (digits.length != 13 && digits.length != 8) return null
        return digits.takeIf { checksumValid(it) }
    }

    private fun checksumValid(code: String): Boolean {
        val body = code.dropLast(1).map { it - '0' }
        val sum =
            body.reversed().foldIndexed(0) { index, acc, d -> acc + d * if (index % 2 == 0) 3 else 1 }
        return (10 - sum % 10) % 10 == code.last() - '0'
    }
}
