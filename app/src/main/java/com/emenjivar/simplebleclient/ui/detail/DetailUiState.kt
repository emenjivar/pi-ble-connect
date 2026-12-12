package com.emenjivar.simplebleclient.ui.detail

import com.emenjivar.simplebleclient.ble.model.BleConnectionState
import com.emenjivar.simplebleclient.ble.commands.LEDCommand
import com.emenjivar.simplebleclient.ble.commands.json.NetworkModel
import com.emenjivar.simplebleclient.ui.StateResult

data class DetailUiState(
    val macAddress: String = "N/A",
    val deviceName: String = "",
    val ssid: String = "N/A",
    val ipAddress: String = "N/A",
    val ledState: LEDCommand = LEDCommand.OFF,
    val connectionState: BleConnectionState = BleConnectionState.Disconnected,
    val wifiScanResult: StateResult<List<NetworkModel>> = StateResult.Loading,
    val wifiConnectionState: StateResult<String> = StateResult.Idle
)
