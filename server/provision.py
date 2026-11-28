#!/usr/bin/env python3
"""
Scotty Pro VPN - key registration API and client helper (Python 3 standard library only).

The Android app makes its own WireGuard key pair and sends ONLY the public key here.
This service gives it a free VPN address and adds it as a peer on wg0.

  provision.py serve                 run the API (systemd does this)
  provision.py add-client NAME       make a ready-to-import client .conf (File Config / Cloud Config)
  provision.py list                  show registered peers
  provision.py remove PUBLIC_KEY     remove a peer
"""
import base64
import binascii
import fcntl
import hmac
import ipaddress
import json
import os
import re
import subprocess
import sys
import threading
import time
from contextlib import contextmanager
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

BASE = os.environ.get("SCOTTY_DIR", "/opt/scottypro")
CONF_PATH = os.path.join(BASE, "config.json")
STATE_PATH = os.path.join(BASE, "peers.json")
LOCK_PATH = os.path.join(BASE, ".lock")
SERVERS_PATH = os.path.join(BASE, "servers.json")
CLIENTS_DIR = os.path.join(BASE, "clients")


def load_conf():
    with open(CONF_PATH) as f:
        return json.load(f)


@contextmanager
def locked():
    with open(LOCK_PATH, "a+") as f:
        fcntl.flock(f, fcntl.LOCK_EX)
        try:
            yield
        finally:
            fcntl.flock(f, fcntl.LOCK_UN)


def load_state():
    try:
        with open(STATE_PATH) as f:
            return json.load(f)
    except FileNotFoundError:
        return {}


def save_state(state):
    tmp = STATE_PATH + ".tmp"
    with open(tmp, "w") as f:
        json.dump(state, f, indent=1)
    os.chmod(tmp, 0o600)
    os.replace(tmp, STATE_PATH)


def valid_pubkey(k):
    if not isinstance(k, str) or not re.fullmatch(r"[A-Za-z0-9+/]{43}=", k):
        return False
    try:
        return len(base64.b64decode(k, validate=True)) == 32
    except binascii.Error:
        return False


def allocate(state, conf, pub):
    """Same public key always gets the same address."""
    if pub in state:
        return state[pub]
    net = ipaddress.ip_network(conf["subnet"])
    hosts = list(net.hosts())
    used = set(state.values())
    used.add(str(hosts[0]))  # the server itself (.1)
    for h in hosts:
        if str(h) not in used:
            state[pub] = str(h)
            return str(h)
    return None


def wg(*args):
    return subprocess.run(["wg", *args], check=True, capture_output=True, text=True).stdout.strip()


def apply_peer(conf, pub, ip):
    wg("set", conf["iface"], "peer", pub, "allowed-ips", ip + "/32")


def register(conf, pub):
    with locked():
        state = load_state()
        ip = allocate(state, conf, pub)
        if ip is None:
            return None
        apply_peer(conf, pub, ip)
        save_state(state)
        return ip


def reapply_all(conf):
    with locked():
        for pub, ip in load_state().items():
            try:
                apply_peer(conf, pub, ip)
            except subprocess.CalledProcessError as e:
                print("could not apply peer", pub, e.stderr, file=sys.stderr)


# ----------------------------------------------------------------------------- HTTP API

class Handler(BaseHTTPRequestHandler):
    server_version = "ScottyProVPN"
    hits = {}
    hits_lock = threading.Lock()

    def _send(self, code, body, ctype="application/json"):
        data = body if isinstance(body, bytes) else body.encode()
        self.send_response(code)
        self.send_header("Content-Type", ctype)
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def _rate_ok(self, conf):
        ip = self.client_address[0]
        now = time.time()
        limit = int(conf.get("max_per_hour", 30))
        with Handler.hits_lock:
            lst = [t for t in Handler.hits.get(ip, []) if now - t < 3600]
            if len(lst) >= limit:
                Handler.hits[ip] = lst
                return False
            lst.append(now)
            Handler.hits[ip] = lst
        return True

    def do_GET(self):
        if self.path == "/health":
            return self._send(200, "ok", "text/plain")
        if self.path == "/servers.json" and os.path.exists(SERVERS_PATH):
            with open(SERVERS_PATH, "rb") as f:
                return self._send(200, f.read())
        self._send(404, "not found", "text/plain")

    def do_POST(self):
        if self.path != "/register":
            return self._send(404, "not found", "text/plain")
        conf = load_conf()
        try:
            n = int(self.headers.get("Content-Length", "0"))
            if n <= 0 or n > 2048:
                return self._send(400, "bad request", "text/plain")
            req = json.loads(self.rfile.read(n))
        except (ValueError, json.JSONDecodeError):
            return self._send(400, "bad request", "text/plain")
        if not self._rate_ok(conf):
            return self._send(429, "slow down", "text/plain")
        token = str(req.get("token", "")).encode()
        if not hmac.compare_digest(token, conf["token"].encode()):
            return self._send(401, "bad token", "text/plain")
        pub = req.get("pubkey", "")
        if not valid_pubkey(pub):
            return self._send(400, "bad key", "text/plain")
        try:
            ip = register(conf, pub)
        except subprocess.CalledProcessError as e:
            print("wg error:", e.stderr, file=sys.stderr)
            return self._send(500, "server error", "text/plain")
        if ip is None:
            return self._send(507, "full", "text/plain")
        self._send(200, json.dumps({
            "address": ip + "/32",
            "server_pubkey": wg("show", conf["iface"], "public-key"),
            "endpoint": conf["endpoint"],
            "dns": conf.get("dns", "1.1.1.1, 8.8.8.8"),
            "allowed_ips": "0.0.0.0/0, ::/0",
            "mtu": 1420,
        }))

    def log_message(self, fmt, *args):
        sys.stderr.write("%s - %s\n" % (self.client_address[0], fmt % args))


def serve():
    conf = load_conf()
    reapply_all(conf)
    httpd = ThreadingHTTPServer(("0.0.0.0", int(conf["api_port"])), Handler)
    print("Scotty Pro API on port", conf["api_port"], flush=True)
    httpd.serve_forever()


# ----------------------------------------------------------------------------- CLI helpers

def add_client(name):
    if not re.fullmatch(r"[A-Za-z0-9_.-]{1,40}", name):
        sys.exit("Use only letters, numbers, dot, dash, underscore in the name.")
    conf = load_conf()
    priv = subprocess.run(["wg", "genkey"], check=True, capture_output=True, text=True).stdout.strip()
    pub = subprocess.run(["wg", "pubkey"], input=priv, check=True, capture_output=True, text=True).stdout.strip()
    ip = register(conf, pub)
    if ip is None:
        sys.exit("Address pool is full.")
    text = (
        "[Interface]\n"
        f"PrivateKey = {priv}\n"
        f"Address = {ip}/32\n"
        f"DNS = {conf.get('dns', '1.1.1.1, 8.8.8.8')}\n"
        "MTU = 1420\n\n"
        "[Peer]\n"
        f"PublicKey = {wg('show', conf['iface'], 'public-key')}\n"
        f"Endpoint = {conf['endpoint']}\n"
        "AllowedIPs = 0.0.0.0/0, ::/0\n"
        "PersistentKeepalive = 25\n"
    )
    os.makedirs(CLIENTS_DIR, mode=0o700, exist_ok=True)
    path = os.path.join(CLIENTS_DIR, name + ".conf")
    with open(os.open(path, os.O_WRONLY | os.O_CREAT | os.O_TRUNC, 0o600), "w") as f:
        f.write(text)
    print(text)
    print("# saved to", path, file=sys.stderr)


def list_peers():
    for pub, ip in load_state().items():
        print(ip, pub)


def remove_peer(pub):
    conf = load_conf()
    with locked():
        state = load_state()
        if pub not in state:
            sys.exit("No such peer.")
        wg("set", conf["iface"], "peer", pub, "remove")
        del state[pub]
        save_state(state)
    print("removed")


if __name__ == "__main__":
    cmd = sys.argv[1] if len(sys.argv) > 1 else "serve"
    if cmd == "serve":
        serve()
    elif cmd == "add-client" and len(sys.argv) == 3:
        add_client(sys.argv[2])
    elif cmd == "list":
        list_peers()
    elif cmd == "remove" and len(sys.argv) == 3:
        remove_peer(sys.argv[2])
    else:
        sys.exit(__doc__)
