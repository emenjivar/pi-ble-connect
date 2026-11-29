package com.emenjivar.simplebleclient.ui.detail

import android.annotation.SuppressLint
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.emenjivar.simplebleclient.ble.BleClient
import com.emenjivar.simplebleclient.ble.commands.GetIPAddress
import com.emenjivar.simplebleclient.ble.commands.GetSSID
import com.emenjivar.simplebleclient.ble.commands.LEDCommand
import com.emenjivar.simplebleclient.ble.commands.ReadLedStatus
import com.emenjivar.simplebleclient.ble.commands.ReadTest
import com.emenjivar.simplebleclient.ble.commands.WriteLedStatus
import com.emenjivar.simplebleclient.ble.commands.json.NetworkModel
import com.emenjivar.simplebleclient.ble.commands.json.ReadNetworkList
import com.emenjivar.simplebleclient.ble.commands.json.ResetNetworkListOffset
import com.emenjivar.simplebleclient.ble.json.ChunkJsonReader
import com.emenjivar.simplebleclient.ble.json.ChunkJsonWriter
import com.emenjivar.simplebleclient.ble.model.BleConnectionState
import com.emenjivar.simplebleclient.ble.model.BluetoothDeviceModel
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@HiltViewModel(assistedFactory = DetailViewModel.Factory::class)
class DetailViewModel @AssistedInject constructor(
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
        viewModelScope.launch {
            _uiState.update { it.copy(wifiScanResult = StateResult.Loading) }
            runCatching {
                val networkList = chunkJsonReader.read<List<NetworkModel>>(
                    readCommand = ReadNetworkList,
                    resetCommand = ResetNetworkListOffset
                )

                val mappedNetworks = networkList.map { network ->
                    WifiNetwork(
                        ssid = network.ssid,
                        rssi = network.signal
                    )
                }.sortedByDescending { it.rssi }

                _uiState.update { it.copy(wifiScanResult = StateResult.Success(mappedNetworks)) }
            }.onFailure { error ->
                Log.wtf("DetailViewModel", "error fetching network list: ${error.message}")
            }
        }
    }

    override fun onCleared() {
        disconnect()
    }

    @AssistedFactory
    interface Factory {
        fun create(route: DetailRoute): DetailViewModel
    }
}
