package pl.drugplanner.di

import android.content.Context
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import pl.drugplanner.data.repo.IntakeRepository
import pl.drugplanner.data.repo.MedicationRepository
import pl.drugplanner.data.repo.ScheduleRepository
import pl.drugplanner.data.repo.TimeProvider

/** Dostęp do zależności tam, gdzie Hilt nie wstrzykuje (widget Glance, receivery, testy). */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface AppEntryPoint {
    fun medicationRepository(): MedicationRepository

    fun scheduleRepository(): ScheduleRepository

    fun intakeRepository(): IntakeRepository

    fun timeProvider(): TimeProvider

    companion object {
        fun get(context: Context): AppEntryPoint =
            EntryPointAccessors.fromApplication(context.applicationContext, AppEntryPoint::class.java)
    }
}
