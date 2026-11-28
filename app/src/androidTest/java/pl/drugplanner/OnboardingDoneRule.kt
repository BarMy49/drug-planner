package pl.drugplanner

import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.rules.ExternalResource
import pl.drugplanner.di.AppEntryPoint

/** Oznacza onboarding jako zakończony, zanim reguła Compose uruchomi aktywność. */
class OnboardingDoneRule(
    private val before: suspend (AppEntryPoint) -> Unit = {},
) : ExternalResource() {
    override fun before() {
        val entryPoint = AppEntryPoint.get(InstrumentationRegistry.getInstrumentation().targetContext)
        runBlocking {
            entryPoint.settingsRepository().setOnboardingDone(true)
            before(entryPoint)
        }
    }
}
