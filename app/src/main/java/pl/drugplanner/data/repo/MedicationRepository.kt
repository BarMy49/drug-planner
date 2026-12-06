package pl.drugplanner.data.repo

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import pl.drugplanner.data.db.AppDatabase
import pl.drugplanner.data.db.StockMovementEntity
import pl.drugplanner.data.db.toDomain
import pl.drugplanner.data.db.toEntity
import pl.drugplanner.domain.Medication
import pl.drugplanner.domain.Schedule
import pl.drugplanner.domain.StockMath
import pl.drugplanner.domain.StockMovement
import pl.drugplanner.domain.StockReason
import pl.drugplanner.log.AppLog
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MedicationRepository
    @Inject
    constructor(
        private val db: AppDatabase,
        private val time: TimeProvider,
        private val changes: DataChanges,
    ) {
        private val medicationDao = db.medicationDao()
        private val scheduleDao = db.scheduleDao()
        private val stockDao = db.stockDao()

        fun observeAll(): Flow<List<Medication>> = medicationDao.observeAll().map { list -> list.map { it.toDomain() } }

        fun observe(id: Long): Flow<Medication?> = medicationDao.observe(id).map { it?.toDomain() }

        suspend fun get(id: Long): Medication? = medicationDao.get(id)?.toDomain()

        fun observeSchedules(medicationId: Long): Flow<List<Schedule>> =
            scheduleDao.observeForMedication(medicationId).map { list -> list.map { it.toDomain() } }

        fun observeMovements(medicationId: Long): Flow<List<StockMovement>> =
            stockDao.observeMovements(medicationId).map { list -> list.map { it.toDomain() } }

        /**
         * Dodaje lek razem z harmonogramami. Początkowy zapas trafia do dziennika jako ruch REFILL,
         * żeby stan zawsze dał się odtworzyć z ruchów.
         */
        suspend fun add(
            medication: Medication,
            schedules: List<Schedule>,
            initialStock: Double,
        ): Long {
            val id =
                db.withTransaction {
                    val medId = medicationDao.insert(medication.copy(id = 0, stockQuantity = 0.0, createdAt = time.now()).toEntity())
                    schedules.forEach { scheduleDao.insert(it.copy(id = 0, medicationId = medId).toEntity()) }
                    if (initialStock != 0.0) {
                        stockDao.addMovement(
                            StockMovementEntity(
                                medicationId = medId,
                                delta = StockMath.round(initialStock),
                                reason = StockReason.REFILL,
                                intakeLogId = null,
                                at = time.now(),
                            ),
                        )
                    }
                    medId
                }
            AppLog.i("Medication", "Dodano lek ${medication.name} id=$id, harmonogramów=${schedules.size}, zapas=$initialStock")
            changes.notifyChanged()
            return id
        }

        /** Zmienia dane opisowe leku. Zapas zmienia się tylko przez [refill] i [correctStock]. */
        suspend fun updateDetails(medication: Medication) {
            with(medication) {
                medicationDao.updateDetails(
                    id,
                    name,
                    substance,
                    strength,
                    form,
                    unit,
                    kind,
                    trackStock,
                    lowStockThresholdDays,
                    color,
                    notes,
                    catalogProductId,
                    catalogEan,
                )
            }
            AppLog.i("Medication", "Zmieniono lek ${medication.name} id=${medication.id}")
            changes.notifyChanged()
        }

        suspend fun setArchived(
            id: Long,
            archived: Boolean,
        ) {
            medicationDao.setArchived(id, archived)
            AppLog.i("Medication", "Lek id=$id archiwum=$archived")
            changes.notifyChanged()
        }

        /** Usuwa lek wraz z harmonogramami, historią i ruchami zapasu (kaskadowo). */
        suspend fun delete(id: Long) {
            medicationDao.delete(id)
            AppLog.i("Medication", "Usunięto lek id=$id")
            changes.notifyChanged()
        }

        suspend fun refill(
            id: Long,
            amount: Double,
        ) {
            require(amount > 0) { "Refill amount must be positive" }
            stockDao.addMovement(StockMovementEntity(0, id, StockMath.round(amount), StockReason.REFILL, null, time.now()))
            AppLog.i("Medication", "Uzupełniono zapas leku id=$id o $amount")
            changes.notifyChanged()
        }

        /** Ustawia zapas na [target]; w dzienniku zostaje ruch CORRECTION o różnicę. */
        suspend fun correctStock(
            id: Long,
            target: Double,
        ) {
            db.withTransaction {
                val current = medicationDao.get(id)?.stockQuantity ?: return@withTransaction
                val delta = StockMath.correctionDelta(current, target)
                if (delta != 0.0) {
                    stockDao.addMovement(StockMovementEntity(0, id, delta, StockReason.CORRECTION, null, time.now()))
                }
            }
            changes.notifyChanged()
        }
    }
