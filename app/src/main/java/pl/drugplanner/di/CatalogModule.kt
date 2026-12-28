package pl.drugplanner.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import pl.drugplanner.data.catalog.CatalogSource
import pl.drugplanner.data.catalog.HttpCatalogSource

@Module
@InstallIn(SingletonComponent::class)
abstract class CatalogModule {
    @Binds
    abstract fun source(impl: HttpCatalogSource): CatalogSource
}
