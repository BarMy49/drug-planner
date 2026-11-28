package pl.drugplanner.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [
        MedicationEntity::class,
        TimeSlotEntity::class,
        ScheduleEntity::class,
        IntakeLogEntity::class,
        StockMovementEntity::class,
        SnoozeEntity::class,
    ],
    version = AppDatabase.VERSION,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun medicationDao(): MedicationDao

    abstract fun timeSlotDao(): TimeSlotDao

    abstract fun scheduleDao(): ScheduleDao

    abstract fun intakeLogDao(): IntakeLogDao

    abstract fun snoozeDao(): SnoozeDao

    abstract fun stockDao(): StockDao

    abstract fun backupDao(): BackupDao

    companion object {
        const val NAME = "app.db"
        const val VERSION = 1

        /** Migracje kolejnych wersji schematu. Każda nowa migracja wymaga testu w MigrationTest. */
        val MIGRATIONS: Array<androidx.room.migration.Migration> = emptyArray()
    }
}
