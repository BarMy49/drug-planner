package pl.drugplanner.data.catalog

import javax.inject.Inject
import javax.inject.Singleton

data class CatalogMatch(
    val product: CatalogProduct,
    val pack: CatalogPack?,
)

@Singleton
class CatalogRepository
    @Inject
    constructor(
        private val store: CatalogStore,
    ) {
        /** Podpowiedzi od 2 znaków, bez względu na wielkość liter i polskie znaki. */
        suspend fun search(
            query: String,
            limit: Int = 20,
        ): List<CatalogHit> {
            val fts = CatalogText.ftsQuery(query) ?: return emptyList()
            return runCatching { store.read { it.search(fts, COUNTRY, limit) } }.getOrDefault(emptyList())
        }

        suspend fun product(id: String): CatalogMatch? =
            runCatching {
                store.read { dao ->
                    dao.product(id)?.let { CatalogMatch(it, dao.packsFor(id).singleOrNull()) }
                }
            }.getOrNull()

        /** Wyszukanie opakowania po zeskanowanym kodzie (EAN-13, EAN-8, także 14-cyfrowy z zerem). */
        suspend fun byEan(raw: String): CatalogMatch? {
            val ean = CatalogText.normalizeEan(raw) ?: return null
            return runCatching {
                store.read { dao ->
                    val pack = dao.pack(ean) ?: return@read null
                    dao.product(pack.productId)?.let { CatalogMatch(it, pack) }
                }
            }.getOrNull()
        }

        suspend fun productCount(): Int = runCatching { store.read { it.productCount() } }.getOrDefault(0)

        private companion object {
            const val COUNTRY = "PL"
        }
    }
