from bluezero import adapter, peripheral
from gpiozero import LED
import colorlog
import logging
import subprocess
from UUIDS import *
from wifi_onboarding.service import write_wifi_list_json_chunk_reset, read_wifi_list_json_chunk, write_wifi_credentials, write_connection_state_offset_reset, read_connection_state

logger = colorlog.getLogger("gatt_server")
handler = colorlog.StreamHandler()
handler.setFormatter(colorlog.ColoredFormatter(
    "%(asctime)s [%(log_color)s%(levelname)s%(reset)s] %(message)s",
    datefmt="%H:%M:%S",
))
logger.addHandler(handler)
logger.setLevel(logging.DEBUG)

# Value to expose
LED_OFF = 0x00
LED_ON  = 0x01
LED_STATE = [LED_OFF]

# IO
led = LED(17)

char_obj = None  # Direct reference to the characteristic

def read_value():
    logger.debug(f"Characteristic was read: {LED_STATE}")
    return LED_STATE

def get_ip_address():
    try:
        result = subprocess.check_output(['ip', 'addr', 'show', 'wlan0'])
        for line in result.decode().splitlines():
            if 'inet ' in line:
                ip = line.strip().split()[1].split('/')[0]
                return list(ip.encode('utf8'))
    except Exception:
        pass
    return list('0.0.0.0'.encode('utf8'))

def get_ssid():
    try:
        result = subprocess.check_output(['iwgetid', '-r'])
        ssid = result.decode().strip()
        return list(ssid.encode('utf8'))
    except Exception:
        pass
    return list('N/A'.encode('utf8'))

def notify_callback(notifying, characteristic):
    if notifying:
        logger.info("Client subscribed to notifications")
    else:
        logger.info("Client unsubscribed from notifications")

def write_value(value, options):
    global LED_STATE
    byte_val = bytes(value)
    command = byte_val[0]

    if command not in (LED_OFF, LED_ON):
        logger.error(f"Invalid value: {hex(command)}.")
        raise ValueError(f"Invalid value: {hex(command)}.")

    LED_STATE = [command]
    logger.info(f"Characteristic was written: {LED_STATE}")

    if command == LED_ON:
        led.on()
    elif command == LED_OFF:
        led.off()

    # Emit notification
    if char_obj and char_obj.is_notifying:
        char_obj.set_value(LED_STATE)

def main():
    global char_obj

    dongle = list(adapter.Adapter.available())[0]
    adapter_address = dongle.address
    logger.info(f"Using adapter: {adapter_address}")

    app = peripheral.Peripheral(
        adapter_address = adapter_address,
        local_name = 'Charlie gatt server'
    )
    app.add_service(
        srv_id = 1,
        uuid = SERVICE_UUID,
        primary = True
    )

    app.add_characteristic(
        srv_id = 1,
        chr_id = 1,
        uuid = CHARACTERISTIC_UUID,
        value = [LED_OFF],
        notifying = False,
        flags = ['read', 'write', 'notify'],  # all three together
        read_callback = read_value,
        write_callback = write_value,
        notify_callback = notify_callback
    )

    app.add_characteristic(
        srv_id = 1,
        chr_id = 2,
        uuid = GET_IP_UUID,
        value = get_ip_address(),
        notifying = False,
        flags = ['read'],
        read_callback = get_ip_address,
        write_callback = None,
        notify_callback = None
    )

    app.add_characteristic(
        srv_id = 1,
        chr_id = 3,
        uuid = GET_SSID_UUID,
        value = get_ssid(),
        notifying = False,
        flags = ['read'],
        read_callback = get_ssid,
        write_callback = None,
        notify_callback = None
    )

    app.add_service(
        srv_id = 2,
        uuid = JSON_CHUNK_SERVICE_UUID,
        primary = True
    )

    app.add_characteristic(
        srv_id = 2,
        chr_id = 3,
        uuid = REQUEST_LIST_NETWORKS,
        value = [],
        notifying = False,
        flags = ['read', 'write'],
        read_callback = read_wifi_list_json_chunk,
        write_callback = write_wifi_list_json_chunk_reset
    )

    app.add_characteristic(
        srv_id = 2,
        chr_id = 4,
        uuid = WRITE_WIFI_CREDENTIALS,
        value = [],
        notifying = False,
        flags = ['write'],
        write_callback = write_wifi_credentials
    )

    app.add_characteristic(
        srv_id = 2,
        chr_id = 5,
        uuid = CONNECTION_STATE,
        value = [],
        notifying = False,
        flags = ['read', 'write'],
        read_callback = read_connection_state,
        write_callback = write_connection_state_offset_reset
    )

    char_obj = app.characteristics[0]

    # bluezero puts every `primary=True` service's UUID into the advertisement's
    # ServiceUUIDs field. Two 128-bit UUIDs + the local name overflow BlueZ's
    # advertising payload (this is what caused "Failed to register advertisement").
    # The Android client never scans for JSON_CHUNK_SERVICE_UUID (it only filters on
    # SERVICE_UUID, then discovers the rest via GATT after connecting - see
    # BleScanner.kt), so it's safe to keep it a real primary GATT service while
    # excluding it from the advertised UUID list.
    app.primary_services.remove(JSON_CHUNK_SERVICE_UUID)

    logger.info("GATT server starting")
    logger.info(f"Local name: Charlie gatt server")
    logger.info(f"Service UUID: {SERVICE_UUID}")
    logger.info(f"Char UUID:    {CHARACTERISTIC_UUID}")
    logger.info(f"Value: {LED_STATE}")
    logger.info("Advertising - waiting for connections (Ctrl+c to stop)")
    app.publish()

if __name__ == '__main__':
    main()