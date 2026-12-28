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
import androidx.work.workDataOf
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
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
            when (val result = updater.update(onProgress = ::report)) {
                is CatalogUpdateResult.Updated, CatalogUpdateResult.UpToDate -> {
                    Result.success()
                }

                is CatalogUpdateResult.Failed -> {
                    // Przy „Synchronizuj teraz” użytkownik czeka na wynik, więc od razu pokazujemy błąd.
                    if (!inputData.getBoolean(KEY_MANUAL, false) && runAttemptCount < MAX_ATTEMPTS) {
                        Result.retry()
                    } else {
                        Result.failure(workDataOf(KEY_REFUSED to (result.error is CatalogHttpException)))
                    }
                }
            }

        private fun report(progress: CatalogProgress) {
            setProgressAsync(workDataOf(KEY_READ to progress.readBytes, KEY_TOTAL to progress.totalBytes))
        }

        companion object {
            const val KEY_READ = "read"
            const val KEY_TOTAL = "total"
            const val KEY_MANUAL = "manual"
            const val KEY_REFUSED = "refused"
            private const val MAX_ATTEMPTS = 3
        }
    }

/** [REFUSED]: rejestr odpowiedział błędem HTTP; [FAILED]: każdy inny błąd (np. brak sieci). */
enum class CatalogSyncState { IDLE, RUNNING, FAILED, REFUSED, SUCCEEDED }

/** [progress] jest znany dopiero, gdy zaczną płynąć dane; wcześniej (łączenie, czekanie na sieć) jest null. */
data class CatalogSyncStatus(
    val state: CatalogSyncState,
    val progress: CatalogProgress? = null,
)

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
                    .setInputData(workDataOf(CatalogSyncWorker.KEY_MANUAL to true))
                    .build()
            workManager.enqueueUniqueWork(ONE_TIME, ExistingWorkPolicy.REPLACE, request)
        }

        fun observeSyncNow(): Flow<CatalogSyncStatus> =
            workManager.getWorkInfosForUniqueWorkFlow(ONE_TIME).map { infos ->
                val info = infos.lastOrNull()
                CatalogSyncStatus(stateOf(info), info?.takeIf { it.state == WorkInfo.State.RUNNING }?.let(::progressOf))
            }

        private fun progressOf(info: WorkInfo): CatalogProgress? {
            val total = info.progress.getLong(CatalogSyncWorker.KEY_TOTAL, 0)
            return if (total > 0) CatalogProgress(info.progress.getLong(CatalogSyncWorker.KEY_READ, 0), total) else null
        }

        private fun stateOf(info: WorkInfo?): CatalogSyncState =
            when (info?.state) {
                WorkInfo.State.RUNNING, WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> {
                    CatalogSyncState.RUNNING
                }

                WorkInfo.State.FAILED -> {
                    if (info.outputData.getBoolean(CatalogSyncWorker.KEY_REFUSED, false)) {
                        CatalogSyncState.REFUSED
                    } else {
                        CatalogSyncState.FAILED
                    }
                }

                WorkInfo.State.SUCCEEDED -> {
                    CatalogSyncState.SUCCEEDED
                }

                WorkInfo.State.CANCELLED, null -> {
                    CatalogSyncState.IDLE
                }
            }

        private fun constraints(type: NetworkType) = Constraints.Builder().setRequiredNetworkType(type).build()

        private companion object {
            const val PERIODIC = "catalog-sync"
            const val ONE_TIME = "catalog-sync-now"
        }
    }
