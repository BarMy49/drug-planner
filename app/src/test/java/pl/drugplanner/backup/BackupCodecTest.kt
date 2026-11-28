package pl.drugplanner.backup

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import pl.drugplanner.domain.IntakeStatus
import pl.drugplanner.domain.MealRelation
import pl.drugplanner.domain.MedicationForm
import pl.drugplanner.domain.MedicationKind
import pl.drugplanner.domain.RecurrenceType
import pl.drugplanner.domain.StockReason
import pl.drugplanner.domain.TimingType

class BackupCodecTest {
    private val med =
        MedicationDto(
            id = 1,
            name = "Lek testowy",
            form = MedicationForm.TABLET,
            unit = "tabl.",
            kind = MedicationKind.MEDICINE,
            stockQuantity = 12.5,
            trackStock = true,
            lowStockThresholdDays = 7,
            color = 0,
            notes = "notatka z „cudzysłowem” i \"znakami\"",
            isArchived = false,
            createdAt = 1_000,
        )
    private val slot = TimeSlotDto(1, "Rano", "08:00", 0)
    private val schedule =
        ScheduleDto(
            id = 1,
            medicationId = 1,
            doseAmount = 0.5,
            timingType = TimingType.SLOT,
            slotId = 1,
            mealRelation = MealRelation.BEFORE,
            mealOffsetMinutes = 30,
            recurrenceType = RecurrenceType.DAILY,
            weekdaysMask = 0,
            intervalDays = 1,
            startDate = "2027-01-04",
            isActive = true,
        )
    private val log = IntakeLogDto(1, 1, 1, "2027-01-04", "08:00", IntakeStatus.TAKEN, 0.5, 2_000)
    private val movement = StockMovementDto(1, 1, -0.5, StockReason.INTAKE, 1, 2_000)
    private val backup =
        Backup(
            exportedAt = 3_000,
            medications = listOf(med),
            timeSlots = listOf(slot),
            schedules = listOf(schedule),
            intakeLogs = listOf(log),
            stockMovements = listOf(movement),
        )

    @Test
    fun `encode then decode gives the same backup`() {
        assertEquals(backup, BackupCodec.decode(BackupCodec.encode(backup)))
    }

    @Test
    fun `unknown fields from a newer minor version are ignored`() {
        val text = BackupCodec.encode(backup).replaceFirst("{", "{\n  \"futureField\": 42,")
        assertEquals(backup, BackupCodec.decode(text))
    }

    @Test
    fun `garbage, other app and newer schema are rejected`() {
        assertThrows<BackupFormatException> { BackupCodec.decode("not json") }
        assertThrows<BackupFormatException> { BackupCodec.decode(BackupCodec.encode(backup.copy(app = "other.app"))) }
        assertThrows<BackupFormatException> { BackupCodec.decode(BackupCodec.encode(backup.copy(schemaVersion = 99))) }
    }

    @Test
    fun `broken references and unreadable dates are rejected`() {
        val badRef = backup.copy(schedules = listOf(schedule.copy(medicationId = 7)))
        val badTime = backup.copy(timeSlots = listOf(slot.copy(time = "25:99")))
        val badDate = backup.copy(intakeLogs = listOf(log.copy(plannedDate = "jutro")))
        val dupIds = backup.copy(medications = listOf(med, med))
        listOf(badRef, badTime, badDate, dupIds).forEach { b ->
            assertThrows<BackupFormatException> { BackupCodec.decode(BackupCodec.encode(b)) }
        }
    }
}
