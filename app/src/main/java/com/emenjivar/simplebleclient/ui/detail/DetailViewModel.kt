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
import com.emenjivar.simplebleclient.ui.StateResult
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

@HiltViewModel(assistedFactory = DetailViewModel.Factory::class)
class DetailViewModel @AssistedInject constructor(
    private val bleClient: BleClient,
    private val chunkJsonWriter: ChunkJsonWriter,
    private val chunkJsonReader: ChunkJsonReader,
    private val connectToWifiUseCase: ConnectToWifiUseCase,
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

    // Coroutine jobs
    private var connectToWifiJob: Job? = null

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

    /**
     * Sends the connection credentials to raspberry and observe the network state
     */
    fun onConnectToWifi(ssid: String, bssid: String, password: String) {
        connectToWifiJob?.cancel()
        connectToWifiJob = connectToWifiUseCase.execute(
            ssid = ssid,
            bssid = bssid,
            password = password
        ).onEach { state ->
            when (state) {
                ConnectToWifiUseCase.State.Connecting -> {
                    _uiState.update {
                        it.copy(wifiConnectionState = StateResult.Loading)
                    }
                }
                ConnectToWifiUseCase.State.Connected -> {
                    _uiState.update {
                        it.copy(
                            wifiConnectionState = StateResult.Success("Wifi connection succeed")
                        )
                    }
                }
                is ConnectToWifiUseCase.State.Error -> {
                    _uiState.update {
                        it.copy(
                            wifiConnectionState = StateResult.Error(
                                message = state.errorMessage,
                                recoverable = state.recoverable
                            )
                        )
                    }
                }
            }
        }.launchIn(viewModelScope)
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
