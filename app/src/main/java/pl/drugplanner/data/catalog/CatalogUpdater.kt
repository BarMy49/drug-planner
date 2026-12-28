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
import java.io.FilterInputStream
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

/** Ile bajtów eksportu już przeczytano. Budowanie idzie razem z pobieraniem, więc to postęp całej synchronizacji. */
data class CatalogProgress(
    val readBytes: Long,
    val totalBytes: Long,
)

interface CatalogSource {
    /** Otwiera eksport i oddaje do [block] strumień oraz jego długość (null, gdy serwer jej nie podał); po powrocie połączenie jest zamykane, nawet przed końcem pliku. */
    fun <T> read(
        url: String,
        block: (InputStream, Long?) -> T,
    ): T
}

/** Pobieranie przez HTTPS. Bez identyfikatorów użytkownika i ciasteczek. */
class HttpCatalogSource
    @Inject
    constructor() : CatalogSource {
        override fun <T> read(
            url: String,
            block: (InputStream, Long?) -> T,
        ): T {
            val connection = URL(url).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 20_000
                connection.readTimeout = 60_000
                connection.useCaches = false
                connection.setRequestProperty("User-Agent", "DrugPlanner-Catalog")
                val code = connection.responseCode
                if (code !in 200..299) throw CatalogHttpException(code, url)
                // Przy kompresji gzip Android rozpakowuje dane sam i nie podaje długości.
                return block(connection.inputStream, connection.contentLengthLong.takeIf { it > 0 })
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

        /** [onProgress] jest wywoływane co [PROGRESS_STEP] przeczytanych bajtów. */
        suspend fun update(
            url: String = BuildConfig.RPL_EXPORT_URL,
            onProgress: (CatalogProgress) -> Unit = {},
        ): CatalogUpdateResult =
            mutex.withLock {
                withContext(Dispatchers.IO) {
                    val tmp = File(store.downloadDir(), "catalog-build.tmp")
                    try {
                        CatalogBuilder.delete(tmp)
                        val installed = settings.catalogVersion()
                        val context = currentCoroutineContext()
                        val version =
                            source.read(url) { input, length ->
                                val counted =
                                    ProgressInputStream(input, PROGRESS_STEP) { read ->
                                        onProgress(CatalogProgress(read, length ?: TYPICAL_EXPORT_SIZE))
                                    }
                                builder.build(counted, tmp, installed) { context.ensureActive() }
                            } ?: return@withContext CatalogUpdateResult.UpToDate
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

        private companion object {
            const val PROGRESS_STEP = 1_000_000L

            /** Przybliżony rozmiar eksportu (grudzień 2026), gdy serwer nie poda długości. */
            const val TYPICAL_EXPORT_SIZE = 75_000_000L
        }
    }

/** Zgłasza [onRead] z liczbą przeczytanych bajtów za każdym razem, gdy przybędzie co najmniej [step]. */
internal class ProgressInputStream(
    input: InputStream,
    private val step: Long,
    private val onRead: (Long) -> Unit,
) : FilterInputStream(input) {
    private var count = 0L
    private var reported = 0L

    override fun read(): Int = super.read().also { if (it >= 0) advance(1) }

    override fun read(
        b: ByteArray,
        off: Int,
        len: Int,
    ): Int = super.read(b, off, len).also { if (it > 0) advance(it) }

    private fun advance(bytes: Int) {
        count += bytes
        if (count - reported >= step) {
            reported = count
            onRead(count)
        }
    }
}
