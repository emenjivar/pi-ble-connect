import struct
import json

class JsonChunkReader:

    """
    attributes
        producer: callback that return an arbitrary JSON structure
    """
    def __init__(self, producer):
        self.producer = producer
        self.chunk_size = 0
        self.offset = 0
        self.payload = b""

    def reset(self, value):
        byte_val = bytes(value)

        if len(byte_val) != 8:
            error = f"Expected 8 bytes (chunk size + offset), got {len(byte_val)}"
            raise ValueError(error)

        self.chunk_size, self.offset = struct.unpack('<II', byte_val)

    def read_chunk(self):
        if self.chunk_size <= 0:
            error = "Chunk size not set, write chunk size/offset before reading"
            raise ValueError(error)

        if self.offset == 0:
            data = self.producer()
            self.payload = json.dumps(data).encode('utf-8')

        total_size = len(self.payload)

        # Get a chunk from the array of bytes
        header = struct.pack('<HH', self.offset, total_size)
        chunk = self.payload[self.offset:self.offset + self.chunk_size]
        response = header + chunk

        # Re-calcula offset
        self.offset += len(chunk)

        return list(response)