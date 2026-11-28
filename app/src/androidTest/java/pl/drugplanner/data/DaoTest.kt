package pl.drugplanner.data

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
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
import java.time.Instant
import java.time.LocalTime

@RunWith(AndroidJUnit4::class)
class DaoTest {
    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java).build()
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun medicationRoundTripAndOrdering() =
        runTest {
            db.medicationDao().insert(medicationEntity(name = "zyrtec"))
            db.medicationDao().insert(medicationEntity(name = "Apap"))
            assertEquals(
                listOf("Apap", "zyrtec"),
                db
                    .medicationDao()
                    .observeAll()
                    .first()
                    .map { it.name },
            )
        }

    @Test
    fun updateDetailsKeepsStock() =
        runTest {
            val id = db.medicationDao().insert(medicationEntity(stock = 12.0))
            val m = db.medicationDao().get(id)!!
            db.medicationDao().updateDetails(
                id,
                "Apap Extra",
                m.substance,
                "1 g",
                m.form,
                m.unit,
                m.kind,
                m.trackStock,
                5,
                m.color,
                "uwaga",
                null,
                null,
            )
            val updated = db.medicationDao().get(id)!!
            assertEquals("Apap Extra", updated.name)
            assertEquals(12.0, updated.stockQuantity, 0.0)
            assertEquals(5, updated.lowStockThresholdDays)
        }

    @Test
    fun deletingMedicationCascades() =
        runTest {
            val medId = db.medicationDao().insert(medicationEntity(stock = 5.0))
            val slotId = db.timeSlotDao().upsert(slotEntity())
            val scheduleId = db.scheduleDao().insert(scheduleEntity(medId, slotId))
            db.stockDao().recordIntake(logEntity(medId, scheduleId))
            db.medicationDao().delete(medId)
            assertTrue(db.scheduleDao().getAll().isEmpty())
            assertTrue(db.intakeLogDao().getAll().isEmpty())
            assertTrue(db.stockDao().getAllMovements().isEmpty())
        }

    @Test
    fun deletingScheduleKeepsHistory() =
        runTest {
            val medId = db.medicationDao().insert(medicationEntity())
            val slotId = db.timeSlotDao().upsert(slotEntity())
            val scheduleId = db.scheduleDao().insert(scheduleEntity(medId, slotId))
            db.stockDao().recordIntake(logEntity(medId, scheduleId))
            db.scheduleDao().delete(scheduleId)
            val log = db.intakeLogDao().getAll().single()
            assertNull(log.scheduleId)
            assertEquals(DAY, log.plannedDate)
        }

    @Test
    fun updatingScheduleDoesNotTouchHistory() =
        runTest {
            val medId = db.medicationDao().insert(medicationEntity())
            val slotId = db.timeSlotDao().upsert(slotEntity())
            val scheduleId = db.scheduleDao().insert(scheduleEntity(medId, slotId, dose = 1.0))
            db.stockDao().recordIntake(logEntity(medId, scheduleId, amount = 1.0))
            db.scheduleDao().update(db.scheduleDao().get(scheduleId)!!.copy(doseAmount = 2.0))
            assertEquals(
                1.0,
                db
                    .intakeLogDao()
                    .getAll()
                    .single()
                    .amount,
                0.0,
            )
        }

    @Test(expected = SQLiteConstraintException::class)
    fun slotInUseCannotBeDeleted() =
        runTest {
            val medId = db.medicationDao().insert(medicationEntity())
            val slotId = db.timeSlotDao().upsert(slotEntity())
            db.scheduleDao().insert(scheduleEntity(medId, slotId))
            db.timeSlotDao().delete(db.timeSlotDao().getAll().single { it.id == slotId })
        }

    @Test
    fun plannedLogsLookupAndRange() =
        runTest {
            val medId = db.medicationDao().insert(medicationEntity())
            val slotId = db.timeSlotDao().upsert(slotEntity())
            val scheduleId = db.scheduleDao().insert(scheduleEntity(medId, slotId))
            db.stockDao().recordIntake(logEntity(medId, scheduleId, date = DAY))
            db.stockDao().recordIntake(logEntity(medId, scheduleId, date = DAY.plusDays(5)))
            assertEquals(DAY, db.intakeLogDao().findPlanned(scheduleId, DAY)!!.plannedDate)
            assertEquals(1, db.intakeLogDao().getPlannedBetween(DAY, DAY.plusDays(1)).size)
        }

    @Test
    fun snoozeReplacesPreviousForSameDose() =
        runTest {
            val medId = db.medicationDao().insert(medicationEntity())
            val slotId = db.timeSlotDao().upsert(slotEntity())
            val scheduleId = db.scheduleDao().insert(scheduleEntity(medId, slotId))
            db.snoozeDao().put(SnoozeEntity(scheduleId, DAY, LocalTime.of(8, 0), Instant.parse("2027-01-04T07:15:00Z")))
            db.snoozeDao().put(SnoozeEntity(scheduleId, DAY, LocalTime.of(8, 0), Instant.parse("2027-01-04T07:30:00Z")))
            assertEquals(
                Instant.parse("2027-01-04T07:30:00Z"),
                db
                    .snoozeDao()
                    .getAll()
                    .single()
                    .remindAt,
            )
            db.snoozeDao().deleteOlderThan(DAY.plusDays(1))
            assertTrue(db.snoozeDao().getAll().isEmpty())
        }
}
