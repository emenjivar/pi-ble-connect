package com.emenjivar.simplebleclient.ble.commands.json

import com.emenjivar.simplebleclient.ble.commands.BleCommand
import com.emenjivar.simplebleclient.ble.commands.jsonServiceUUID
import com.emenjivar.simplebleclient.ble.commands.readNetworkListUUID
import kotlinx.serialization.Serializable
import java.nio.ByteBuffer
import java.nio.ByteOrder

object ReadNetworkList : BleCommand.ReadJSON(
    service = jsonServiceUUID,
    characteristic = readNetworkListUUID
)

object ResetNetworkListOffset : BleCommand.Write<ResetChunkParams>(
    service = jsonServiceUUID,
    characteristic = readNetworkListUUID
) {
    override fun encode(value: ResetChunkParams): ByteArray {
        return ByteBuffer.allocate(8)
            .order(ByteOrder.LITTLE_ENDIAN)
            .putInt(value.chunkSize)
            .putInt(value.offset)
            .array()
    }
}

@Serializable
data class NetworkListModel(val networks: List<NetworkModel>)

@Serializable
data class NetworkModel(
    val ssid: String,
    val signal: Int,
    val security: String
)