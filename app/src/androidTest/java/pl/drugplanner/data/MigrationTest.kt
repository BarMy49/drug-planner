package pl.drugplanner.data

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import pl.drugplanner.data.db.AppDatabase
import pl.drugplanner.data.db.DefaultSlotsCallback

/**
 * Testy migracji Room. Dla każdej nowej wersji schematu dodaj test migracji z poprzedniej wersji
 * (helper.createDatabase(name, N) → wstaw dane → runMigrationsAndValidate(name, N + 1, true, MIGRATION_N_N+1)).
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    private val dbName = "migration-test.db"

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java)

    @Test
    fun exportedSchemaMatchesCurrentVersion() {
        helper.createDatabase(dbName, AppDatabase.VERSION).close()
        helper.runMigrationsAndValidate(dbName, AppDatabase.VERSION, true, *AppDatabase.MIGRATIONS).close()
    }

    @Test
    fun allMigrationsReachCurrentVersionAndOpenWithRoom() {
        helper.createDatabase(dbName, 1).close()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db =
            Room
                .databaseBuilder(context, AppDatabase::class.java, dbName)
                .addMigrations(*AppDatabase.MIGRATIONS)
                .build()
        runBlocking { db.medicationDao().getAll() }
        assertEquals(AppDatabase.VERSION, db.openHelper.readableDatabase.version)
        db.close()
    }

    @Test
    fun freshDatabaseHasDefaultSlots() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db =
            Room
                .inMemoryDatabaseBuilder(context, AppDatabase::class.java)
                .addCallback(DefaultSlotsCallback(context))
                .build()
        val slots = runBlocking { db.timeSlotDao().getAll() }
        assertEquals(listOf("08:00", "13:00", "19:00", "22:00"), slots.map { it.time.toString() })
        db.close()
    }
}
