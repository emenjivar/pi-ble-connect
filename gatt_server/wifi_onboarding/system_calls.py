import re
import subprocess

def get_networks():
    try:
        result = subprocess.check_output(['nmcli', '-t', '-f', 'ACTIVE,SSID,BSSID,SIGNAL,SECURITY,CHAN', 'dev', 'wifi', 'list', '--rescan', 'yes'])
    except (subprocess.CalledProcessError, FileNotFoundError):
        # nmcli failed or isn't installed
        return []

    text = result.decode('utf-8')

    networks = []
    for line in text.splitlines():
        active, ssid, bssid, signal, security, band = re.split(r'(?<!\\):', line)
        networks.append({
            "active": active == "yes",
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
