package pl.drugplanner.backup

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import pl.drugplanner.domain.IntakeStatus
import pl.drugplanner.domain.MealRelation
import pl.drugplanner.domain.MedicationForm
import pl.drugplanner.domain.MedicationKind
import pl.drugplanner.domain.RecurrenceType
import pl.drugplanner.domain.StockReason
import pl.drugplanner.domain.TimingType
import java.time.LocalDate
import java.time.LocalTime

/**
 * Format pliku kopii zapasowej. Daty i godziny jako tekst ISO, chwile jako milisekundy epoki,
 * tak jak w bazie. Zmiana formatu wymaga podniesienia [Backup.CURRENT_SCHEMA] i obsługi starszych wersji.
 */
@Serializable
data class Backup(
    val schemaVersion: Int = CURRENT_SCHEMA,
    val app: String = APP_ID,
    val exportedAt: Long,
    val medications: List<MedicationDto>,
    val timeSlots: List<TimeSlotDto>,
    val schedules: List<ScheduleDto>,
    val intakeLogs: List<IntakeLogDto>,
    val stockMovements: List<StockMovementDto>,
) {
    companion object {
        const val CURRENT_SCHEMA = 1
        const val APP_ID = "pl.drugplanner"
    }
}

@Serializable
data class MedicationDto(
    val id: Long,
    val name: String,
    val substance: String? = null,
    val strength: String? = null,
    val form: MedicationForm,
    val unit: String,
    val kind: MedicationKind,
    val stockQuantity: Double,
    val trackStock: Boolean,
    val lowStockThresholdDays: Int,
    val color: Int,
    val notes: String? = null,
    val catalogProductId: String? = null,
    val catalogEan: String? = null,
    val isArchived: Boolean,
    val createdAt: Long,
)

@Serializable
data class TimeSlotDto(
    val id: Long,
    val label: String,
    val time: String,
    val sortOrder: Int,
)

@Serializable
data class ScheduleDto(
    val id: Long,
    val medicationId: Long,
    val doseAmount: Double,
    val timingType: TimingType,
    val slotId: Long? = null,
    val exactTime: String? = null,
    val mealRelation: MealRelation,
    val mealOffsetMinutes: Int,
    val recurrenceType: RecurrenceType,
    val weekdaysMask: Int,
    val intervalDays: Int,
    val startDate: String,
    val endDate: String? = null,
    val isActive: Boolean,
)

@Serializable
data class IntakeLogDto(
    val id: Long,
    val medicationId: Long,
    val scheduleId: Long? = null,
    val plannedDate: String? = null,
    val plannedTime: String? = null,
    val status: IntakeStatus,
    val amount: Double,
    val actedAt: Long,
)

@Serializable
data class StockMovementDto(
    val id: Long,
    val medicationId: Long,
    val delta: Double,
    val reason: StockReason,
    val intakeLogId: Long? = null,
    val at: Long,
)

class BackupFormatException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

object BackupCodec {
    @OptIn(ExperimentalSerializationApi::class)
    private val json =
        Json {
            prettyPrint = true
            prettyPrintIndent = "  "
            ignoreUnknownKeys = true
            explicitNulls = false
            encodeDefaults = true
        }

    fun encode(backup: Backup): String = json.encodeToString(Backup.serializer(), backup)

    fun decode(text: String): Backup {
        val backup =
            try {
                json.decodeFromString(Backup.serializer(), text)
            } catch (e: Exception) {
                throw BackupFormatException("Not a valid backup file", e)
            }
        if (backup.app != Backup.APP_ID) throw BackupFormatException("Backup from another app: ${backup.app}")
        if (backup.schemaVersion >
            Backup.CURRENT_SCHEMA
        ) {
            throw BackupFormatException("Backup schema ${backup.schemaVersion} is newer than supported")
        }
        validate(backup)
        return backup
    }

    /** Spójność odwołań: każdy harmonogram, wpis i ruch wskazuje istniejący lek (i porę, harmonogram, wpis). */
    private fun validate(b: Backup) {
        val meds = b.medications.map { it.id }.toSet()
        val slots = b.timeSlots.map { it.id }.toSet()
        val schedules = b.schedules.map { it.id }.toSet()
        val logs = b.intakeLogs.map { it.id }.toSet()

        fun check(
            ok: Boolean,
            what: String,
        ) {
            if (!ok) throw BackupFormatException("Inconsistent backup: $what")
        }
        check(meds.size == b.medications.size && schedules.size == b.schedules.size && logs.size == b.intakeLogs.size, "duplicate ids")
        b.schedules.forEach { check(it.medicationId in meds && (it.slotId == null || it.slotId in slots), "schedule ${it.id}") }
        b.intakeLogs.forEach { check(it.medicationId in meds && (it.scheduleId == null || it.scheduleId in schedules), "log ${it.id}") }
        b.stockMovements.forEach {
            check(
                it.medicationId in meds && (it.intakeLogId == null || it.intakeLogId in logs),
                "movement ${it.id}",
            )
        }

        // Daty i godziny muszą dać się odczytać, zanim cokolwiek trafi do bazy.
        fun parses(block: () -> Unit): Boolean = runCatching(block).isSuccess
        b.timeSlots.forEach { check(parses { LocalTime.parse(it.time) }, "slot ${it.id}") }
        b.schedules.forEach { s ->
            check(
                s.doseAmount > 0 &&
                    parses {
                        s.exactTime?.let(LocalTime::parse)
                        LocalDate.parse(s.startDate)
                        s.endDate?.let(LocalDate::parse)
                    },
                "schedule ${s.id}",
            )
        }
        b.intakeLogs.forEach { l ->
            check(
                parses {
                    l.plannedDate?.let(LocalDate::parse)
                    l.plannedTime?.let(LocalTime::parse)
                },
                "log ${l.id}",
            )
        }
        b.medications.forEach { check(it.stockQuantity.isFinite() && it.name.isNotBlank(), "medication ${it.id}") }
    }
}
