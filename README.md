# Nova VPN (Android, Jetpack Compose + Xray-core)

Three screens from the design: **Home** (map + region chips + slide-to-connect), **Connected** (plasma orb, timer, live download/upload), **Regions** (search, add, menu, your servers). The app ships with no servers: add yours with the **+** button; the flag and map position come from the proxy name.

## Before it will build

1. **Add the Xray core library.** Download `libv2ray.aar` (AndroidLibXrayLite, github.com/2dust/AndroidLibXrayLite → Releases) and put it at:
   `app/libs/libv2ray.aar`
2. **Add your servers** in `app/src/main/assets/regions.json`. Each region has a `link` share link. The shipped links are placeholders (the app says so when you try to connect) – add real ones here or with the **+** button on the Regions screen.
3. Open the folder in **Android Studio** (Ladybug or newer), let it sync (it will create the Gradle wrapper), then Run on a device. VPN does not work on most emulators.

## How it works

| Piece | File |
|---|---|
| Tunnel + foreground service | `vpn/NovaVpnService.kt` |
| UI ⇄ service state (status, timer, speed) | `vpn/VpnController.kt` |
| Only file touching the native lib | `core/XrayCore.kt` |
| Share link → Xray JSON | `core/ServerLink.kt`, `core/XrayConfigBuilder.kt` |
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

## Root mode (Settings → Connection → Root mode)

Instead of Android's VPN service (no VPN permission dialog, no key icon, apps that refuse to run behind a VPN work), the app runs Xray as a local proxy and uses **root iptables rules** to push other apps' traffic into it. It needs a rooted phone (Magisk, KernelSU or APatch) and a kernel with iptables `owner` match and `REDIRECT`; the first time, the root manager asks to allow Nova.

| Piece | File |
|---|---|
| `su` shell | `vpn/RootShell.kt` |
| iptables rules, watchdog, port choice | `vpn/RootProxy.kt` |
| TCP redirect target (reads `SO_ORIGINAL_DST`, forwards to Xray's SOCKS inbound) | `vpn/RedirectRelay.kt` |
| Root inbounds (SOCKS for the relay + DNS) | `core/XrayConfigBuilder.kt` (`rootPorts`) |
| Connect / reconnect / kill switch | `vpn/NovaVpnService.kt` (`connectOnce`) |

- TCP of every normal app (uid ≥ 10000) is redirected to `RedirectRelay`, which reads the original destination with `SO_ORIGINAL_DST` and forwards the connection to Xray's local SOCKS inbound (password protected, random per connect). It is **not** a `dokodemo-door` + `followRedirect` inbound: that makes Xray call `setsockopt(IP_TRANSPARENT)`, which needs `CAP_NET_ADMIN`, so inside an app it fails with "operation not permitted" and Xray never opens the inbound. Reading `SO_ORIGINAL_DST` needs no privileges (done through `Os.getsockoptTimeval`, so it needs a 64-bit build: arm64-v8a).
- DNS (UDP 53) is redirected to Xray's DNS inbound for **every** uid except Nova's own, because Android's resolver (netd) sends apps' queries under a system uid below 10000. It is answered through the proxy.
- On disconnect the rules are removed before Xray stops, so traffic is never pointed at a closed port.
- Other UDP (QUIC, calls, games) is rejected rather than leaked, and IPv6 is rejected so apps use IPv4. Real UDP and IPv6 need Xray to run as root (TPROXY / TUN), which the in-app libv2ray can't do.
- The app itself and system / root processes (uid < 10000) are never redirected, so Xray's own connection to the server can't loop.
- Split tunneling, Allow LAN, NetShield and DNS settings all apply. MTU and IPv6 don't (no tunnel interface).
- Kill switch: when the core drops, the rules stay and point at a closed port, so nothing gets out. Disconnecting removes them.
- Safety net: a root watchdog removes the rules if the app process dies, and the app also cleans up on its next start. If the internet ever looks stuck, run `su -c sh /data/local/tmp/nova_root_clear.sh`.
- Rules live in chains named `NOVA_N_*`, `NOVA_F_*`, `NOVA_6_*` and are swapped generation by generation, so changing settings while connected has no gap.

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
- **Scan QR code** – Google code scanner (needs Google Play services; no camera permission in the app).
- **Manual input** – paste a link, or fill in protocol / address / port / ID / transport / security fields.

The ⋮ menu has Test, Sort (default / fastest / name), Group by (source / country / protocol / none) and Delete (unreachable, duplicates, manual servers, subscriptions, all).
Subscription URLs may be plain http, so cleartext traffic is allowed in the manifest.

## Design system (keep new screens consistent)

Everything visual comes from `ui/theme/` and `ui/components/`. Don't type colours, sizes or radii in a screen.

| Need | Use | Where |
|---|---|---|
| Colour | `Nova.Lime`, `Nova.TextMuted`, `Nova.Card` … | `theme/Theme.kt` |
| Text | `Text(..., style = NovaType.Body)` (Display, ScreenTitle, Title, Heading, Body, Secondary, Caption, Small, Label …) | `theme/Type.kt` |
| Corners | `NovaShapes.Card / Pill / Control / Field / Small` | `theme/Shape.kt` |
| Spacing | `NovaSpace.S / M / L / Xl` | `theme/Shape.kt` |
| Lime button | `PrimaryButton` | `components/NovaUi.kt` |
| Empty state | `EmptyStateCard` | `components/NovaUi.kt` |
| Icon pill (search, add, back) | `NovaIconPill` | `components/NovaUi.kt` |
| Headings | `SectionHeader`, `SectionLabel` | `components/NovaUi.kt` |
| Menus | `NovaMenuItem`, `NovaSubMenuItem`, `NovaMenuBack`, `NovaMenuLabel` | `components/NovaUi.kt` |
| Forms / dialogs | `NovaTextField`, `NovaChipRow`, `NovaFieldLabel`, `NovaDialog` | `components/NovaUi.kt` |
| Pill / chip surface | `Modifier.chipSurface(shape)` | `components/PillSurface.kt` |

Rule of thumb: if a screen needs something that isn't in this table, add it here first, then use it.
The app is dark-only; adding a light theme later means giving `Nova` light values and switching in `NovaTheme`.

## Debug logs (Settings → Support → Debug logs)

Shows what the connect / root code did (steps, errors, `iptables` output, drops and reconnects), kept across app restarts. **Snapshot** adds the Xray core log and, in root mode, the rules as root sees them (also `/data/local/tmp/nova_root_watch.log`). **Copy** / **Share** send it to support. Server addresses and keys are never logged.
