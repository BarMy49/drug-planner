package pl.drugplanner.data.catalog

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import pl.drugplanner.BuildConfig
import pl.drugplanner.data.repo.SettingsRepository
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

sealed interface CatalogUpdateResult {
    data class Updated(
        val version: Long,
    ) : CatalogUpdateResult

    data object UpToDate : CatalogUpdateResult

    data class Failed(
        val error: Throwable,
    ) : CatalogUpdateResult
}

/** Rejestr odpowiedział, ale nie wydał pliku (awaria albo blokada po jego stronie). */
class CatalogHttpException(
    val code: Int,
    url: String,
) : IOException("HTTP $code for $url")

interface CatalogSource {
    /** Otwiera eksport i oddaje strumień do [block]; po powrocie połączenie jest zamykane, nawet przed końcem pliku. */
    fun <T> read(
        url: String,
        block: (InputStream) -> T,
    ): T
}

/** Pobieranie przez HTTPS. Bez identyfikatorów użytkownika i ciasteczek. */
class HttpCatalogSource
    @Inject
    constructor() : CatalogSource {
        override fun <T> read(
            url: String,
            block: (InputStream) -> T,
        ): T {
            val connection = URL(url).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 20_000
                connection.readTimeout = 60_000
                connection.useCaches = false
                connection.setRequestProperty("User-Agent", "DrugPlanner-Catalog")
                val code = connection.responseCode
                if (code !in 200..299) throw CatalogHttpException(code, url)
                return block(connection.inputStream)
            } finally {
                connection.disconnect()
            }
        }
    }

/**
 * Pobiera eksport Rejestru Produktów Leczniczych, buduje z niego katalog w pliku tymczasowym,
 * a dopiero potem atomowo podmienia plik. Każdy błąd zostawia dotychczasowy katalog bez zmian.
 */
@Singleton
class CatalogUpdater
    @Inject
    constructor(
        private val store: CatalogStore,
        private val settings: SettingsRepository,
        private val source: CatalogSource,
        private val builder: CatalogBuilder,
    ) {
        // Synchronizacja okresowa i „Synchronizuj teraz” mogą trafić na siebie, a plik tymczasowy jest jeden.
        private val mutex = Mutex()

        suspend fun update(url: String = BuildConfig.RPL_EXPORT_URL): CatalogUpdateResult =
            mutex.withLock {
                withContext(Dispatchers.IO) {
                    val tmp = File(store.downloadDir(), "catalog-build.tmp")
                    try {
                        CatalogBuilder.delete(tmp)
                        val installed = settings.catalogVersion()
                        val context = currentCoroutineContext()
                        val version =
                            source.read(url) { input -> builder.build(input, tmp, installed) { context.ensureActive() } }
                                ?: return@withContext CatalogUpdateResult.UpToDate
                        store.replaceWith(tmp)
                        settings.setCatalogVersion(version)
                        CatalogUpdateResult.Updated(version)
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                        CatalogUpdateResult.Failed(e)
                    } finally {
                        CatalogBuilder.delete(tmp)
                    }
                }
            }
    }
