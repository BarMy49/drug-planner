package pl.drugplanner.data.repo

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Sygnał „dane się zmieniły”, wysyłany przez repozytoria po każdym zapisie. Subskrybenci
 * (planowanie alarmów, odświeżanie widgetu) reagują na niego w jednym miejscu.
 */
@Singleton
class DataChanges
    @Inject
    constructor() {
        private val flow = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

        val changes: SharedFlow<Unit> = flow.asSharedFlow()

        fun notifyChanged() {
            flow.tryEmit(Unit)
        }
    }
