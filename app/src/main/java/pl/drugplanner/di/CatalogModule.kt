package pl.drugplanner.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import pl.drugplanner.data.catalog.CatalogDownloader
import pl.drugplanner.data.catalog.HttpCatalogDownloader

@Module
@InstallIn(SingletonComponent::class)
abstract class CatalogModule {
    @Binds
    abstract fun downloader(impl: HttpCatalogDownloader): CatalogDownloader
}
