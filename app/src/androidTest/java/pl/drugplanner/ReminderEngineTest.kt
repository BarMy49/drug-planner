package pl.drugplanner

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.getSystemService
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import pl.drugplanner.di.AppEntryPoint
import pl.drugplanner.domain.Medication
import pl.drugplanner.domain.RecurrenceType
import pl.drugplanner.domain.Schedule
import pl.drugplanner.domain.TimingType
import pl.drugplanner.reminders.NotificationActionReceiver
import pl.drugplanner.reminders.NotificationPublisher
import java.time.Instant
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/** Powiadomienie o należnej dawce i akcja „Wziąłem” obsłużona przez receiver (bez otwierania aplikacji). */
@RunWith(AndroidJUnit4::class)
class ReminderEngineTest {
    @get:Rule
    val permission: GrantPermissionRule =
        if (Build.VERSION.SDK_INT >= 33) GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS) else GrantPermissionRule.grant()

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val entryPoint = AppEntryPoint.get(context)
    private val nm = context.getSystemService<NotificationManager>()!!
    private var medId = 0L

    @Before
    fun seed() =
        runBlocking {
            val now = LocalTime.now().truncatedTo(ChronoUnit.MINUTES)
            assumeTrue("Test pomija okolice północy", now.isAfter(LocalTime.of(0, 5)))
            val meds = entryPoint.medicationRepository()
            meds.observeAll().first().forEach { meds.delete(it.id) }
            nm.cancelAll()
            entryPoint.settingsRepository().setLastProcessedAt(Instant.now().minusSeconds(3600))
            medId =
                meds.add(
                    Medication(name = "Alarmolek", unit = "tabl.", trackStock = true, createdAt = Instant.EPOCH),
                    listOf(
                        Schedule(
                            medicationId = 0,
                            doseAmount = 1.0,
                            timingType = TimingType.EXACT,
                            exactTime = now.minusMinutes(1),
                            recurrenceType = RecurrenceType.DAILY,
                            startDate = entryPoint.timeProvider().today(),
                        ),
                    ),
                    initialStock = 5.0,
                )
        }

    private fun doseNotifications() = nm.activeNotifications.filter { it.tag == NotificationPublisher.TAG_DOSES }

    @Test
    fun dueDoseIsNotifiedAndTakeActionRecordsIntake() =
        runBlocking {
            entryPoint.reminderEngine().onAlarm()
            val posted = doseNotifications().single()
            val key = NotificationPublisher.keysOf(posted.notification).single()

            val intent =
                Intent(context, NotificationActionReceiver::class.java)
                    .setAction(NotificationActionReceiver.ACTION_TAKE)
                    .putExtra(NotificationPublisher.EXTRA_NOTIFICATION_ID, posted.id)
                    .putExtra(NotificationPublisher.EXTRA_SCHEDULE_IDS, longArrayOf(key.scheduleId))
                    .putExtra(NotificationPublisher.EXTRA_DATES, arrayOf(key.plannedDate.toString()))
            context.sendBroadcast(intent)

            val deadline = System.currentTimeMillis() + 10_000
            while (System.currentTimeMillis() < deadline && entryPoint.medicationRepository().get(medId)!!.stockQuantity != 4.0) {
                Thread.sleep(100)
            }
            assertEquals(4.0, entryPoint.medicationRepository().get(medId)!!.stockQuantity, 0.0)
            while (System.currentTimeMillis() < deadline && doseNotifications().isNotEmpty()) Thread.sleep(100)
            assertTrue(doseNotifications().isEmpty())
        }

    @Test
    fun secondAlarmDoesNotRepeatAlreadyShownReminder() =
        runBlocking {
            entryPoint.reminderEngine().onAlarm()
            nm.cancelAll()
            entryPoint.reminderEngine().onAlarm()
            assertTrue(doseNotifications().isEmpty())
        }
}
