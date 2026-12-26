package com.emenjivar.simplebleclient.ble.commands.json

import com.emenjivar.simplebleclient.ble.commands.BleCommand
import com.emenjivar.simplebleclient.ble.commands.networkStateServiceUUID
import com.emenjivar.simplebleclient.ble.commands.networkStateUUID
import kotlinx.serialization.Serializable

object ReadNetworkState : BleCommand.ReadJSON(
    service = networkStateServiceUUID,
    characteristic = networkStateUUID
)

 object ResetNetworkState : BleCommand.ResetJSONOffset(
     service = networkStateServiceUUID,
     characteristic = networkStateUUID
 )

@Serializable
data class NetworkStateModel(
    val ip: String,
    val ssid: String
)
