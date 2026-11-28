package pl.drugplanner.ui

import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import pl.drugplanner.R
import pl.drugplanner.domain.DayHistory
import pl.drugplanner.domain.DayMark
import pl.drugplanner.domain.HistoryEntry
import pl.drugplanner.domain.HistoryStatus
import pl.drugplanner.domain.Medication
import pl.drugplanner.ui.history.HistoryContent
import pl.drugplanner.ui.history.HistoryUiState
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

/** Kalendarz historii: znacznik dnia jest czytany przez TalkBack, wybór dnia działa, lista pokazuje wpisy. */
@RunWith(AndroidJUnit4::class)
class HistoryContentTest {
    @get:Rule
    val compose = createComposeRule()

    private fun str(res: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(res)

    @Test
    fun showsMarksAndEntriesAndSelectsDay() {
        val today = LocalDate.of(2027, 1, 20)
        val day = LocalDate.of(2027, 1, 18)
        val med = Medication(id = 1, name = "Testolek", unit = "tabl.", createdAt = Instant.EPOCH)
        val state =
            HistoryUiState(
                month = YearMonth.of(2027, 1),
                today = today,
                selected = day,
                marks = mapOf(day to DayMark.MISSED, today to DayMark.ALL_TAKEN),
                day =
                    DayHistory(
                        day,
                        listOf(HistoryEntry(med, LocalTime.of(8, 0), HistoryStatus.MISSED, 1.0, null, asNeeded = false, logId = null)),
                        DayMark.MISSED,
                    ),
            )
        var clicked: LocalDate? = null
        compose.setContent { HistoryContent(state, onMonth = {}, onSelect = { clicked = it }) }

        compose.onNodeWithContentDescription(str(R.string.history_mark_missed), substring = true).assertIsSelected()
        compose.onNodeWithContentDescription(str(R.string.history_mark_all_taken), substring = true).performClick()
        assertEquals(today, clicked)
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Testolek"))
        compose.onNodeWithText("Testolek").assertExists()
    }
}
