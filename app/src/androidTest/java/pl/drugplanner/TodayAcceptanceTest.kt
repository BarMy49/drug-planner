package pl.drugplanner

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import pl.drugplanner.di.AppEntryPoint
import pl.drugplanner.domain.Medication
import pl.drugplanner.domain.RecurrenceType
import pl.drugplanner.domain.Schedule
import pl.drugplanner.domain.TimingType
import java.time.Instant

/**
 * Kryterium akceptacji M2: lek z dwoma harmonogramami pojawia się na ekranie Dziś,
 * wzięcie zmniejsza zapas, a cofnięcie go przywraca.
 */
@RunWith(AndroidJUnit4::class)
class TodayAcceptanceTest {
    private val entryPoint = AppEntryPoint.get(InstrumentationRegistry.getInstrumentation().targetContext)
    private val meds = entryPoint.medicationRepository()
    private var medId = 0L

    private fun seed() =
        runBlocking {
            meds.observeAll().first().forEach { meds.delete(it.id) }
            val slots = entryPoint.scheduleRepository().getSlots()
            val today = entryPoint.timeProvider().today()
            val schedules =
                listOf(slots.first(), slots.last()).map { slot ->
                    Schedule(
                        medicationId = 0,
                        doseAmount = 0.5,
                        timingType = TimingType.SLOT,
                        slotId = slot.id,
                        recurrenceType = RecurrenceType.DAILY,
                        startDate = today,
                    )
                }
            medId =
                meds.add(
                    Medication(name = "Testolek", unit = "tabl.", trackStock = true, createdAt = Instant.EPOCH),
                    schedules,
                    initialStock = 10.0,
                )
        }

    private val composeRule = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(OnboardingDoneRule { seed() }).around(composeRule)

    private fun str(id: Int) = composeRule.activity.getString(id)

    private fun stock() = runBlocking { meds.get(medId)!!.stockQuantity }

    @Test
    fun medicationWithTwoSchedulesAppearsAndStockFollowsTakeAndUndo() {
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithText("Testolek").fetchSemanticsNodes().size == 2 }
        composeRule.onAllNodesWithText("Testolek").assertCountEquals(2)

        composeRule.onAllNodesWithText(str(R.string.action_taken)).onFirst().performClick()
        composeRule.waitUntil(5_000) { stock() == 9.5 }
        assertEquals(9.5, stock(), 0.0)

        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText(str(R.string.action_undo)))
        composeRule.onAllNodesWithText(str(R.string.action_undo)).onFirst().performClick()
        composeRule.waitUntil(5_000) { stock() == 10.0 }
        assertEquals(10.0, stock(), 0.0)
        composeRule.onNodeWithText(str(R.string.nav_today)).assertExists()
    }
}
