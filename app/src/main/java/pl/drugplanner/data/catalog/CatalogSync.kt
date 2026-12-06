package pl.drugplanner.data.catalog

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import pl.drugplanner.log.AppLog
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@HiltWorker
class CatalogSyncWorker
    @AssistedInject
    constructor(
        @Assisted context: Context,
        @Assisted params: WorkerParameters,
        private val updater: CatalogUpdater,
    ) : CoroutineWorker(context, params) {
        override suspend fun doWork(): Result =
            when (val result = updater.update()) {
                is CatalogUpdateResult.Updated, CatalogUpdateResult.UpToDate, CatalogUpdateResult.Incompatible -> {
                    AppLog.i("Catalog", "Synchronizacja katalogu: $result")
                    Result.success()
                }
                is CatalogUpdateResult.Failed -> {
                    AppLog.w("Catalog", "Synchronizacja katalogu nieudana (próba ${runAttemptCount + 1})", result.error)
                    if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.failure()
                }
            }

        private companion object {
            const val MAX_ATTEMPTS = 3
        }
    }

enum class CatalogSyncState { IDLE, RUNNING, FAILED, SUCCEEDED }

@Singleton
class CatalogSyncScheduler
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        private val workManager get() = WorkManager.getInstance(context)

        /** Synchronizacja co 7 dni; domyślnie tylko przez sieć bez limitu (Wi-Fi). */
        fun schedulePeriodic(wifiOnly: Boolean) {
            val request =
                PeriodicWorkRequestBuilder<CatalogSyncWorker>(7, TimeUnit.DAYS)
                    .setConstraints(constraints(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED))
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.HOURS)
                    .build()
            workManager.enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.UPDATE, request)
        }

        /** „Synchronizuj teraz” na żądanie użytkownika: wystarczy dowolna sieć. */
        fun syncNow() {
            val request =
                OneTimeWorkRequestBuilder<CatalogSyncWorker>()
                    .setConstraints(constraints(NetworkType.CONNECTED))
                    .build()
            workManager.enqueueUniqueWork(ONE_TIME, ExistingWorkPolicy.REPLACE, request)
        }

        fun observeSyncNow(): Flow<CatalogSyncState> =
            workManager.getWorkInfosForUniqueWorkFlow(ONE_TIME).map { infos ->
                when (infos.lastOrNull()?.state) {
                    WorkInfo.State.RUNNING, WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> CatalogSyncState.RUNNING
                    WorkInfo.State.FAILED -> CatalogSyncState.FAILED
                    WorkInfo.State.SUCCEEDED -> CatalogSyncState.SUCCEEDED
                    WorkInfo.State.CANCELLED, null -> CatalogSyncState.IDLE
                }
            }

        private fun constraints(type: NetworkType) = Constraints.Builder().setRequiredNetworkType(type).build()

        private companion object {
            const val PERIODIC = "catalog-sync"
            const val ONE_TIME = "catalog-sync-now"
        }
    }
