# Scotty Pro VPN

## CodeAssist / Android build setup
- Android Gradle Plugin: 8.6.1
- Gradle: 8.7
- Required Gradle JDK: 17
- Compile SDK: 35
- Minimum SDK: 24

Open the folder containing `settings.gradle` in CodeAssist. Allow Gradle sync to finish, then build the `app` debug variant. The original Java source, layouts, drawable assets, fonts, colors, and themes have been preserved.

# Scotty Pro VPN

Android VPN app (Java, built for AndroidIDE) using the **WireGuard** engine, plus a one-command server setup.

## 1. Set up your server (once per server)

You need a VPS (Ubuntu 20.04+ or Debian 11+) with a public IP. Upload the `server/` folder, then:

    sudo bash setup-server.sh --endpoint YOUR_SERVER_IP --id best1 --name "Best Performance 1" --country ZA

It installs WireGuard, turns on NAT, starts a small key-registration API and prints a ready-made
`servers.json` entry. **Open these ports in your hosting provider's firewall:** UDP 51820 and TCP 8080.

Useful commands on the server:

    sudo python3 /opt/scottypro/provision.py add-client alice    # a single-user .conf (File/Cloud Config)
    sudo python3 /opt/scottypro/provision.py list
    sudo python3 /opt/scottypro/provision.py remove <public-key>

## 2. Put your server in the app

Edit `app/src/main/assets/servers.json`. The example entries use `203.0.113.x` addresses that can
never connect; the app tells you so if you try. Replace them with what the setup script printed.
Each server needs `endpoint`, `ping` and a `provision` block (`url` + `token`), or a full WireGuard `config`.

After the app is installed you can push new server lists without rebuilding:
- **Online Update**: host `servers.json` anywhere (the setup script serves it at `http://IP:8080/servers.json`
  from `/opt/scottypro/servers.json`) and put that link in Settings > Update URL, or in `strings.xml` > `default_update_url`.
- **Offline Update** / **File Config**: pick a `servers.json` or `.conf` file on the phone.
- **Cloud Config**: paste a link to either.

Optional `servers.json` fields: `time_limit_minutes` (daily limit, 0 = unlimited) and `bonus_minutes`
(used by "Earn more time!").

## 3. Build in AndroidIDE

1. Open the `ScottyProVPN` folder as a project (or copy `app/src` into a project AndroidIDE already made).
2. If AndroidIDE shows a Gradle/AGP version error, keep **its** top-level `build.gradle` and `gradle-wrapper.properties`.
   If the error says *"No matching variant of com.android.tools.build:gradle ... compatible with Java 8"*, Gradle is running on JDK 8.
   Switch AndroidIDE to **JDK 17**, or set `org.gradle.java.home` in `gradle.properties` (see the comment in that file).
3. Build and install. The first sync downloads the WireGuard library (`com.wireguard.android:tunnel`), so it needs internet.
4. Open the app, pick a server, tap **Connect**, accept the Android VPN prompt.

Optional: your WhatsApp channel link goes in `res/values/strings.xml` > `channel_url` (the menu entry appears when it is not empty).

## What each screen does

| Screen | Works like this |
|---|---|
| Home | Real connect/disconnect, live Mbps from tunnel counters, session timer, ping to the server, connected time today |
| Servers | Search, Recommended / All Networks, tap to select (switches live if connected) |
| Stats | Live graph, session/today/all-time data, peak speed, 7-day bars |
| Tunnel Pro | Direct = all apps. Instagram / TikTok / Call Of Duty / WhatsApp = only those apps go through the VPN. File Config, Cloud Config, connection LOG |
| Menu: IP Hunt | Tests host names/IPs: DNS + TCP 443/80 timing on your current network. "My IP" shows your public IP |
| Menu: Custom DNS | Cloudflare / Google / Quad9 / AdGuard / your own |
| Menu: Tethering | Opens hotspot settings and explains the Android limitation (see below) |
| Settings | Theme, auto-connect, MTU, keep-alive, kill switch shortcut, update URL, reset keys, clear data |

## Things to know

- **Encryption label.** WireGuard uses ChaCha20-Poly1305, not AES-256, so the app says "ChaCha20".
  I also changed "Military Grade Security" on the welcome screen to "Modern Encryption (WireGuard)",
  because that claim is not something the app can prove.
- **Server badge.** The design shows "OVPN". This engine is WireGuard, so the badge says "WG". Change it per server with `"badge"` in servers.json.
- **Tethering.** Android does not send hotspot clients' traffic through the phone's VPN on most phones. No app can change that.
- **Kill switch.** Only Android itself can block traffic when the VPN drops: Settings > Always-on VPN > "Block connections without VPN".
- **Registration API** is plain HTTP and only exchanges public keys. The token inside the app can be extracted
  by anyone who unpacks the APK, so treat it as a speed bump (the API is rate-limited, 30 per hour per IP) and rotate it
  by editing `/opt/scottypro/config.json` if it leaks. One server holds about 250 devices (the 10.66.66.0/24 pool).
- **"Earn more time!"** is a local daily allowance and only applies if you set `time_limit_minutes`. A user who clears app data resets it.
- **Cleartext HTTP** is allowed in the manifest for that API.

## Not yet verified

I could not compile or run the Android app in my environment (no Android SDK, no internet for Gradle).
What I did check: all XML is well-formed, every `R.id` / layout / drawable / colour / string reference resolves, Java has no
syntax errors, and the server API was run and tested with a stub `wg` (registration, repeat registration, bad token, bad key, rate limit, client config).
Expect to fix a small compile error or two on the first AndroidIDE build; the connection log (Tunnel Pro > LOG) shows what happens at runtime.


## Java 8 version of this project
This copy is set up for IDEs that only have **Java 8** (Android Gradle Plugin 4.2.2, Gradle 6.9.4, compileSdk 31).
If your IDE already made its own project, keep ITS top-level `build.gradle` and `gradle-wrapper.properties` and only copy `app/src`.
