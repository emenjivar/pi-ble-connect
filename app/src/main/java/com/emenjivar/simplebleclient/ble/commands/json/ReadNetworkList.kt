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

/**
 * @param channel WI-FI channel used on this network, 1-14 is **2.4 GHz** and 32 or above is **5 GHz**
 */
@Serializable
data class NetworkModel(
    val ssid: String,
    val bssid: String,
    val signal: Int,
    val security: String,
    val channel: Int,
    val active: Boolean = false
) {
    val band = when (channel) {
        in 1..14 -> "2.4GHz"
        else -> "5GHz"
    }
}