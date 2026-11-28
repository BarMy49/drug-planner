package pl.drugplanner.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import dagger.multibindings.Multibinds
import pl.drugplanner.reminders.DataRefreshListener
import pl.drugplanner.widget.WidgetRefresher

@Module
@InstallIn(SingletonComponent::class)
abstract class ReminderModule {
    @Multibinds
    abstract fun refreshListeners(): Set<DataRefreshListener>

    @Binds
    @IntoSet
    abstract fun widgetRefresher(impl: WidgetRefresher): DataRefreshListener
}
