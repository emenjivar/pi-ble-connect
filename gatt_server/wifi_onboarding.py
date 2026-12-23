import subprocess
import colorlog
import json
import re
import threading
from json_chunk_reader import JsonChunkReader
from json_chunk_writer import JsonChunkWriter

logger = colorlog.getLogger("gatt_server")

def get_networks():
    try:
        result = subprocess.check_output(['nmcli', '-t', '-f', 'SSID,BSSID,SIGNAL,SECURITY,CHAN', 'dev', 'wifi', 'list', '--rescan', 'yes'])
    except (subprocess.CalledProcessError, FileNotFoundError):
        # nmcli failed or isn't installed
        return []

    text = result.decode('utf-8')

    networks = []
    for line in text.splitlines():
        ssid, bssid, signal, security, band = re.split(r'(?<!\\):', line)
        networks.append({
            "ssid": ssid.replace("\\:", ":"),
            "bssid": bssid.replace("\\:", ":"),
            "signal": int(signal),
            "security": security,
            "channel": band
        })

    return networks

def get_active_ssid():
    result = subprocess.check_output(['nmcli', '-t', '-f', 'ACTIVE,SSID', 'dev', 'wifi', 'list', '--rescan', 'no']).decode('utf-8')

    for line in result.splitlines():
        active, ssid = line.split(':', 1) # split only on the first colon
        if active == 'yes':
            return ssid.replace('\\:', ':')

    return "" # not connected to anything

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

def connect_to_wifi(ssid, bssid, password):
    # Remove any old profile with the same name, otherwise `add` creates a duplicate
    subprocess.run(['nmcli', 'connection', 'delete', ssid], capture_output=True)

    add = ['nmcli', 'connection', 'add', 'type', 'wifi', 'ifname', 'wlan0', 'con-name', ssid, 'ssid', ssid]

    if bssid:
        add += ['wifi.bssid', bssid]
    if password:
        add += ['wifi-sec.key-mgmt', 'wpa-psk', 'wifi-sec.psk', password]

    subprocess.run(add, capture_output=True, text=True, check=True)
    subprocess.run(['nmcli', '-w', '20', 'connection', 'up', ssid], capture_output=True, text=True, check=True)

# wifi_credentials_write_buffer = bytearray()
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