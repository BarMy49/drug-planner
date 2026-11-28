package pl.drugplanner.ui.common

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.time.Instant

/** Emituje bieżący czas co [periodMillis], żeby statusy dawek (DUE → OVERDUE) i data odświeżały się same. */
fun ticker(
    periodMillis: Long = 30_000,
    now: () -> Instant,
): Flow<Instant> =
    flow {
        while (true) {
            emit(now())
            delay(periodMillis)
        }
    }
