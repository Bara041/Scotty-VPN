#!/usr/bin/env bash
# Make a ready-to-import WireGuard config for one person:  sudo bash add-client.sh alice
set -euo pipefail
[[ $# -eq 1 ]] || { echo "Usage: sudo bash $0 NAME"; exit 1; }
exec python3 /opt/scottypro/provision.py add-client "$1"
