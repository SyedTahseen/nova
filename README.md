# Nova VPN (Android, Jetpack Compose + Xray-core)

Main screens: **Home** (map + region chips + slide-to-connect), **Connected** (plasma orb, timer, live download/upload), **Regions** (search, add, menu, your servers) and **Settings** (theme and accent, kill switch, auto-reconnect, DNS, NetShield, split tunneling, root mode ...). There is also a home screen widget. The app ships with no servers: add yours with the **+** button; the flag and map position come from the proxy name.

## Before it will build

1. **Add the Xray core library.** Download `libv2ray.aar` (AndroidLibXrayLite, github.com/2dust/AndroidLibXrayLite → Releases) and put it at:
   `app/libs/libv2ray.aar`
2. **Add your servers** with the **+** button on the Regions screen. Optionally, ship a default list in `app/src/main/assets/regions.json` (a JSON array, empty by default; each entry has `id`, `city`, `country`, `code`, `lat`, `lon`, optional `premium`, and a `link` share link). Links on `example.com` or containing `REPLACE` are treated as placeholders and refused with a hint.
3. Open the folder in **Android Studio** (Ladybug or newer), let it sync (it will create the Gradle wrapper), then Run on a device. VPN does not work on most emulators.

## How it works

| Piece | File |
|---|---|
| Tunnel + foreground service | `vpn/NovaVpnService.kt` |
| UI ⇄ service state (status, timer, speed) | `vpn/VpnController.kt` |
| Only file touching the native lib | `core/XrayCore.kt` |
| Share link → Xray JSON | `core/ServerLink.kt`, `core/XrayConfigBuilder.kt` |
| Root mode (iptables instead of VpnService) | `vpn/RootProxy.kt`, `vpn/RedirectRelay.kt`, `vpn/RootShell.kt` |
| Saved settings, servers, subscriptions | `data/AppSettings.kt`, `data/RegionRepository.kt`, `data/SplitTunnel.kt` (all in one preferences file, `data/Prefs.kt`) |
| Screens | `ui/screens/*` |
| Orb, slider, map | `ui/components/OrbView.kt`, `SlideToggle.kt`, `ui/map/*` |

- The app excludes itself from the VPN (`addDisallowedApplication`) so Xray's own connection to your server doesn't loop.
- Download/upload speed is sampled each second from this app's own socket counters (that is Xray's traffic).
- Signal icon colour on the Regions list is a live TCP ping to each server (green < 120 ms, orange < 250 ms, red slower, grey unreachable).
- Picking a different region while connected switches the tunnel without disconnecting first.

## Known gaps / things to check

- **Not compiled or run yet.** It was written without an Android SDK or network, so expect to fix a few compile errors on first sync.
- **Xray TUN API.** `XrayCore.kt` assumes a recent libv2ray that exposes `Libv2ray.newCoreController(...).startLoop(config, tunFd)` and an Xray `tun` inbound. If your AAR has an older API (`newV2RayPoint`/`runLoop`, SOCKS inbound + tun2socks), adapt `XrayCore.kt` and the inbound in `XrayConfigBuilder.kt`.
- **Map borders** come from Natural Earth (public domain) via `app/src/main/assets/world.bin`. Generate it once with `python3 tools/generate_world_map.py` and commit it (the GitHub workflow also generates it automatically if it is missing). Without that file the app falls back to a very coarse outline with no borders.
- **Font** is the system sans-serif; drop your design font into `res/font/` and set it in `ui/theme/Theme.kt`.
- "Premium regions" is only a grouping; there is no billing or locking. The banner's arrow currently shows a toast.
- Banner text reads "Europe, USA, Canada" (the mockup says "Europa").

## Supported protocols (share links)

`vless://`, `vmess://` (base64-JSON and URI style), `trojan://`, `ss://` (SIP002 + legacy), `socks5://`, `wireguard://`.
Transports: tcp, ws, grpc, httpupgrade, xhttp, kcp; security: none / tls / reality.
Not supported: Shadowsocks plugins, Hysteria / TUIC (need a different core).

## When a connection fails

Before starting the tunnel the app resolves the host and opens a TCP connection to it, and shows the reason if that fails.
Once connected it sends one real request through the tunnel; if that fails an orange warning appears on the Connected screen together with the last lines of Xray's error log (`files/xray.log`).

## Adding servers (Regions screen → +)

- **Subscription URL** – downloads the list (plain or base64 links), groups the servers under the subscription name; "Update subscriptions" in the ⋮ menu refreshes them.
- **Import from clipboard** – one or many links; a single http(s) URL is offered as a subscription.
- **Scan QR code** – in-app scanner (CameraX + ML Kit, works offline) that also reads QR codes from an image in the album; the camera permission is requested when the scanner opens.
- **Manual input** – paste a link, or fill in protocol / address / port / ID / transport / security fields.

The ⋮ menu has Test, Sort (default / fastest / name), Group by (source / country / protocol / none) and Delete (unreachable, duplicates, manual servers, subscriptions, all).
Subscription URLs may be plain http, so cleartext traffic is allowed in the manifest.

## Design system (keep new screens consistent)

Everything visual comes from `ui/theme/` and `ui/components/`; screens never type colours, sizes, radii or animation specs.
See [DESIGN_SYSTEM.md](DESIGN_SYSTEM.md) for the tokens and components, and run `python3 tools/check_design_tokens.py` (CI does too) to catch violations.
The app supports a light and a dark theme and several accent colours (`Nova` in `theme/Theme.kt`).
