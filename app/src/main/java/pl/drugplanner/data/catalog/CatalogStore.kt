package pl.drugplanner.data.catalog

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Trzyma otwartą bazę katalogu i pozwala ją atomowo podmienić. Pierwsza wersja pochodzi z assets
 * (createFromAsset). Dane użytkownika nigdy nie zależą od tej bazy.
 */
@Singleton
class CatalogStore
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        private val mutex = Mutex()
        private var db: CatalogDatabase? = null

        suspend fun <T> read(block: suspend (CatalogDao) -> T): T = mutex.withLock { block(openLocked().catalogDao()) }

        private fun openLocked(): CatalogDatabase =
            db ?: Room
                .databaseBuilder(context, CatalogDatabase::class.java, CatalogDatabase.NAME)
                .createFromAsset(CatalogDatabase.ASSET)
                .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
                .also { db = it }

        /**
         * Zamyka bieżącą bazę i zastępuje plik [verified] (już sprawdzonym) jednym atomowym przeniesieniem.
         * Jeśli przeniesienie się nie uda, zostaje poprzedni plik.
         */
        suspend fun replaceWith(verified: File) =
            mutex.withLock {
                withContext(Dispatchers.IO) {
                    db?.close()
                    db = null
                    val target = context.getDatabasePath(CatalogDatabase.NAME)
                    target.parentFile?.mkdirs()
                    Files.move(verified.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
                    listOf("-journal", "-wal", "-shm").forEach { File(target.path + it).delete() }
                }
            }

        /** Katalog do pobierania plików na tym samym systemie plików co baza (warunek atomowego przeniesienia). */
        fun downloadDir(): File = context.noBackupFilesDir
    }
