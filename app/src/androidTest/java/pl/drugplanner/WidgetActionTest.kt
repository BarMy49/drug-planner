package pl.drugplanner

import androidx.glance.GlanceId
import androidx.glance.action.actionParametersOf
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import pl.drugplanner.di.AppEntryPoint
import pl.drugplanner.domain.DoseCalculator
import pl.drugplanner.domain.Medication
import pl.drugplanner.domain.RecurrenceType
import pl.drugplanner.domain.Schedule
import pl.drugplanner.domain.TimingType
import pl.drugplanner.widget.MarkTakenAction
import pl.drugplanner.widget.WidgetModel
import java.time.Instant

/** Kryterium M4: ✓ na widgecie zapisuje dawkę i zmniejsza zapas, a stan widgetu jest zgodny z ekranem Dziś. */
@RunWith(AndroidJUnit4::class)
class WidgetActionTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val entryPoint = AppEntryPoint.get(context)

    private object TestGlanceId : GlanceId

    @Test
    fun checkMarksDoseTakenAndDecreasesStock() =
        runBlocking {
            val meds = entryPoint.medicationRepository()
            meds.observeAll().first().forEach { meds.delete(it.id) }
            val time = entryPoint.timeProvider()
            val slot = entryPoint.scheduleRepository().getSlots().first()
            val medId =
                meds.add(
                    Medication(name = "Widgetolek", unit = "tabl.", trackStock = true, createdAt = Instant.EPOCH),
                    listOf(
                        Schedule(
                            medicationId = 0,
                            doseAmount = 0.5,
                            timingType = TimingType.SLOT,
                            slotId = slot.id,
                            recurrenceType = RecurrenceType.DAILY,
                            startDate = time.today(),
                        ),
                    ),
                    initialStock = 3.0,
                )
            val today = time.today()
            val before =
                WidgetModel.build(
                    entryPoint.intakeRepository().observeInput(today, today.plusDays(1)).first(),
                    time.now(),
                    time.zone(),
                )
            val dose = before.groups.flatMap { it.doses }.single { it.medication.id == medId }

            MarkTakenAction().onAction(
                context,
                TestGlanceId,
                actionParametersOf(MarkTakenAction.SCHEDULE_ID to dose.schedule.id, MarkTakenAction.DATE to dose.plannedDate.toString()),
            )

            assertEquals(2.5, meds.get(medId)!!.stockQuantity, 0.0)
            val input = entryPoint.intakeRepository().observeInput(today, today.plusDays(1)).first()
            val after = WidgetModel.build(input, time.now(), time.zone())
            assertTrue(after.groups.flatMap { it.doses }.none { it.medication.id == medId })
            // Ekran Dziś liczy z tych samych danych: dawka jest wzięta.
            val todayDose = DoseCalculator().dosesFor(today, input, time.now(), time.zone()).single { it.medication.id == medId }
            assertTrue(todayDose.isConfirmed)
        }
}
