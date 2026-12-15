package com.emenjivar.simplebleclient.ble.commands.json

import com.emenjivar.simplebleclient.ble.commands.BleCommand
import com.emenjivar.simplebleclient.ble.commands.jsonServiceUUID
import com.emenjivar.simplebleclient.ble.commands.writeWifiCredentialsUUID
import kotlinx.serialization.Serializable

object WriteWifiCredentials : BleCommand.WriteJSON(
    service = jsonServiceUUID,
    characteristic = writeWifiCredentialsUUID
)

@Serializable
data class WifiCredentialsModel(
    val ssid: String,
    val bssid: String,
    val password: String // TODO: should be encrypted somewhere
)