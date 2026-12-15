import subprocess
import colorlog
import json
import struct
import re
import threading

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

chunk_offset = 0
chunk_size = 0
networks_bytes = b""

def write_wifi_list_json_chunk_reset(value, options):
    global chunk_size, chunk_offset
    byte_val = bytes(value)

    if len(byte_val) != 8:
        error = f"Expected 8 bytes (chunk size + offset), got {len(byte_val)}"
        logger.error(error)
        raise ValueError(error)

    chunk_size, chunk_offset = struct.unpack('<II', byte_val)
    logger.info(f"wifi list JSON chunk reset: chunk_size={chunk_size}, offset={chunk_offset}")

def read_wifi_list_json_chunk():
    """Returns the list of WIFI networks on chunks"""
    global chunk_offset
    global chunk_size # is this necessary here?
    global networks_bytes

    if chunk_size <= 0:
        error_message = "Chuck size not set, write chunk size/offset before reading"
        logger.error(error_message)
        raise ValueError(error_message)

    # Network list is cached on the first request
    if chunk_offset == 0:
        networks_json = json.dumps(get_networks())
        networks_bytes = networks_json.encode('utf-8') # Converts the JSON to an array of bytes
        logger.debug(f"Network list json: {networks_json}")

    total_size = len(networks_bytes)
    offset = chunk_offset

    # Get a chunk from the array of bytes that contains the network JSON
    chunk = networks_bytes[offset:offset + chunk_size]
    header = struct.pack('<HH', offset, total_size)
    response = header + chunk

    chunk_offset += len(chunk)
    logger.debug(f"JSON chunk: offset={offset}, total={total_size}, content_len={len(chunk)}")

    return list(response)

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

wifi_credentials_write_buffer = bytearray()
def write_wifi_credentials(value, options):
    # Receives A JSON chunk
    # The assembled structure is {"ssid" : "NetworkName", "bssid" : "AA:BB:CC:11:22:33", "password": "123456"}
    global wifi_credentials_write_buffer
    byte_val = bytes(value)

    if len(byte_val) < 4:
        error_message = f"Expected 4 bytes (chunk size + offset), got {len(byte_val)}"
        logger.error(error_message)
        raise ValueError(error_message)

    offset, json_total_size = struct.unpack('<HH', byte_val[:4])
    content = byte_val[4:]

    if offset == 0:
        wifi_credentials_write_buffer = bytearray() # resets buffer

    wifi_credentials_write_buffer.extend(content)
    logger.info(f"JSON chunk: offset={offset}, total={json_total_size}, content={content}")

    if offset + len(content) == json_total_size:
        json_str = wifi_credentials_write_buffer.decode('utf-8')
        logger.info(f"JSON complete: {json_str}")
        credentials = json.loads(json_str)
        connection_attempt["state"] = "connecting"
        connection_attempt["error"] = None
        threading.Thread(
            target=connect_worker,
            args=(credentials["ssid"], credentials["bssid"], credentials["password"]),
            daemon=True
        ).start()
        # connect_to_wifi(credentials["ssid"], credentials["bssid"], credentials["password"])

connection_state_chunk_size = 0
connection_state_chunk_offset = 0
connection_state_bytes = b""
def get_connection_state():
    connection_state = {
        "ssid" : get_active_ssid(),
        "state" : connection_attempt["state"],
        "errorMessage": connection_attempt["error"]
    }
    logger.info(f"current state: {connection_state}")


    return connection_state

def write_connection_state_offset_reset(value, options):
    global connection_state_chunk_size
    global connection_state_chunk_offset
    byte_val = bytes(value)

    if len(byte_val) != 8:
        error = f"Expected 8 bytes (chunk size + offset), got {len(byte_val)}"
        logger.error(error)
        raise ValueError(error)

    connection_state_chunk_size, connection_state_chunk_offset = struct.unpack('<II', byte_val)
    logger.info(f"connection state JSON chunk reset: chunk_size={connection_state_chunk_size}, offset={connection_state_chunk_offset}")

def read_connection_state():
    """Return the state of the connection on chunks"""
    global connection_state_chunk_size
    global connection_state_chunk_offset
    global connection_state_bytes

    if connection_state_chunk_size <= 0:
        error_message = "Chunk size not set, write chunk size/offset before reading"
        logger.error(error_message)
        raise ValueError(error_message)

    # Connection state is executed and cached on the first request
    if connection_state_chunk_offset == 0:
        connection_state_json = json.dumps(get_connection_state())
        connection_state_bytes = connection_state_json.encode('utf-8') # Converts the JSON to an array of bytes
        logger.debug(f"Connection state json: {connection_state_json}")

    total_size = len(connection_state_bytes)
    chunk = connection_state_bytes[connection_state_chunk_offset:connection_state_chunk_offset + connection_state_chunk_size]
    header = struct.pack('<HH', connection_state_chunk_offset, total_size)
    response = header + chunk

    connection_state_chunk_offset += len(chunk)
    logger.debug(f"JSON chunk: offset={connection_state_chunk_offset}, total={total_size}, content_len={len(chunk)}")
    return list(response)