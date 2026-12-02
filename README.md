# Nova VPN (Android, Jetpack Compose + Xray-core)

Three screens from the design: **Home** (map + region chips + slide-to-connect), **Connected** (plasma orb, timer, live download/upload), **Regions** (search, add, menu, your servers). The app ships with no servers: add yours with the **+** button; the flag and map position come from the proxy name.

## Before it will build

1. **Add the Xray core library.** Download `libv2ray.aar` (AndroidLibXrayLite, github.com/2dust/AndroidLibXrayLite → Releases) and put it at:
   `app/libs/libv2ray.aar`
2. **Add your servers** with the **+** button on the Regions screen, or bundle some in `app/src/main/assets/regions.json` (ships as an empty list). Each entry has a `link` share link; links on `example.com` or containing `REPLACE` are treated as placeholders and the app refuses to connect to them.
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
| Base64 as used in links / subscriptions | `core/LenientBase64.kt` |
| Run code when the screen resumes / stops | `ui/LifecycleEffects.kt` (`OnLifecycleEvent`) |

- The app excludes itself from the VPN (`addDisallowedApplication`) so Xray's own connection to your server doesn't loop.
- Download/upload speed is sampled each second from this app's own socket counters (that is Xray's traffic).
- Signal icon colour on the Regions list is a live TCP ping to each server (green < 120 ms, orange < 250 ms, red slower, grey unreachable).
- Picking a different region while connected switches the tunnel without disconnecting first.

## Known gaps / things to check

- **Xray TUN API.** `XrayCore.kt` assumes a recent libv2ray that exposes `Libv2ray.newCoreController(...).startLoop(config, tunFd)` and an Xray `tun` inbound. If your AAR has an older API (`newV2RayPoint`/`runLoop`, SOCKS inbound + tun2socks), adapt `XrayCore.kt` and the inbound in `XrayConfigBuilder.kt`.
- **Map borders** come from Natural Earth (public domain) via `app/src/main/assets/world.bin`. Generate it once with `python3 tools/generate_world_map.py` and commit it (the GitHub workflow also generates it automatically if it is missing). Without that file the app falls back to a very coarse outline with no borders.
- **Font** is `NovaFont` in `ui/theme/Type.kt` (system default today); to change it, add the font to `res/font/` and update that value.
- "Premium regions" is only a grouping for servers marked `"premium": true` in `regions.json`; there is no billing or locking.
- The Language row in Settings is a placeholder: it remembers a choice while the screen is open but nothing is translated yet.

## Supported protocols (share links)

`vless://`, `vmess://` (base64-JSON and URI style), `trojan://`, `ss://` (SIP002 + legacy), `hysteria2://` (also `hy2://`), `socks5://`, `wireguard://`.
Transports: tcp, ws, grpc, httpupgrade, xhttp, kcp; security: none / tls / reality.
Not supported: Shadowsocks plugins, TUIC. Self-signed servers need a certificate fingerprint (`pcs=` in the link): Xray removed `allowInsecure`.

## When a connection fails

Before starting the tunnel the app resolves the host and opens a TCP connection to it, and shows the reason if that fails.
Once connected it sends one real request through the tunnel; if that fails an orange warning appears on the Connected screen together with the last lines of Xray's error log (`files/xray.log`).

## Adding servers (Regions screen → +)

- **Subscription URL** – downloads the list (plain or base64 links), groups the servers under the subscription name; "Update subscriptions" in the ⋮ menu refreshes them.
- **Import from clipboard** – one or many links; a single http(s) URL is offered as a subscription.
- **Scan QR code** – in-app scanner (CameraX + ML Kit, bundled model, works offline). Asks for the camera permission; you can also pick a QR image from the album.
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
| Menus | `NovaMenuItem`, `NovaSubMenuItem`, `NovaMenuBack` | `components/NovaMenus.kt` |
| Forms / dialogs | `NovaTextField`, `NovaChipRow`, `NovaFieldLabel`, `NovaDialog` | `components/NovaUi.kt` |
| Pill / chip surface | `Modifier.chipSurface(shape)` | `components/PillSurface.kt` |

Rule of thumb: if a screen needs something that isn't in this table, add it here first, then use it.
The app has light and dark themes plus selectable accent colours (see `ui/theme/Theme.kt` and `data/AppSettings.kt`).
