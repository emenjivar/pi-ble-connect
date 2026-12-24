import subprocess

def get_ip_address():
    try:
        result = subprocess.check_output(['ip', 'addr', 'show', 'wlan0'])
        for line in result.decode().splitlines():
            if 'inet ' in line:
                ip = line.strip().split()[1].split('/')[0]
                return ip
    except Exception:
        pass
    return '0.0.0.0'

def get_ssid():
    try:
        result = subprocess.check_output(['iwgetid', '-r'])
        ssid = result.decode().strip()
        return ssid
    except Exception:
        pass
    return 'N/A'
