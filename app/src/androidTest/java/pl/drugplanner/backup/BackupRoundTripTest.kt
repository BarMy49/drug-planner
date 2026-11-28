package pl.drugplanner.backup

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import pl.drugplanner.data.DAY
import pl.drugplanner.data.T0
import pl.drugplanner.data.db.AppDatabase
import pl.drugplanner.data.db.StockMovementEntity
import pl.drugplanner.data.logEntity
import pl.drugplanner.data.medicationEntity
import pl.drugplanner.data.repo.DataChanges
import pl.drugplanner.data.repo.TimeProvider
import pl.drugplanner.data.scheduleEntity
import pl.drugplanner.data.slotEntity
import pl.drugplanner.domain.IntakeStatus
import pl.drugplanner.domain.StockReason
import java.io.File
import java.time.LocalTime
import java.time.ZoneId

/** Eksport do pliku i import do pustej bazy dają identyczne dane; „Dołącz” nie nadpisuje istniejących. */
@RunWith(AndroidJUnit4::class)
class BackupRoundTripTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val time =
        object : TimeProvider {
            override fun now() = T0

            override fun zone(): ZoneId = ZoneId.of("Europe/Warsaw")
        }
    private lateinit var source: AppDatabase
    private lateinit var target: AppDatabase
    private lateinit var file: File

    private fun db() = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()

    private fun repo(db: AppDatabase) = BackupRepository(context, db, time, DataChanges())

    @Before
    fun setUp() =
        runTest {
            source = db()
            target = db()
            file = File(context.cacheDir, "backup-test.json").apply { delete() }
            val medId = source.medicationDao().insert(medicationEntity(name = "Lek A", stock = 20.0))
            val otherId = source.medicationDao().insert(medicationEntity(name = "Suplement B", track = false))
            val morning = source.timeSlotDao().upsert(slotEntity("Rano", LocalTime.of(8, 0)))
            val evening = source.timeSlotDao().upsert(slotEntity("Wieczór", LocalTime.of(19, 0)))
            val s1 = source.scheduleDao().insert(scheduleEntity(medId, morning, dose = 0.5))
            source.scheduleDao().insert(scheduleEntity(otherId, evening))
            source.stockDao().recordIntake(logEntity(medId, s1, amount = 0.5))
            source.stockDao().recordIntake(logEntity(otherId, null, date = null, time = null))
            source.stockDao().recordIntake(logEntity(medId, s1, status = IntakeStatus.SKIPPED, date = DAY.plusDays(1)))
            source.stockDao().addMovement(StockMovementEntity(0, medId, 10.0, StockReason.REFILL, null, T0))
        }

    @After
    fun tearDown() {
        source.close()
        target.close()
        file.delete()
    }

    @Test
    fun exportThenReplaceImportGivesIdenticalData() =
        runTest {
            val uri = Uri.fromFile(file)
            repo(source).exportTo(uri)
            val targetRepo = repo(target)
            val preview = targetRepo.preview(uri)
            assertEquals(2, preview.medications)
            assertEquals(2, preview.schedules)
            assertEquals(3, preview.intakeLogs)

            targetRepo.import(preview.backup, ImportMode.REPLACE)

            assertEquals(repo(source).createBackup(), targetRepo.createBackup())
        }

    @Test
    fun replaceRemovesExistingData() =
        runTest {
            target.medicationDao().insert(medicationEntity(name = "Stary lek"))
            val backup = repo(source).createBackup()
            repo(target).import(backup, ImportMode.REPLACE)
            assertEquals(listOf("Lek A", "Suplement B"), repo(target).createBackup().medications.map { it.name })
        }

    @Test
    fun mergeAddsMedicationsAndReusesMatchingSlots() =
        runTest {
            target.medicationDao().insert(medicationEntity(name = "Stary lek"))
            target.timeSlotDao().upsert(slotEntity("Rano", LocalTime.of(8, 0)))
            val backup = repo(source).createBackup()

            repo(target).import(backup, ImportMode.MERGE)

            val after = repo(target).createBackup()
            assertEquals(listOf("Stary lek", "Lek A", "Suplement B"), after.medications.map { it.name })
            assertEquals(listOf("Rano", "Wieczór"), after.timeSlots.map { it.label })
            assertEquals(backup.intakeLogs.size, after.intakeLogs.size)
            assertEquals(backup.stockMovements.size, after.stockMovements.size)
            // Zapas i powiązania przeniesione bez zmian.
            val medA = after.medications.single { it.name == "Lek A" }
            assertEquals(backup.medications.single { it.name == "Lek A" }.stockQuantity, medA.stockQuantity, 0.0)
            assertEquals(2, after.intakeLogs.count { it.medicationId == medA.id })
        }
}
