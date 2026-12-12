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
import com.emenjivar.simplebleclient.ble.commands.json.ConnectionStateModel
import com.emenjivar.simplebleclient.ble.commands.json.NetworkModel
import com.emenjivar.simplebleclient.ble.commands.json.ReadConnectionState
import com.emenjivar.simplebleclient.ble.commands.json.ReadNetworkList
import com.emenjivar.simplebleclient.ble.commands.json.ResetConnectionState
import com.emenjivar.simplebleclient.ble.commands.json.ResetNetworkListOffset
import com.emenjivar.simplebleclient.ble.commands.json.WifiCredentialsModel
import com.emenjivar.simplebleclient.ble.commands.json.WriteWifiCredentials
import com.emenjivar.simplebleclient.ble.json.ChunkJsonReader
import com.emenjivar.simplebleclient.ble.json.ChunkJsonWriter
import com.emenjivar.simplebleclient.ble.model.BleConnectionState
import com.emenjivar.simplebleclient.ble.model.BluetoothDeviceModel
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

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
                ).sortedByDescending { it.signal }

                Log.wtf("DetailViewModel", "network list: $networkList")
                _uiState.update { it.copy(wifiScanResult = StateResult.Success(networkList)) }
            }.onFailure { error ->
                Log.wtf("DetailViewModel", "error fetching network list: ${error.message}")
            }
        }
    }

    fun onConnectToWifi(ssid: String, bssid: String, password: String) {
        // TODO: Set loading state here
        _uiState.update {
            it.copy(wifiConnectionState = StateResult.Loading)
        }

        viewModelScope.launch {
            val credentials = WifiCredentialsModel(
                ssid = ssid,
                bssid = bssid,
                password = password
            )

            runCatching {
                chunkJsonWriter.write(WriteWifiCredentials, credentials)
                Log.wtf("DetailViewModel", "everything seems fine, should check network state here")
            }.onFailure { error ->
                Log.wtf("DetailViewModel", "error writing network credentials: ${error.message}")
                _uiState.update {
                    it.copy(
                        wifiConnectionState = StateResult.Error(
                            message = "Failed to sent wifi credentials"
                        )
                    )
                }
                return@launch
            }

            repeat(30) {
                val connectionState = chunkJsonReader.read<ConnectionStateModel>(
                    readCommand = ReadConnectionState,
                    resetCommand = ResetConnectionState
                )

                when {
                    ssid == connectionState.ssid && connectionState.state == "connected" -> {
                        _uiState.update {
                            it.copy(
                                wifiConnectionState = StateResult.Success("Wifi connection succeed")
                            )
                        }
                        // Connection already established, stop the loop
                        return@launch
                    }

                    ssid != connectionState.ssid && connectionState.state == "connected" -> {
                        // Connected to a network different that the selected one
                        // Just report the error but keep the thread
                        _uiState.update {
                            it.copy(
                                wifiConnectionState = StateResult.Error("The connection as establish using a wrong network, still trying...")
                            )
                        }
                    }
                    connectionState.state == "connecting" -> {
                        _uiState.update {
                            it.copy(
                                wifiConnectionState = StateResult.Loading
                            )
                        }
                    }
                    connectionState.state == "failed" -> {
                        _uiState.update {
                            it.copy(
                                wifiConnectionState = StateResult.Error(
                                    message = connectionState.errorMessage ?: "Unknown error"
                                )
                            )
                        }
                        // Do i need a loading + error message error?
                    }
                }

                delay(1000.milliseconds)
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

data class DebugLog(
    val message: String,
    val timestamp: Long = System.currentTimeMillis()
)
