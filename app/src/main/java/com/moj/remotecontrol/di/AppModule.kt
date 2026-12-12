package com.moj.remotecontrol.di

import com.moj.remotecontrol.core.common.DefaultDispatcherProvider
import com.moj.remotecontrol.core.common.DispatcherProvider
import com.moj.remotecontrol.core.preferences.DataStoreSettingsRepository
import com.moj.remotecontrol.core.preferences.SettingsRepository
import com.moj.remotecontrol.domain.repository.BluetoothRemoteInputRepository
import com.moj.remotecontrol.domain.repository.RemoteInputRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class AppModule {

    @Binds
    @Singleton
    abstract fun bindDispatcherProvider(
        impl: DefaultDispatcherProvider
    ): DispatcherProvider

    @Binds
    @Singleton
    abstract fun bindSettingsRepository(
        impl: DataStoreSettingsRepository
    ): SettingsRepository

    @Binds
    @Singleton
    abstract fun bindRemoteInputRepository(
        impl: BluetoothRemoteInputRepository
    ): RemoteInputRepository
}
