package pl.drugplanner.data.catalog

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteStatement
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.InputStream
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.inject.Inject

/** Buduje plik katalogu z eksportu RPL: tylko produkty dla ludzi z aktywnym pozwoleniem i poprawne kody EAN. */
class CatalogBuilder
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        /**
         * Zapisuje katalog do [target] i zwraca jego wersję (data stanu danych jako RRRRMMDD). Gdy eksport nie jest nowszy
         * niż [installedVersion], zwraca null zaraz po nagłówku, bez czytania reszty pliku.
         * [onProgress] jest wywoływane przed każdym produktem i może przerwać budowanie wyjątkiem.
         */
        fun build(
            input: InputStream,
            target: File,
            installedVersion: Long,
            onProgress: () -> Unit = {},
        ): Long? {
            var version = 0L
            // Schemat i room_master_table tworzy Room, więc plik przechodzi jego walidację po podmianie.
            val room =
                Room
                    .databaseBuilder(context, CatalogDatabase::class.java, target.absolutePath)
                    .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
                    .build()
            try {
                val db = room.openHelper.writableDatabase
                db.beginTransaction()
                try {
                    val writer = Writer(db)
                    RplExportParser.parse(
                        input,
                        onHeader = { asOf ->
                            version = versionOf(asOf)
                            if (version <= installedVersion) throw NotNewer()
                        },
                        onProduct = { product ->
                            onProgress()
                            if (product.isHuman && product.authorizationActive) writer.add(product)
                        },
                    )
                    if (writer.products == 0) throw RplFormatException("Eksport RPL nie zawiera żadnych leków")
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
            } catch (_: NotNewer) {
                return null
            } finally {
                room.close()
            }
            return version
        }

        private fun versionOf(asOf: LocalDate) = asOf.format(DateTimeFormatter.BASIC_ISO_DATE).toLong()

        private class NotNewer : RuntimeException()

        private class Writer(
            db: SupportSQLiteDatabase,
        ) {
            private val product =
                db.compileStatement(
                    "INSERT OR IGNORE INTO CatalogProduct (id, name, commonName, strength, form, atc, rxStatus, country) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, '$COUNTRY')",
                )
            private val search = db.compileStatement("INSERT INTO CatalogSearch (productId, searchText) VALUES (?, ?)")

            // Kod powtórzony w rejestrze zostaje przy pierwszym produkcie.
            private val pack =
                db.compileStatement(
                    "INSERT OR IGNORE INTO CatalogPack (ean, productId, packSize, packUnit, description) VALUES (?, ?, ?, ?, ?)",
                )
            var products = 0
                private set

            fun add(item: RplProduct) {
                product.bindAll(item.id, item.name, item.commonName, item.strength, item.form, item.atc, item.rxStatus)
                if (product.executeInsert() == -1L) return
                products++
                search.bindAll(
                    item.id,
                    listOfNotNull(item.name, item.commonName, item.strength).joinToString(" ", transform = CatalogText::normalize),
                )
                search.executeInsert()
                item.packs.forEach { p ->
                    val ean = CatalogText.normalizeEan(p.gtin) ?: return@forEach
                    pack.bindAll(ean, item.id, p.size, p.unit, p.description)
                    pack.executeInsert()
                }
            }

            private fun SupportSQLiteStatement.bindAll(vararg values: Any?) {
                clearBindings()
                values.forEachIndexed { index, value ->
                    when (value) {
                        null -> bindNull(index + 1)
                        is Double -> bindDouble(index + 1, value)
                        else -> bindString(index + 1, value.toString())
                    }
                }
            }
        }

        companion object {
            const val COUNTRY = "PL"

            /** Usuwa [file] razem z plikami dziennika SQLite. */
            fun delete(file: File) {
                SQLiteDatabase.deleteDatabase(file)
            }
        }
    }
