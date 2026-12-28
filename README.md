# PI BLE connect

An Android application paired with a Python GATT server for connecting a Raspberry Pi over BLE. The app connects to the Pi to read its current network information and configure Wi-Fi credentials, making it possible to set up headless devices without a monitor or keyboard.

![Kotlin](https://img.shields.io/badge/Kotlin-2.0-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)
![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
![Python](https://img.shields.io/badge/Python-3-3776AB?logo=python&logoColor=white)

<img src=".github/videos/demo.gif" alt="App demo: connecting a Raspberry Pi to Wi-Fi over BLE" width="300">

## Features
- **Discover** nearby Raspberry Pis running the GATT server
- **Check** the Pi's current IP and Wi-Fi network
- **List** the Wi-Fi networks visible to the Pi, not to the phone
- **Connect** the Pi to a network

## Documentation

| Documents | Content |
| --- | --- |
| [ARCHITECTURE.md](ARCHITECTURe.md) | Android app architecture and patterns |
| [PROTOCOL.md](PROTOCOL.md) | Chunked JSON protocol |

## Tech stack

| Part | Technologies |
| --- | --- |
| Android client | Kotlin, Jetpack compose, Coroutines and flows, Hilt, Nav3, serialization |
| GATT server | Python, bluezero |
| Testing and CI | JUInit, Mockito, Github actions |

## Getting started

## Requirement
- A Raspberry Pi with Bluetooth and Wi-Fi
- An android device with BLE, running android 8.0 or later

### 1. Set up the Pi
On the Pi, install the dependencies:
```bash
sudo apt install -y libcairo2-dev libgirepository1.0-dev libdbus-1-dev python3-gpiozero
python3 -m venv ~/venv_bluetooth --system-site-packages
~/venv_bluetooth/bin/pip install bluezero colorlog
```

On your computer, clone the repository and copy the server to the Pi:
```bash
git clone https://github.com/emenjivar/pi-ble-connect.git
cd pi-ble-connect
./scripts/sync_pi.sh pi@raspberrypi.local
```

The script replaces the content of `~/Desktop/gatt_server` on the Pi. copy `scripts/pi.env.example` to `scripts/pi.env` and fill it

Start the server on the Pi:
```bash
sudo ~/venv_bluetooth/bin/python3 ~/Desktop/gatt_server/server.py
```

<details>
<summary>Start the server on the boot</summary>

Create `/etc/systemd/system/gatt_server.service`, replacing `<user>` with your username:

```ini
[Unit]
Description=GATT server BLE
After=network.target bluetooth.target

[Service]
Type=simple
User=<user>
WorkingDirectory=/home/<user>/Desktop/gatt_server
ExecStart=/home/<user>/venv_bluetooth/bin/python3 server.py
Restart=on-failure

[Install]
WantedBy=multi-user.target
```

The user must be allowed to manage NetworkManager connections.

Enable and start the service:

```bash
sudo systemctl daemon-reload
sudo systemctl enable --now gatt_server.service
```

Check its status and follow the logs:

```bash
sudo systemctl status gatt_server.service
journalctl -u gatt_server.service -f
```
</details>

### 2. Run the Android app
Run the android app using the flavor `raspberry`

The app has two build flavors:

| Flavor | Purpose |
| --- | --- |
| `raspberry` (default) | Talks to the real Pi over BLE |
| `mock` | Uses simulated devices, for development without hardware |

## GATT reference
All UUIDs share the prefix `290edf15-b540-4e83-83cf-ba647bf4`. The table shows the last four digits

| Service | Characteristic | Operation | Purpose |
| --- | --- | --- | --- |
| `df20` | `df35` | read, write | List of Wi-Fi networks |
| `df30` | `df36` | write | Wi-Fi credentials |
| `df30` | `df37` | read, write | Progress of the connection attempt |
| `df40` | `df41` | read, write | Network info |
