package com.emenjivar.simplebleclient.ui.detail.useCases

import com.emenjivar.simplebleclient.ble.commands.json.NetworkStateModel
import com.emenjivar.simplebleclient.ble.commands.json.ReadNetworkState
import com.emenjivar.simplebleclient.ble.commands.json.ResetNetworkState
import com.emenjivar.simplebleclient.ble.json.ChunkJsonReader
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GetNetworkStateUseCase @Inject constructor(
    private val chunkJsonReader: ChunkJsonReader
) {

    suspend fun execute(): NetworkStateModel {
        val state = chunkJsonReader.read<NetworkStateModel>(
            readCommand = ReadNetworkState,
            resetCommand = ResetNetworkState
        )

        return state
    }
}