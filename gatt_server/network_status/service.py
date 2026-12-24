from json_chunks.json_chunk_reader import JsonChunkReader
from network_status.system_calls import get_ip_address, get_ssid

NETWORK_STATUS_SERVICE = '290edf15-b540-4e83-83cf-ba647bf4df40'
NETWORK_STATUS_CHARACTERISTIC = '290edf15-b540-4e83-83cf-ba647bf4df41'

def get_network_status():
    return {
        "ip": get_ip_address(),
        "ssid": get_ssid()
    }

network_status_reader = JsonChunkReader(get_network_status)
def network_status_json_chunk_reset(value, options):
    network_status_reader.reset(value)

def network_status_json_chunk():
    return network_status_reader.read_chunk()


