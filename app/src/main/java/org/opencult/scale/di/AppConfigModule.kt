package org.opencult.scale.di

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import org.opencult.scale.core.sync.CloudSyncProvider
import org.opencult.scale.core.sync.SupabaseConfig
import org.opencult.scale.core.sync.SupabaseSyncEngine
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppConfigModule {

    /**
     * Local-first release builds never embed maintainer cloud credentials (`INV-60`).
     * Cloud sync stays strictly dormant until a future user-owned BYOD connection is activated.
     */
    @Provides
    @Singleton
    fun provideSupabaseConfig(): SupabaseConfig = SupabaseConfig.Dormant
}

@Module
@InstallIn(SingletonComponent::class)
abstract class SyncProviderBindingModule {

    @Binds
    @Singleton
    abstract fun bindCloudSyncProvider(impl: SupabaseSyncEngine): CloudSyncProvider
}
