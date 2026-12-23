import subprocess
import colorlog
import json
import threading

from json_chunks.json_chunk_reader import JsonChunkReader
from json_chunks.json_chunk_writer import JsonChunkWriter
from wifi_onboarding.system_calls import get_networks, connect_to_wifi, get_active_ssid

logger = colorlog.getLogger("gatt_server")

wifi_list_reader = JsonChunkReader(get_networks)
def write_wifi_list_json_chunk_reset(value, options):
    wifi_list_reader.reset(value)

def read_wifi_list_json_chunk():
    return wifi_list_reader.read_chunk()

# Shared between the BLe main thread and the worker thread
connection_attempt = { "state": "idle", "error": None }

def connect_worker(ssid, bssid, password):
    try:
        connect_to_wifi(ssid, bssid, password)
        connection_attempt["state"] = "connected"
    except subprocess.CalledProcessError as e:
        connection_attempt["state"] = "failed"
        connection_attempt["error"] = (e.stderr or "").strip() or "Unknown error"

write_credentials_writer = JsonChunkWriter()
def write_wifi_credentials(value, options):
    chunk_write_result = write_credentials_writer.write(value)

    if chunk_write_result is not None:
        # Deserialize assembled JSON
        credentials = json.loads(chunk_write_result)

        connection_attempt["state"] = "connecting"
        connection_attempt["error"] = None
        threading.Thread(
            target=connect_worker,
            args=(credentials["ssid"], credentials["bssid"], credentials["password"]),
            daemon=True
        ).start()

def get_connection_state():
    connection_state = {
        "ssid" : get_active_ssid(),
        "state" : connection_attempt["state"],
        "errorMessage": connection_attempt["error"]
    }
    logger.info(f"current state: {connection_state}")


    return connection_state

connection_state_reader = JsonChunkReader(get_connection_state)
def write_connection_state_offset_reset(value, options):
    connection_state_reader.reset(value)

def read_connection_state():
    return connection_state_reader.read_chunk()