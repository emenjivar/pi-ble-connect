package com.emenjivar.simplebleclient.ble.commands.json

import com.emenjivar.simplebleclient.ble.commands.BleCommand
import com.emenjivar.simplebleclient.ble.commands.jsonServiceUUID
import com.emenjivar.simplebleclient.ble.commands.readNetworkStateUUID
import kotlinx.serialization.Serializable

object ReadConnectionState : BleCommand.ReadJSON(
    service = jsonServiceUUID,
    characteristic = readNetworkStateUUID
)

object ResetConnectionState : BleCommand.ResetJSONOffset(
    service = jsonServiceUUID,
    characteristic = readNetworkStateUUID
)

@Serializable
data class ConnectionStateModel(
    val ssid: String,
    val state: String,
    val errorMessage: String? = null
)