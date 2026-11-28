package pl.drugplanner.data.repo

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/** Źródło czasu. Strefa jest odczytywana przy każdym wywołaniu, bo użytkownik może ją zmienić w trakcie działania. */
interface TimeProvider {
    fun now(): Instant

    fun zone(): ZoneId

    fun today(): LocalDate = now().atZone(zone()).toLocalDate()
}

@Singleton
class SystemTimeProvider
    @Inject
    constructor() : TimeProvider {
        override fun now(): Instant = Instant.now()

        override fun zone(): ZoneId = ZoneId.systemDefault()
    }
