package pl.drugplanner.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import pl.drugplanner.data.db.AppDatabase
import pl.drugplanner.data.db.SnoozeEntity
import pl.drugplanner.data.db.StockMovementEntity
import pl.drugplanner.domain.IntakeStatus
import pl.drugplanner.domain.StockReason
import java.time.LocalTime

/** Transakcje zapasu: przyjęcie, cofnięcie, dawki ułamkowe, dawki doraźne, idempotencja. */
@RunWith(AndroidJUnit4::class)
class StockDaoTest {
    private lateinit var db: AppDatabase
    private var medId = 0L
    private var scheduleId = 0L

    @Before
    fun setUp() =
        runTest {
            db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java).build()
            medId = db.medicationDao().insert(medicationEntity(stock = 10.0))
            val slotId = db.timeSlotDao().upsert(slotEntity())
            scheduleId = db.scheduleDao().insert(scheduleEntity(medId, slotId, dose = 0.5))
        }

    @After
    fun tearDown() = db.close()

    private suspend fun stock() = db.medicationDao().get(medId)!!.stockQuantity

    @Test
    fun takenDecreasesStockAndWritesMovement() =
        runTest {
            val logId = db.stockDao().recordIntake(logEntity(medId, scheduleId, amount = 0.5))
            assertEquals(9.5, stock(), 0.0)
            val movement = db.stockDao().getMovements(medId).single()
            assertEquals(StockReason.INTAKE, movement.reason)
            assertEquals(-0.5, movement.delta, 0.0)
            assertEquals(logId, movement.intakeLogId)
        }

    @Test
    fun undoRemovesLogAndRestoresStock() =
        runTest {
            val logId = db.stockDao().recordIntake(logEntity(medId, scheduleId, amount = 0.5))
            assertTrue(db.stockDao().undoIntake(logId, T0))
            assertEquals(10.0, stock(), 0.0)
            assertNull(db.intakeLogDao().get(logId))
            val reasons = db.stockDao().getMovements(medId).map { it.reason }
            assertEquals(listOf(StockReason.INTAKE, StockReason.UNDO), reasons)
        }

    @Test
    fun skippedDoesNotChangeStockAndUndoIsClean() =
        runTest {
            val logId = db.stockDao().recordIntake(logEntity(medId, scheduleId, status = IntakeStatus.SKIPPED))
            assertEquals(10.0, stock(), 0.0)
            db.stockDao().undoIntake(logId, T0)
            assertEquals(10.0, stock(), 0.0)
            assertTrue(db.stockDao().getMovements(medId).isEmpty())
        }

    @Test
    fun untrackedStockIsNotChanged() =
        runTest {
            val untracked = db.medicationDao().insert(medicationEntity(name = "Wit. D", stock = 5.0, track = false))
            db.stockDao().recordIntake(logEntity(untracked, null, date = null, time = null))
            assertEquals(5.0, db.medicationDao().get(untracked)!!.stockQuantity, 0.0)
        }

    @Test
    fun recordingSamePlannedDoseTwiceIsIdempotent() =
        runTest {
            val first = db.stockDao().recordIntake(logEntity(medId, scheduleId, amount = 0.5))
            val second = db.stockDao().recordIntake(logEntity(medId, scheduleId, amount = 0.5))
            assertEquals(first, second)
            assertEquals(9.5, stock(), 0.0)
            assertEquals(1, db.intakeLogDao().getAll().size)
        }

    @Test
    fun asNeededDosesCanRepeat() =
        runTest {
            repeat(3) { db.stockDao().recordIntake(logEntity(medId, null, amount = 0.25, date = null, time = null)) }
            assertEquals(9.25, stock(), 0.0)
            assertEquals(3, db.intakeLogDao().getAll().size)
        }

    @Test
    fun fractionalDosesSumWithoutDrift() =
        runTest {
            for (d in 0L until 10L) {
                db.stockDao().recordIntake(logEntity(medId, scheduleId, amount = 0.1, date = DAY.plusDays(d)))
            }
            assertEquals(9.0, stock(), 0.0)
        }

    @Test
    fun takingClearsSnooze() =
        runTest {
            db.snoozeDao().put(SnoozeEntity(scheduleId, DAY, LocalTime.of(8, 0), T0))
            db.stockDao().recordIntake(logEntity(medId, scheduleId))
            assertTrue(db.snoozeDao().getAll().isEmpty())
        }

    @Test
    fun cacheMatchesLedger() =
        runTest {
            db.stockDao().addMovement(StockMovementEntity(0, medId, 30.0, StockReason.REFILL, null, T0))
            val logId = db.stockDao().recordIntake(logEntity(medId, scheduleId, amount = 0.5))
            db.stockDao().recordIntake(logEntity(medId, null, amount = 1.0, date = null, time = null))
            db.stockDao().undoIntake(logId, T0)
            db.stockDao().addMovement(StockMovementEntity(0, medId, -2.0, StockReason.CORRECTION, null, T0))
            val ledger = 10.0 + db.stockDao().getMovements(medId).sumOf { it.delta }
            assertEquals(37.0, stock(), 0.0)
            assertEquals(ledger, stock(), 1e-9)
        }
}
