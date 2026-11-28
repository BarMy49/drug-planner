package pl.drugplanner.di

import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.Multibinds
import pl.drugplanner.reminders.DataRefreshListener

@Module
@InstallIn(SingletonComponent::class)
abstract class ReminderModule {
    /** Pusty zbiór, dopóki żaden moduł (np. widget) nie doda odbiorcy. */
    @Multibinds
    abstract fun refreshListeners(): Set<DataRefreshListener>
}
