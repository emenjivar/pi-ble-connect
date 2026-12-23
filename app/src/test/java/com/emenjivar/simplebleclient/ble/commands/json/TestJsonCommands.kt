package com.emenjivar.simplebleclient.ble.commands.json

import com.emenjivar.simplebleclient.ble.commands.BleCommand
import java.util.UUID

// Test-only commands: the peripheral no longer exposes these characteristics,
// they just give the chunk reader/writer tests a concrete command to work with.
private val testServiceUUID: UUID = UUID.fromString("00000000-0000-0000-0000-00000000aa00")
private val testDataEmissionUUID: UUID = UUID.fromString("00000000-0000-0000-0000-00000000aa01")
private val testWriteJSONUUID: UUID = UUID.fromString("00000000-0000-0000-0000-00000000aa02")

object ReadDataEmission : BleCommand.ReadJSON(
    service = testServiceUUID,
    characteristic = testDataEmissionUUID
)

object ResetDataEmission : BleCommand.ResetJSONOffset(
    service = testServiceUUID,
    characteristic = testDataEmissionUUID
)

object WriteJSONTest : BleCommand.WriteJSON(
    service = testServiceUUID,
    characteristic = testWriteJSONUUID
)
