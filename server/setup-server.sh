#!/usr/bin/env bash
# Scotty Pro VPN - one-command server setup (Ubuntu 20.04+/Debian 11+, run as root).
#
#   sudo bash setup-server.sh --endpoint YOUR_SERVER_IP
#
# Options:
#   --endpoint HOST   public IP or domain of this server (auto-detected if omitted)
#   --port N          WireGuard UDP port            (default 51820)
#   --api-port N      key registration API TCP port (default 8080)
#   --dns "a, b"      DNS given to clients          (default "1.1.1.1, 8.8.8.8")
#   --id ID --name "Best Performance 1" --country ZA --type best    (used for the servers.json snippet)
set -euo pipefail

PORT=51820; API_PORT=8080; DNS="1.1.1.1, 8.8.8.8"; ENDPOINT=""
SID="best1"; SNAME="Best Performance 1"; COUNTRY="ZA"; STYPE="best"
SUBNET="10.66.66.0/24"; SERVER_ADDR="10.66.66.1/24"

while [[ $# -gt 0 ]]; do
  case "$1" in
    --endpoint) ENDPOINT="$2"; shift 2;;
    --port) PORT="$2"; shift 2;;
    --api-port) API_PORT="$2"; shift 2;;
    --dns) DNS="$2"; shift 2;;
    --id) SID="$2"; shift 2;;
    --name) SNAME="$2"; shift 2;;
    --country) COUNTRY="$2"; shift 2;;
    --type) STYPE="$2"; shift 2;;
    *) echo "Unknown option: $1"; exit 1;;
  esac
done

[[ $EUID -eq 0 ]] || { echo "Run as root: sudo bash $0 ..."; exit 1; }
[[ -f /etc/wireguard/wg0.conf ]] && { echo "/etc/wireguard/wg0.conf already exists - this server is already set up."; exit 1; }

echo "==> Installing packages"
export DEBIAN_FRONTEND=noninteractive
apt-get update -y
apt-get install -y wireguard python3 iptables curl openssl

if [[ -z "$ENDPOINT" ]]; then
  ENDPOINT="$(curl -4 -fsS --max-time 8 https://api.ipify.org || true)"
  [[ -n "$ENDPOINT" ]] || { echo "Could not detect the public IP. Re-run with --endpoint YOUR_IP"; exit 1; }
fi
echo "==> Public endpoint: $ENDPOINT"

echo "==> Enabling IP forwarding"
echo "net.ipv4.ip_forward=1" > /etc/sysctl.d/99-scottypro.conf
sysctl -p /etc/sysctl.d/99-scottypro.conf >/dev/null

IFACE="$(ip -4 route show default | awk '{print $5; exit}')"
[[ -n "$IFACE" ]] || { echo "No default network interface found."; exit 1; }
echo "==> Internet interface: $IFACE"

echo "==> Creating WireGuard interface wg0"
umask 077
mkdir -p /etc/wireguard
SERVER_PRIV="$(wg genkey)"
cat > /etc/wireguard/wg0.conf <<CONF
[Interface]
Address = ${SERVER_ADDR}
ListenPort = ${PORT}
PrivateKey = ${SERVER_PRIV}
PostUp = iptables -A FORWARD -i wg0 -j ACCEPT; iptables -A FORWARD -o wg0 -j ACCEPT; iptables -t nat -A POSTROUTING -o ${IFACE} -j MASQUERADE
PostDown = iptables -D FORWARD -i wg0 -j ACCEPT; iptables -D FORWARD -o wg0 -j ACCEPT; iptables -t nat -D POSTROUTING -o ${IFACE} -j MASQUERADE
CONF
systemctl enable --now wg-quick@wg0

if command -v ufw >/dev/null 2>&1 && ufw status | grep -q "Status: active"; then
  echo "==> Opening ports in ufw"
  ufw allow "${PORT}/udp"
  ufw allow "${API_PORT}/tcp"
  ufw route allow in on wg0 || true
fi

echo "==> Installing the registration API"
mkdir -p /opt/scottypro
install -m 755 "$(dirname "$(readlink -f "$0")")/provision.py" /opt/scottypro/provision.py
TOKEN="$(openssl rand -hex 16)"
cat > /opt/scottypro/config.json <<JSON
{
  "token": "${TOKEN}",
  "iface": "wg0",
  "subnet": "${SUBNET}",
  "endpoint": "${ENDPOINT}:${PORT}",
  "dns": "${DNS}",
  "api_port": ${API_PORT},
  "max_per_hour": 30
}
JSON
chmod 600 /opt/scottypro/config.json

cat > /opt/scottypro/servers.json <<JSON
{
  "version": "1.0",
  "time_limit_minutes": 0,
  "bonus_minutes": 30,
  "servers": [
    { "id": "${SID}", "name": "${SNAME}", "type": "${STYPE}", "country": "${COUNTRY}",
      "tags": ["Websocket", "Gaming", "Browsing"], "recommended": true, "badge": "WG",
      "endpoint": "${ENDPOINT}:${PORT}", "ping": "${ENDPOINT}:${API_PORT}",
      "provision": { "url": "http://${ENDPOINT}:${API_PORT}/register", "token": "${TOKEN}" } }
  ]
}
JSON

cat > /etc/systemd/system/scottypro-api.service <<UNIT
[Unit]
Description=Scotty Pro VPN registration API
After=network-online.target wg-quick@wg0.service
Wants=network-online.target
PartOf=wg-quick@wg0.service

[Service]
ExecStart=/usr/bin/python3 /opt/scottypro/provision.py serve
Restart=always
RestartSec=3

[Install]
WantedBy=multi-user.target
UNIT
systemctl daemon-reload
systemctl enable --now scottypro-api

echo
echo "=================================================================="
echo " DONE. WireGuard is running on UDP ${PORT}, API on TCP ${API_PORT}."
echo
echo " Put this in your app's servers.json (also saved in /opt/scottypro/servers.json):"
echo "------------------------------------------------------------------"
cat /opt/scottypro/servers.json
echo "------------------------------------------------------------------"
echo " Online Update URL for the app:  http://${ENDPOINT}:${API_PORT}/servers.json"
echo " Make a single-user config:      sudo python3 /opt/scottypro/provision.py add-client alice"
echo " Cloud/provider firewall: allow UDP ${PORT} and TCP ${API_PORT} to this server."
echo "=================================================================="
