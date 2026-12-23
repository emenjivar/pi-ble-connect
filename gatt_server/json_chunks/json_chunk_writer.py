import struct


class JsonChunkWriter:
    def __init__(self):
        self.payload = bytearray()

    def write(self, value):
        """
        Appends a chunk to the payload and returns the JSON once it's complete

        Args:
            value: Raw bytes received from the BLE write

        Returns:
            The assembled JSON string when the last chunk arrives, otherwise None

        Raises:
            ValueError: if the value is shorter than the 4-byte header
        """
        byte_val = bytes(value)

        if len(byte_val) < 4:
            raise ValueError(f"Expected at least 4 bytes (offset + total_size), got {len(byte_val)}")

        offset, json_total_size = struct.unpack('<HH', byte_val[:4])
        content = byte_val[4:]

        if offset == 0:
            self.payload = bytearray() # reset payload on first call

        # append chunk to the payload
        self.payload.extend(content)

        # TODO: add a guard to verify corrupt chunks
        if offset + len(content) == json_total_size:
            # returns the JSON string once the value is ensembled
            return self.payload.decode("utf-8")
        else:
            # Before assembling the json_chunks, we just return None
            return None