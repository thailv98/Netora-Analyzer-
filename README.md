# Netora Analyzer

Android app for WiFi analysis and network diagnostics. Kotlin, XML views, MVVM.

**Version 1.0.0.** All tools use real measurements. Follows the system's light or dark mode.

## Build

Requires JDK 17+ and Android SDK 36.

```bash
./gradlew assembleDebug testDebugUnitTest
```

Releases, Google Play setup and store texts: [`docs/play-store`](docs/play-store/RELEASE.md).

## Structure (`com.yourstudio.netoraanalyzer`)

The application ID is `com.netora.netoraanalyzer`; only the code uses the package name above.

| Package | Contents |
| --- | --- |
| `base` | `BaseActivity`, `BillingManager`, `PremiumPlan`, `LocationPermission` |
| `model` | Data classes and pure calculations (`HeatmapMath`, `SurveyMath`, `BufferbloatGrade`) |
| `data` | Repositories (wired in `Repositories`), SQLite storage and network protocols |
| `ui` | One package per area, plus shared `common` and `widget` components |

## Measurements

- **WiFi scan:** `WifiManager.startScan`, on opening the screen and on request. Android 9+ allows
  four scans per two minutes, and needs precise location access with location services on.
- **Signal:** polled once per second while the Signal Meter is visible.
- **Speed:** `speed.cloudflare.com` over HTTPS with four connections, up to 8 seconds or
  200/100 MB down/up (70/30 MB when metered). Packet loss uses the system `ping` command.
- **Heatmap point:** six readings, one per second. Android refreshes the signal strength only about
  every three seconds, so the first three are discarded and the rest averaged. Colors between points
  are interpolated by inverse distance; areas far from any point stay empty.
- **Dead zones:** one sample per second, smoothed with a median of three. Weak is below -70 dBm,
  dead is below -80 dBm or disconnected, for at least three seconds. Phones cannot locate themselves
  indoors, so places are the names the user marks.
- **Bufferbloat:** median latency when idle and while downloading and uploading. The grade follows
  the larger increase: A below 30 ms, B below 60, C below 200, D below 400, F from 400.
- **Traceroute:** system `ping` with a rising TTL. Networks that block ICMP show no routers.
- **Ping:** ten single requests. **Port check:** 16 common TCP ports, local addresses only.
- **Device scan:** ping and TCP probes of the local IPv4 network, at most 510 addresses. Names come
  from multicast DNS and the router. Android 10+ hides hardware addresses from apps.
- **IP information:** public address from Cloudflare, network operator from Team Cymru over DNS.

WiFi passwords from QR codes are never stored.

## Premium

Five one-time products with the same benefits: unlimited heatmaps (one is free), heatmap images and
CSV export. `PremiumGate` holds the rules. The status is read from Google Play on every start and kept
for offline use. There is no server that verifies purchases, so a modified app could bypass the locks.
