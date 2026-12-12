package com.emenjivar.simplebleclient.ble.mock

import com.emenjivar.simplebleclient.ble.commands.BleCommand
import com.emenjivar.simplebleclient.ble.commands.GetIPAddress
import com.emenjivar.simplebleclient.ble.commands.GetSSID
import com.emenjivar.simplebleclient.ble.commands.LEDCommand
import com.emenjivar.simplebleclient.ble.commands.ReadLedStatus
import com.emenjivar.simplebleclient.ble.commands.ReadTest
import com.emenjivar.simplebleclient.ble.commands.json.ConnectionStateModel
import com.emenjivar.simplebleclient.ble.commands.json.NetworkModel

/**
 * @param connectionStates Map of connections, associated by bssid.
 *  The value is a list of connection states, to simulate the connection change during the connection
 */
data class MockPeripheral(
    val macAddress: String,
    val name: String,
    val ip: String,
    val ssid: String,
    val mtuSize: Int,
    val networks: List<NetworkModel>,
    val connectionStates: Map<String, List<ConnectionStateModel>>
)

class MockBleDataSource {
    fun getDeviceDataByMacAddress(macAddress: String): MockPeripheral? {
        return mockPeripheralData[macAddress.lowercase()]
    }

    fun getAllDevices(): List<MockPeripheral> = mockPeripheralData.values.toList()

    private val peripheral1 = MockPeripheral(
        macAddress = "aa:bb:cc:dd:ee:01",
        name = "Raspberry Pi 3 (mock)",
        ip = "192.168.1.120",
        ssid = "Mock network",
        mtuSize = 512,
        networks = listOf(
            NetworkModel(
                ssid = "Roxana 2nd floor",
                bssid = "A4:2B:B0:7C:19:E2",
                signal = 88,
                security = "WPA2",
                channel = 11
            ),
            NetworkModel(
                ssid = "HomeNet",
                bssid = "A4:2B:B0:7C:19:E3",
                signal = 64,
                security = "WPA2",
                channel = 36
            ),
            NetworkModel(
                ssid = "Coffee Shop Guest",
                bssid = "3C:84:6A:D1:5F:20",
                signal = 45,
                security = "",
                channel = 6
            ),
            NetworkModel(
                ssid = "Neighbor 5G",
                bssid = "F0:9F:C2:4E:A7:1B",
                signal = 72,
                security = "WPA3",
                channel = 44
            ),
            NetworkModel(
                ssid = "Office:Floor 2",
                bssid = "70:3A:CB:88:02:6D",
                signal = 20,
                security = "WPA1 WPA2",
                channel = 1
            )
        ),
        connectionStates = mapOf(
            // Roxana 2dn floor
            "A4:2B:B0:7C:19:E2" to listOf(
                ConnectionStateModel(ssid = "Roxana 2nd floor", state = "connecting"),
                ConnectionStateModel(ssid = "Roxana 2nd floor", state = "connecting"),
                ConnectionStateModel(ssid = "Roxana 2nd floor", state = "connected"),
            ),
            // HomeNet
            "A4:2B:B0:7C:19:E3" to listOf(
                ConnectionStateModel(ssid = "HomeNet", state = "connecting"),
                ConnectionStateModel(ssid = "HomeNet", state = "failed", errorMessage = "wrong_password"),
            )
        )
    )

    private val peripheral2 = MockPeripheral(
        macAddress = "aa:bb:cc:dd:ee:02",
        name = "Raspberry Pi 4 (mock)",
        ip = "192.168.1.121",
        ssid = "Mock network",
        mtuSize = 23,
        networks = listOf(),
        connectionStates = mapOf()
    )

    private val mockPeripheralData = listOf(peripheral1, peripheral2)
        .associateBy { it.macAddress.lowercase() }

    fun <T> readMockValue(macAddress: String, command: BleCommand.Read<T>): ByteArray? {
        val peripheralData = mockPeripheralData[macAddress.lowercase()] ?: throw Exception("No mock value for $macAddress")

        return when (command) {
            GetIPAddress -> peripheralData.ip.toByteArray()
            GetSSID -> peripheralData.ssid.toByteArray()
            ReadLedStatus -> byteArrayOf(LEDCommand.OFF.bytes)
            ReadTest -> "test?".toByteArray()
            else -> null
        }
    }
}
