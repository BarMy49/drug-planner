package pl.drugplanner.data.repo

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import pl.drugplanner.domain.ReminderSettings
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/**
 * Stan zainstalowanego katalogu trzymamy osobno: plik katalogu nie trafia do kopii Androida,
 * więc jego wersja też nie może zostać przywrócona na nowym urządzeniu (patrz res/xml/backup_rules.xml).
 */
private val Context.catalogStateStore: DataStore<Preferences> by preferencesDataStore(name = "catalog_state")

data class AppSettings(
    val reminders: ReminderSettings = ReminderSettings(),
    /** Na ekranie blokady pokazuj wersję publiczną („Czas na leki”) bez nazw leków. */
    val hideNamesOnLockScreen: Boolean = true,
    val onboardingDone: Boolean = false,
    val catalogWifiOnly: Boolean = true,
)

@Singleton
class SettingsRepository
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) {
        private val store = context.settingsStore
        private val catalogState = context.catalogStateStore

        val settings: Flow<AppSettings> =
            store.data.map { p ->
                AppSettings(
                    reminders =
                        ReminderSettings(
                            repeatIntervalMinutes = (p[REPEAT_INTERVAL] ?: DEFAULT.reminders.repeatIntervalMinutes).coerceAtLeast(1),
                            maxRepeats = (p[MAX_REPEATS] ?: DEFAULT.reminders.maxRepeats).coerceAtLeast(0),
                        ),
                    hideNamesOnLockScreen = p[HIDE_NAMES] ?: DEFAULT.hideNamesOnLockScreen,
                    onboardingDone = p[ONBOARDING_DONE] ?: false,
                    catalogWifiOnly = p[CATALOG_WIFI_ONLY] ?: DEFAULT.catalogWifiOnly,
                )
            }

        suspend fun current(): AppSettings = settings.first()

        suspend fun setReminders(value: ReminderSettings) =
            store.edit {
                it[REPEAT_INTERVAL] = value.repeatIntervalMinutes
                it[MAX_REPEATS] = value.maxRepeats
            }

        suspend fun setHideNamesOnLockScreen(value: Boolean) = store.edit { it[HIDE_NAMES] = value }

        suspend fun setOnboardingDone(value: Boolean) = store.edit { it[ONBOARDING_DONE] = value }

        suspend fun setCatalogWifiOnly(value: Boolean) = store.edit { it[CATALOG_WIFI_ONLY] = value }

        /** Wersja zainstalowanego katalogu: data stanu rejestru jako RRRRMMDD (0 = pusty katalog z assets). */
        suspend fun catalogVersion(): Long = catalogState.data.first()[CATALOG_VERSION] ?: 0L

        val catalogVersionFlow: Flow<Long> = catalogState.data.map { it[CATALOG_VERSION] ?: 0L }

        suspend fun setCatalogVersion(value: Long) = catalogState.edit { it[CATALOG_VERSION] = value }

        /** Chwila ostatniego przetworzenia alarmu (żeby nie powtarzać pokazanych przypomnień). */
        suspend fun lastProcessedAt(): Instant? = store.data.first()[LAST_PROCESSED]?.let(Instant::ofEpochMilli)

        suspend fun setLastProcessedAt(value: Instant) = store.edit { it[LAST_PROCESSED] = value.toEpochMilli() }

        /** Dni, w których pokazano ostrzeżenie o zapasie, zapisane jako „medId:data”. */
        suspend fun lowStockNotifiedOn(medicationId: Long): LocalDate? =
            store.data
                .first()[LOW_STOCK_NOTIFIED]
                ?.firstOrNull { it.startsWith("$medicationId:") }
                ?.substringAfter(':')
                ?.let(LocalDate::parse)

        suspend fun setLowStockNotifiedOn(
            medicationId: Long,
            date: LocalDate,
        ) = store.edit { p ->
            val others = p[LOW_STOCK_NOTIFIED].orEmpty().filterNot { it.startsWith("$medicationId:") }
            p[LOW_STOCK_NOTIFIED] = (others + "$medicationId:$date").toSet()
        }

        private companion object {
            val DEFAULT = AppSettings()
            val REPEAT_INTERVAL = intPreferencesKey("reminder_repeat_interval_minutes")
            val MAX_REPEATS = intPreferencesKey("reminder_max_repeats")
            val HIDE_NAMES = booleanPreferencesKey("hide_names_on_lock_screen")
            val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
            val CATALOG_WIFI_ONLY = booleanPreferencesKey("catalog_wifi_only")
            val LAST_PROCESSED = longPreferencesKey("last_processed_at")
            val LOW_STOCK_NOTIFIED = stringSetPreferencesKey("low_stock_notified")
            val CATALOG_VERSION = longPreferencesKey("catalog_version")
        }
    }
