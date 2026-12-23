#!/usr/bin/env bash
# Copies gatt_server/ to ~/Desktop/gatt_server on the Raspberry Pi.
#
# Usage:
#   ./scripts/sync_pi.sh                  reads PI_HOST from scripts/pi.env (git-ignored)
#   ./scripts/sync_pi.sh user@host        e.g. ./scripts/sync_pi.sh pi@raspberrypi.local
set -euo pipefail

# Resolve paths relative to this script, so it works from any folder
SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"

# Local, uncommitted config (copy pi.env.example to pi.env)
if [[ -f "$SCRIPT_DIR/pi.env" ]]; then
    source "$SCRIPT_DIR/pi.env"
fi

PI_HOST="${1:-${PI_HOST:-}}"
if [[ -z "$PI_HOST" ]]; then
    echo "No Pi address. Create scripts/pi.env from scripts/pi.env.example, or run: $0 user@host" >&2
    exit 1
fi

# Log in with PI_PASSWORD from pi.env when set: ssh asks askpass.sh for the
# password instead of prompting (SSH_ASKPASS_REQUIRE needs OpenSSH 8.4+).
if [[ -n "${PI_PASSWORD:-}" ]]; then
    export PI_PASSWORD
    export SSH_ASKPASS="$SCRIPT_DIR/askpass.sh"
    export SSH_ASKPASS_REQUIRE=force
fi

# Trailing slash on the source = copy the folder's contents, not the folder itself.
# --delete removes files on the Pi that no longer exist locally (stale modules).
# Excluded paths (__pycache__) are left alone on the Pi.
rsync -av --delete \
    --exclude '__pycache__' \
    "$REPO_ROOT/gatt_server/" \
    "$PI_HOST:~/Desktop/gatt_server/"

echo "Synced to $PI_HOST:~/Desktop/gatt_server/"
