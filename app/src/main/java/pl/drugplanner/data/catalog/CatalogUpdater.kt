package pl.drugplanner.data.catalog

import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import pl.drugplanner.BuildConfig
import pl.drugplanner.data.repo.SettingsRepository
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class CatalogManifest(
    val version: Long,
    val schemaVersion: Int,
    val generatedAt: String,
    val country: String,
    val url: String,
    val sha256: String,
    val size: Long,
)

sealed interface CatalogUpdateResult {
    data class Updated(
        val version: Long,
    ) : CatalogUpdateResult

    data object UpToDate : CatalogUpdateResult

    /** Manifest dla innej wersji schematu lub kraju: trzeba zaktualizować aplikację. */
    data object Incompatible : CatalogUpdateResult

    data class Failed(
        val error: Throwable,
    ) : CatalogUpdateResult
}

/** Pobieranie przez HTTPS. Bez identyfikatorów użytkownika i ciasteczek. */
interface CatalogDownloader {
    suspend fun fetchText(url: String): String

    suspend fun download(
        url: String,
        target: File,
        maxBytes: Long,
    )
}

class HttpCatalogDownloader
    @Inject
    constructor() : CatalogDownloader {
        override suspend fun fetchText(url: String): String =
            withContext(Dispatchers.IO) {
                open(url).run {
                    try {
                        inputStream.bufferedReader().use { it.readText() }
                    } finally {
                        disconnect()
                    }
                }
            }

        override suspend fun download(
            url: String,
            target: File,
            maxBytes: Long,
        ) = withContext(Dispatchers.IO) {
            val connection = open(url)
            try {
                connection.inputStream.use { input ->
                    target.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var total = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            total += read
                            if (total > maxBytes) throw IOException("Catalog larger than declared size")
                            output.write(buffer, 0, read)
                        }
                    }
                }
            } finally {
                connection.disconnect()
            }
        }

        private fun open(url: String): HttpURLConnection {
            val connection = URL(url).openConnection() as HttpURLConnection
            connection.connectTimeout = 20_000
            connection.readTimeout = 60_000
            connection.instanceFollowRedirects = true
            connection.useCaches = false
            connection.setRequestProperty("User-Agent", "DrugPlanner-Catalog")
            val code = connection.responseCode
            if (code !in 200..299) {
                connection.disconnect()
                throw IOException("HTTP $code for $url")
            }
            return connection
        }
    }

/**
 * Sprawdza manifest i przy nowszej wersji pobiera bazę, weryfikuje rozmiar, sha256 i schemat,
 * a dopiero potem atomowo podmienia plik. Każdy błąd zostawia dotychczasowy katalog bez zmian.
 */
@Singleton
class CatalogUpdater
    @Inject
    constructor(
        private val store: CatalogStore,
        private val settings: SettingsRepository,
        private val downloader: CatalogDownloader,
    ) {
        private val json = Json { ignoreUnknownKeys = true }

        suspend fun update(manifestUrl: String = BuildConfig.CATALOG_MANIFEST_URL): CatalogUpdateResult {
            val tmp = File(store.downloadDir(), "catalog-download.tmp")
            return try {
                val manifest = json.decodeFromString<CatalogManifest>(downloader.fetchText(manifestUrl))
                if (manifest.country != COUNTRY ||
                    manifest.schemaVersion != CatalogDatabase.VERSION
                ) {
                    return CatalogUpdateResult.Incompatible
                }
                if (manifest.version <= settings.catalogVersion()) return CatalogUpdateResult.UpToDate
                require(manifest.size in 1..MAX_SIZE) { "Unexpected catalog size ${manifest.size}" }

                tmp.delete()
                downloader.download(URL(URL(manifestUrl), manifest.url).toString(), tmp, manifest.size)
                verify(tmp, manifest)
                store.replaceWith(tmp)
                settings.setCatalogVersion(manifest.version)
                CatalogUpdateResult.Updated(manifest.version)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                CatalogUpdateResult.Failed(e)
            } finally {
                tmp.delete()
            }
        }

        private suspend fun verify(
            file: File,
            manifest: CatalogManifest,
        ) = withContext(Dispatchers.IO) {
            if (file.length() != manifest.size) throw IOException("Size mismatch")
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    digest.update(buffer, 0, read)
                }
            }
            val hex = digest.digest().joinToString("") { "%02x".format(it) }
            if (!hex.equals(manifest.sha256, ignoreCase = true)) throw IOException("SHA-256 mismatch")
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                if (db.version != CatalogDatabase.VERSION) throw IOException("Schema version ${db.version}")
                db.rawQuery("PRAGMA integrity_check", null).use { c ->
                    if (!c.moveToFirst() || c.getString(0) != "ok") throw IOException("Integrity check failed")
                }
                db.rawQuery("SELECT COUNT(*) FROM CatalogProduct", null).use { it.moveToFirst() }
            }
        }

        companion object {
            const val COUNTRY = "PL"
            const val MAX_SIZE = 200L * 1024 * 1024
        }
    }
