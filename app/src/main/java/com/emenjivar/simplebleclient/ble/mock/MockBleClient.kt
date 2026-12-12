package com.emenjivar.simplebleclient.ble.mock

import android.util.Log
import com.emenjivar.simplebleclient.ble.BleNotifications
import com.emenjivar.simplebleclient.ble.BleClient
import com.emenjivar.simplebleclient.ble.commands.BleCommand
import com.emenjivar.simplebleclient.ble.commands.GetIPAddress
import com.emenjivar.simplebleclient.ble.commands.GetSSID
import com.emenjivar.simplebleclient.ble.commands.LEDCommand
import com.emenjivar.simplebleclient.ble.commands.ReadLedStatus
import com.emenjivar.simplebleclient.ble.commands.ReadTest
import com.emenjivar.simplebleclient.ble.commands.getIPCharacteristicUUID
import com.emenjivar.simplebleclient.ble.commands.getSSIDCharacteristicUUID
import com.emenjivar.simplebleclient.ble.commands.json.ConnectionStateModel
import com.emenjivar.simplebleclient.ble.commands.json.JSONChunk
import com.emenjivar.simplebleclient.ble.commands.json.ReadConnectionState
import com.emenjivar.simplebleclient.ble.commands.json.ReadNetworkList
import com.emenjivar.simplebleclient.ble.commands.json.ResetChunkParams
import com.emenjivar.simplebleclient.ble.commands.json.WifiCredentialsModel
import com.emenjivar.simplebleclient.ble.commands.json.WriteWifiCredentials
import com.emenjivar.simplebleclient.ble.commands.ledCharacteristicUUID
import com.emenjivar.simplebleclient.ble.model.BleConnectionState
import com.emenjivar.simplebleclient.ble.model.BluetoothDeviceModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import kotlin.time.Duration.Companion.milliseconds

/**
 * Fake BLE implementation that lets the app run end-to-end without a peripheral.
 * Selected when the `mock` flavor is active.
 */
class MockBleClient(
    private val bleNotifications: BleNotifications,
    private val mockBleDataSource: MockBleDataSource
) : BleClient {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _connectionState =
        MutableStateFlow<BleConnectionState>(BleConnectionState.Disconnected)
    override val connectionState: StateFlow<BleConnectionState> = _connectionState.asStateFlow()

    private val _scannedDevices = MutableStateFlow<List<BluetoothDeviceModel>>(emptyList())
    override val scannedDevices: StateFlow<List<BluetoothDeviceModel>> =
        _scannedDevices.asStateFlow()

    private var ledState = LEDCommand.OFF

    // Mock chunk logic used in gatt_server
    private var chunkOffset = 0
    private var chunkSize = 0

    /**
     * Returns the device the mock is currently connected to.
     * @throws Exception if there is no active connection
     */
    private fun getConnectedPeripheral(): BluetoothDeviceModel {
        val state = _connectionState.value
        return if (state is BleConnectionState.Connected) {
            state.device
        } else {
            throw Exception("Not connected")
        }
    }

    private fun buildGenericChunk(byteArray: ByteArray): ByteArray {
        check(chunkSize > 0) { "Chunk size not set, write reset before reading" }

        val end = minOf(chunkOffset + chunkSize, byteArray.size)
        val content = byteArray.copyOfRange(chunkOffset, end)
        val header = ByteBuffer
            .allocate(4)
            .order(ByteOrder.LITTLE_ENDIAN)
            .putShort(chunkOffset.toShort())
            .putShort(byteArray.size.toShort())
            .array()

        chunkOffset += content.size
        val chunkByteArray = header + content
        Log.wtf("MockBleClient", "byteArray: ${chunkByteArray.contentToString()}")
        return chunkByteArray
    }

    /**
     * Returns a chunk of the network list available for the connected device
     */
    private fun getNetworkListChunk(): ByteArray {
        // Let's return the chunks based on the object
        val peripheral = mockBleDataSource.getDeviceDataByMacAddress(
            macAddress = getConnectedPeripheral().macAddress
        ) ?: throw Exception("No peripheral data available")

        val networkListBytes = Json.encodeToString(peripheral.networks).toByteArray(Charsets.UTF_8)
        return buildGenericChunk(byteArray = networkListBytes)
    }

    private var connectionStateIndex = 0 // TODO: this should reset somewhere
    private var connectionStateBytes = ByteArray(0)

    private fun getConnectionStateChunk(): ByteArray {
        if (chunkOffset == 0) {
            val peripheral = mockBleDataSource.getDeviceDataByMacAddress(
                macAddress = getConnectedPeripheral().macAddress
            ) ?: throw Exception("No peripheral data available")

            val wifiCredentials = lastWifiCredentialReadData ?: throw Exception("Wifi credentials not set")
            val connectionStates = peripheral.connectionStates[wifiCredentials.bssid] ?: throw Exception("No wifi states for ${wifiCredentials.ssid}")
            val currentConnectionState = connectionStates[connectionStateIndex.coerceAtMost(connectionStates.lastIndex)]
            Log.wtf("MockBleClient", "current connection state: $currentConnectionState")
            connectionStateBytes = Json.encodeToString(currentConnectionState).toByteArray(Charsets.UTF_8)
            connectionStateIndex++
        }

        return buildGenericChunk(connectionStateBytes)
    }

    override fun startScan() {
        scope.launch {
            delay(SCAN_DELAY_MS.milliseconds)
            val mockDevices = mockBleDataSource.getAllDevices().map {
                BluetoothDeviceModel(name = it.name, macAddress = it.macAddress)
            }
            _scannedDevices.update { mockDevices }
        }
    }

    override fun stopScan() {
        // No-op for the mock layer.
    }

    override fun connect(model: BluetoothDeviceModel) {
        scope.launch {
            _connectionState.update { BleConnectionState.Connecting }
            delay(CONNECT_DELAY_MS.milliseconds)
            _connectionState.update { BleConnectionState.Connected(model, ready = true) }
        }
    }

    override fun disconnect() {
        _connectionState.update { BleConnectionState.Disconnected }
    }

    override fun <T> observe(command: BleCommand.Read<T>): Flow<T> =
        bleNotifications.observe(command)

    override fun <T> readCharacteristic(command: BleCommand.Read<T>) {
        val value = fakeValueFor(command.characteristic) ?: return
        bleNotifications.emit(
            service = command.service,
            characteristic = command.characteristic,
            value = value
        )
    }

    override fun <T> writeCharacteristic(command: BleCommand.Write<T>, value: T) {
        if (command.characteristic == ledCharacteristicUUID && value is LEDCommand) {
            ledState = value
            // Echo the write back so ReadLedStatus observers update.
            bleNotifications.emit(
                service = command.service,
                characteristic = command.characteristic,
                value = byteArrayOf(value.bytes)
            )
        }
    }

    override suspend fun getMTU(): Int {
        return mockBleDataSource.getDeviceDataByMacAddress(
            macAddress = getConnectedPeripheral().macAddress
        )?.mtuSize ?: throw Exception("No MTU size")
    }

    override suspend fun getUsableBytes(): Int {
        TODO("Not yet implemented")
    }

    private var lastWifiCredentialReadData: WifiCredentialsModel? = null
    private val credentialsBuffer = mutableListOf<Byte>()

    override suspend fun <T> write(
        command: BleCommand.Write<T>,
        value: T
    ) {
        when {
            command is BleCommand.ResetJSONOffset && value is ResetChunkParams -> {
                chunkOffset = value.offset
                chunkSize = value.chunkSize
            }
            command is WriteWifiCredentials && value is JSONChunk -> {
                connectionStateIndex = 0 // Resets the index of the connection state list
                lastWifiCredentialReadData = null // Reset the previous credential

                if (value.currentOffset == 0) credentialsBuffer.clear()

                credentialsBuffer.addAll(value.content)

                if (value.currentOffset + value.content.size == value.totalSize) {
                    val json = String(credentialsBuffer.toByteArray(), Charsets.UTF_8)
                    lastWifiCredentialReadData = Json.decodeFromString(json)
                }
            }
        }
    }

    override suspend fun <T> read(command: BleCommand.Read<T>): T {
        val bytes = when(command) {
            ReadNetworkList -> {
                delay(200.milliseconds) // Artificial delay
                getNetworkListChunk()
            }

            ReadConnectionState -> {
                delay(500.milliseconds)
                getConnectionStateChunk()
            }
            else -> {
                mockBleDataSource.readMockValue(
                    macAddress = getConnectedPeripheral().macAddress,
                    command = command
                ) ?: throw Exception("No mock value for $command")
            }
        }
        return command.decode(bytes)
    }

    @Deprecated("readCharacteristic is not used anymore")
    private fun fakeValueFor(characteristic: UUID): ByteArray? {
        val connectedDevice = connectionState.value as? BleConnectionState.Connected ?: return null
        val device = mockBleDataSource.getDeviceDataByMacAddress(
            macAddress = connectedDevice.device.macAddress
        ) ?: return null

        return when (characteristic) {
            getIPCharacteristicUUID -> device.ip.toByteArray()
            getSSIDCharacteristicUUID -> device.ssid.toByteArray()
            ledCharacteristicUUID -> byteArrayOf(ledState.bytes)
            else -> null
        }
    }

    private companion object {
        const val SCAN_DELAY_MS = 800L
        const val CONNECT_DELAY_MS = 600L
    }
}