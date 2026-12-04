package com.nendo.argosy.di

import com.nendo.argosy.data.metadata.HasheousClient
import com.nendo.argosy.data.metadata.HasheousClientImpl
import com.nendo.argosy.data.metadata.HttpThumbnailProbe
import com.nendo.argosy.data.metadata.IgdbClient
import com.nendo.argosy.data.metadata.IgdbClientImpl
import com.nendo.argosy.data.metadata.LocalMetadataStore
import com.nendo.argosy.data.metadata.RetroAchievementsLookup
import com.nendo.argosy.data.metadata.RetroAchievementsLookupImpl
import com.nendo.argosy.data.metadata.RoomLocalMetadataStore
import com.nendo.argosy.data.metadata.ThumbnailProbe
import com.nendo.argosy.data.metadata.TitleIdResolver
import com.nendo.argosy.data.metadata.UnboundTitleIdResolver
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class MetadataModule {

    @Binds
    @Singleton
    abstract fun bindHasheousClient(impl: HasheousClientImpl): HasheousClient

    @Binds
    @Singleton
    abstract fun bindIgdbClient(impl: IgdbClientImpl): IgdbClient

    @Binds
    @Singleton
    abstract fun bindRetroAchievementsLookup(impl: RetroAchievementsLookupImpl): RetroAchievementsLookup

    @Binds
    @Singleton
    abstract fun bindThumbnailProbe(impl: HttpThumbnailProbe): ThumbnailProbe

    @Binds
    @Singleton
    abstract fun bindLocalMetadataStore(impl: RoomLocalMetadataStore): LocalMetadataStore

    companion object {

        @Provides
        @Singleton
        fun provideTitleIdResolver(): TitleIdResolver = UnboundTitleIdResolver
    }
}
