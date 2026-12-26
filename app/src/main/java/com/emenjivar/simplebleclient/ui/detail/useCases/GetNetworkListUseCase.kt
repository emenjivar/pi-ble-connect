package com.emenjivar.simplebleclient.ui.detail.useCases

import com.emenjivar.simplebleclient.ble.commands.json.NetworkModel
import com.emenjivar.simplebleclient.ble.commands.json.ReadNetworkList
import com.emenjivar.simplebleclient.ble.commands.json.ResetNetworkListOffset
import com.emenjivar.simplebleclient.ble.json.ChunkJsonReader
import com.emenjivar.simplebleclient.useCases.SuspendUseCase
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GetNetworkListUseCase @Inject constructor(
    private val chunkJsonReader: ChunkJsonReader
) : SuspendUseCase<Unit, List<NetworkModel>> {
    override suspend fun execute(params: Unit): List<NetworkModel> {
        val networkList = chunkJsonReader.read<List<NetworkModel>>(
            readCommand = ReadNetworkList,
            resetCommand = ResetNetworkListOffset
        )
        return networkList
    }
}
