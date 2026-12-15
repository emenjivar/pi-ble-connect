package com.emenjivar.simplebleclient.di

import com.emenjivar.simplebleclient.ble.json.ChunkJsonReader
import com.emenjivar.simplebleclient.ble.json.ChunkJsonWriter
import com.emenjivar.simplebleclient.ui.detail.ConnectToWifiUseCase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object UseCaseModule {
    @Provides
    @Singleton
    fun providesConnectToWifiUseCase(
        chunkJsonWriter: ChunkJsonWriter,
        chunkJsonReader: ChunkJsonReader
    ) = ConnectToWifiUseCase(
        chunkJsonWriter = chunkJsonWriter,
        chunkJsonReader = chunkJsonReader
    )
}
