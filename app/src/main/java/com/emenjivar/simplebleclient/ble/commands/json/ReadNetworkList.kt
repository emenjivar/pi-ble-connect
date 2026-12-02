package com.emenjivar.simplebleclient.ble.commands.json

import com.emenjivar.simplebleclient.ble.commands.BleCommand
import com.emenjivar.simplebleclient.ble.commands.jsonServiceUUID
import com.emenjivar.simplebleclient.ble.commands.readNetworkListUUID
import kotlinx.serialization.Serializable

object ReadNetworkList : BleCommand.ReadJSON(
    service = jsonServiceUUID,
    characteristic = readNetworkListUUID
)

object ResetNetworkListOffset : BleCommand.ResetJSONOffset(
    service = jsonServiceUUID,
    characteristic = readNetworkListUUID
)

@Serializable
data class NetworkModel(
    val ssid: String,
    val bssid: String,
    val signal: Int,
    val security: String
)