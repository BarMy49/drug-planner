package pl.drugplanner.di

import android.content.Context
import androidx.room.Room
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import pl.drugplanner.data.db.AppDatabase
import pl.drugplanner.data.db.DefaultSlotsCallback
import pl.drugplanner.data.repo.SystemTimeProvider
import pl.drugplanner.data.repo.TimeProvider
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataModule {
    @Provides
    @Singleton
    fun appDatabase(
        @ApplicationContext context: Context,
    ): AppDatabase =
        Room
            .databaseBuilder(context, AppDatabase::class.java, AppDatabase.NAME)
            .addMigrations(*AppDatabase.MIGRATIONS)
            .addCallback(DefaultSlotsCallback(context))
            .build()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class TimeModule {
    @Binds
    abstract fun timeProvider(impl: SystemTimeProvider): TimeProvider
}
