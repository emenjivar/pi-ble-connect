package com.emenjivar.simplebleclient.ble.commands

import com.emenjivar.simplebleclient.ble.commands.json.JSONChunk
import com.emenjivar.simplebleclient.ble.commands.json.ResetChunkParams
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID

val primaryServiceUUID: UUID = UUID.fromString("290edf15-b540-4e83-83cf-ba647bf4df20")
val jsonServiceUUID: UUID = UUID.fromString("290edf15-b540-4e83-83cf-ba647bf4df30")

val ledCharacteristicUUID: UUID = UUID.fromString("290edf15-b540-4e83-83cf-ba647bf4df21")
val getIPCharacteristicUUID: UUID = UUID.fromString("290edf15-b540-4e83-83cf-ba647bf4df22")
val getSSIDCharacteristicUUID: UUID = UUID.fromString("290edf15-b540-4e83-83cf-ba647bf4df23")
val testCharacteristicUUID: UUID = UUID.fromString("290edf15-b540-4e83-83cf-ba647bf4df24")

// JSON-related characteristics
val dataEmissionUUID: UUID = UUID.fromString("290edf15-b540-4e83-83cf-ba647bf4df32")
val verifyIntegrityUUID: UUID = UUID.fromString("290edf15-b540-4e83-83cf-ba647bf4df33")
val writeJSONTestUUID: UUID = UUID.fromString("290edf15-b540-4e83-83cf-ba647bf4df34")
val readNetworkListUUID: UUID = UUID.fromString("290edf15-b540-4e83-83cf-ba647bf4df35")
val writeWifiCredentialsUUID: UUID = UUID.fromString("290edf15-b540-4e83-83cf-ba647bf4df36")
val readNetworkStateUUID: UUID = UUID.fromString("290edf15-b540-4e83-83cf-ba647bf4df37")

// Used for listening notification changes
val clientCharacteristicConfigUUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

sealed class BleCommand<T> {
    abstract val service: UUID
    abstract val characteristic: UUID

    abstract class Write<T>(
        override val service: UUID,
        override val characteristic: UUID,
    ): BleCommand<T>() {
        /**
         * Converts [value] into the raw bytes written to [characteristic].
         *
         * @param value the value to be sent, in whatever unit/shape the caller uses.
         * @return the exact bytes written to the characteristic.
         */
        abstract fun encode(value: T): ByteArray
    }

    abstract class Read<T>(
        override val service: UUID,
        override val characteristic: UUID
    ): BleCommand<T>() {
        val combinedHash = combineHash(service, characteristic)

        /**
         * Converts the raw bytes read from [characteristic] back into [T].
         *
         * @param bytes the raw bytes read from the characteristic.
         * @return the decoded value.
         */
        abstract fun decode(bytes: ByteArray): T

        // Runs when each object in initialized, self-registering into a shared map.
        init {
            register(this)
        }

        companion object {
            // Shared across all read objects.
            // allowing lookups by characteristic
            private val _registry = mutableMapOf<Int, Read<*>>()

            /**
             * The same characteristic UUID can appear in multiple services.
             * Combining both service + characteristic prevent collisions on [getCommand]
             */
            private fun combineHash(
                service: UUID,
                characteristic: UUID
            ) = (service.toString() + characteristic.toString()).hashCode()

            internal fun register(command: Read<*>) {
                val hash = command.combinedHash
                _registry[hash] = command
            }

            /**
             * Search a [BleCommand.Read] command by its [service] and [characteristic].
             * Returns null if no command is registered for the given combination
             */
            fun getCommand(service: UUID, characteristic: UUID): Read<*>? {
                val hash = combineHash(service, characteristic)
                return _registry[hash]
            }
        }
    }

    /**
     * A [Read] whose [decode] is fixed to parsing a JSON chunk, so subclasses only
     * need to supply [service] and [characteristic].
     *
     * Read a chunk of data that follows the structure:
     * - 2 bytes: Current offset expressed in little-endian
     * - 2 bytes: Total size in bytes of the content expressed in little-endian
     * - other bytes: The content
     *
     * `C8 00 08 07 C4 00 01 B8 12 E9 BF FF 01 12 00` can be interpreted as:
     * - current offset: `C8 00` = 200 bytes
     * - total size: `08 07` = 1800 bytes
     * - content: `C4 00 01 B8 12 E9 BF FF 01 12 00`
     */
    abstract class ReadJSON(
        service: UUID,
        characteristic: UUID
    ): Read<JSONChunk>(service, characteristic) {
        override fun decode(bytes: ByteArray): JSONChunk {
            require(bytes.size >= 4) { "Chunk too short: ${bytes.size} bytes "}
            val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            return JSONChunk(
                currentOffset = buffer.getShort().toInt() and 0xFFFF,
                totalSize = buffer.getShort().toInt() and 0xFFFF,
                content = bytes.copyOfRange(fromIndex = 4, toIndex = bytes.size).toList()
            )
        }
    }

    abstract class ResetJSONOffset(
        service: UUID,
        characteristic: UUID
    ): Write<ResetChunkParams>(service, characteristic) {
        override fun encode(value: ResetChunkParams): ByteArray {
            return ByteBuffer.allocate(8)
                .order(ByteOrder.LITTLE_ENDIAN)
                .putInt(value.chunkSize)
                .putInt(value.offset)
                .array()
        }
    }

    /**
     */
    abstract class WriteJSON(
        service: UUID,
        characteristic: UUID
    ): Write<JSONChunk>(service, characteristic) {
        override fun encode(value: JSONChunk): ByteArray {
            val bytes = ByteBuffer.allocate(4)
                .order(ByteOrder.LITTLE_ENDIAN)
                // using short covers 0-65535 bytes,
                // using +64KB requires an int so the allocation is increased
                .putShort(value.currentOffset.toShort())
                .putShort(value.totalSize.toShort())
                .array()

            return bytes + value.content.toByteArray()
        }
    }
}
