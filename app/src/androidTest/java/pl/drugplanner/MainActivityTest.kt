package pl.drugplanner

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** M0: aplikacja uruchamia się z dolną nawigacją, a przełączanie zakładek działa. */
@RunWith(AndroidJUnit4::class)
class MainActivityTest {
    private val composeRule = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(OnboardingDoneRule()).around(composeRule)

    private fun str(id: Int) = composeRule.activity.getString(id)

    @Test
    fun startsOnTodayWithBottomNavigation() {
        composeRule.onNodeWithText(str(R.string.nav_today)).assertIsDisplayed().assertIsSelected()
        composeRule.onNodeWithText(str(R.string.nav_medications)).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.nav_history)).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.nav_settings)).assertIsDisplayed()
    }

    @Test
    fun switchesTabs() {
        composeRule.onNodeWithText(str(R.string.nav_settings)).performClick()
        composeRule.onNodeWithText(str(R.string.settings_slots_title)).assertIsDisplayed()
    }
}
