package com.emenjivar.simplebleclient.ui.detail

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.wifi.WifiManager
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.emenjivar.simplebleclient.ble.model.BleConnectionState
import com.emenjivar.simplebleclient.ble.model.BluetoothDeviceModel
import com.emenjivar.simplebleclient.ble.BleClient
import com.emenjivar.simplebleclient.ble.commands.GetIPAddress
import com.emenjivar.simplebleclient.ble.commands.GetSSID
import com.emenjivar.simplebleclient.ble.commands.LEDCommand
import com.emenjivar.simplebleclient.ble.commands.ReadLedStatus
import com.emenjivar.simplebleclient.ble.commands.ReadTest
import com.emenjivar.simplebleclient.ble.commands.WriteLedStatus
import com.emenjivar.simplebleclient.ble.commands.json.NetworkListModel
import com.emenjivar.simplebleclient.ble.commands.json.NetworkModel
import com.emenjivar.simplebleclient.ble.commands.json.ReadDataEmission
import com.emenjivar.simplebleclient.ble.commands.json.ReadNetworkList
import com.emenjivar.simplebleclient.ble.commands.json.ResetDataEmission
import com.emenjivar.simplebleclient.ble.commands.json.ResetNetworkListOffset
import com.emenjivar.simplebleclient.ble.commands.json.WriteJSONTest
import com.emenjivar.simplebleclient.ble.json.ChunkJsonReader
import com.emenjivar.simplebleclient.ble.json.ChunkJsonWriter
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable

@HiltViewModel(assistedFactory = DetailViewModel.Factory::class)
class DetailViewModel @AssistedInject constructor(
    @ApplicationContext private val context: Context,
    private val bleClient: BleClient,
    private val chunkJsonWriter: ChunkJsonWriter,
    private val chunkJsonReader: ChunkJsonReader,
    @Assisted private val route: DetailRoute,
) : ViewModel() {

    // TODO: use backing fields here
    private val _uiState = MutableStateFlow(
        DetailUiState(
            macAddress = route.device.macAddress,
            deviceName = route.device.name ?: "Unknown"
        )
    )
    val uiState: StateFlow<DetailUiState> = _uiState.asStateFlow()

    // Assuming a connected device
    val connectionState = bleClient.connectionState

    init {
        connect(route.device)

        // Read characteristics when connection is ready
        connectionState.onEach { state ->
            if (state is BleConnectionState.Connected && state.ready) {
                val ipAddress = bleClient.read(GetIPAddress)
                val ssid = bleClient.read(GetSSID)
                val ledState = bleClient.read(ReadLedStatus)
                _uiState.update {
                    it.copy(
                        ipAddress = ipAddress,
                        ssid = ssid,
                        connectionState = state,
                        ledState = ledState
                    )
                }

                val originalTestValue = bleClient.read(ReadTest)
                Log.wtf("DetailViewModel", "original: $originalTestValue")

                // Based on MTU negotiation
//                val usableBytes = bleClient.getUsableBytes()
//                val maxMtuPayload = "a".repeat(usableBytes)
//                try {
//                    bleClient.write(WriteTest, maxMtuPayload)
//                    val readBack = bleClient.read(ReadTest)
//                    Log.wtf(
//                        "DetailViewModel",
//                        "MTU write succeeded: wrote ${maxMtuPayload.length} bytes, read back ${readBack.length} bytes"
//                    )
//                } catch (e: Exception) {
//                    Log.wtf("DetailViewModel", "MTU write failed for ${maxMtuPayload.length} bytes: ${e.message}")
//                }

                try {
                    val networkList = chunkJsonReader.read<List<NetworkModel>>(
                        readCommand = ReadNetworkList,
                        resetCommand = ResetNetworkListOffset
                    )
                    Log.wtf("DetailViewModel", "network list JSON chunk success: $networkList")
                } catch (e: Exception) {
                    Log.wtf("DetailViewModel", "network list JSON chunk failed: ${e.message}")
                }

                // DEBUG ONLY: verifies the JSON-chunk protocol against gatt_server.py. Discard once confirmed.
//                try {
//                    val wifiScan = chunkJsonReader.read<DebugWifiScanResponse>(
//                        readCommand = ReadDataEmission,
//                        resetCommand = ResetDataEmission
//                    )
//                    Log.wtf("DetailViewModel", "JSON chunk fetch succeeded: $wifiScan")
//                } catch (e: Exception) {
//                    Log.wtf("DetailViewModel", "JSON chunk fetch failed: ${e.message}")
//                }

                // DEBUG ONLY: Verify JSON-chunk writing against gatt_server.py
//                try {
//                    @Serializable
//                    data class Security(
//                        val protocol: String,
//                        val strength: Int
//                    )
//
//                    @Serializable
//                    data class NetworkTest(
//                        val name: String,
//                        val rssi: Int,
//                        val password: String,
//                        val security: Security,
//                        val knownClients: List<String>
//                    )
//
//                    val networkToSend = NetworkTest(
//                        name = "Charlie network",
//                        rssi = 25,
//                        password = "1234567890!!*&^%$#@",
//                        security = Security(
//                            protocol = "WPA3",
//                            strength = 7
//                        ),
//                        knownClients = listOf("pixel-2", "macbook-pro", "raspberry-pi")
//                    )
//
//                    Log.wtf("DetailViewModel", "Sending JSON $networkToSend")
//                    chunkJsonWriter.write(
//                        command = WriteJSONTest,
//                        value = networkToSend
//                    )
//                    Log.wtf("DetailViewModel", "JSON written <3")
//                } catch (e: Exception) {
//                    Log.wtf("DetailViewModel", "JSON chunk writing failed: ${e.message}")
//                }
            }
        }.launchIn(viewModelScope)
    }

    fun updateLedState(state: LEDCommand) {
        bleClient.writeCharacteristic(WriteLedStatus, state)
    }

    private fun connect(device: BluetoothDeviceModel) = bleClient.connect(device)

    fun connect() = connect(route.device)

    fun disconnect() = bleClient.disconnect()

    @SuppressLint("MissingPermission")
    fun scanWifiNetworks() {
        _uiState.update { it.copy(wifiScanResult = StateResult.Loading) }
        val wifiManager = context.getSystemService(WifiManager::class.java)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                @Suppress("DEPRECATION")
                val networks = wifiManager.scanResults
                    .filter { it.SSID.isNotEmpty() }
                    .map { result ->
                        WifiNetwork(
                            ssid = result.SSID,
                            rssi = result.level
                        )
                    }.sortedByDescending { it.rssi }

                _uiState.update {
                    it.copy(
                        wifiScanResult = StateResult.Success(networks)
                    )
                }
                ctx.unregisterReceiver(this)
            }
        }
        context.registerReceiver(receiver, IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION))
        @Suppress("DEPRECATION")
        wifiManager.startScan()
    }

    override fun onCleared() {
        disconnect()
    }

    @AssistedFactory
    interface Factory {
        fun create(route: DetailRoute): DetailViewModel
    }
}

// DEBUG ONLY: mirrors the hardcoded JSON in gatt_server.py, discard once the protocol is confirmed working.
@Serializable
private data class DebugWifiScanResponse(val networks: List<DebugWifiNetwork>)

@Serializable
private data class DebugWifiNetwork(
    val ssid: String,
    val rssi: Int,
    val secure: Boolean
)