# Netora Analyzer

Android app for WiFi analysis and network diagnostics. Kotlin, XML views, MVVM.

**Status: Phase 2.** WiFi Analyzer, Signal Meter, Speed Test and Network information use real
measurements. WiFi Heatmap, Dead Zone Finder and the other network tools are not implemented yet,
and the app says so instead of showing simulated values.

## Build

Requires JDK 17+ and Android SDK 36.

```bash
./gradlew assembleDebug testDebugUnitTest
```

## Structure (`com.yourstudio.netoraanalyzer`)

| Package | Contents |
| --- | --- |
| `base` | `BaseActivity`, `BillingManager`, `PremiumPlan`, `LocationPermission` |
| `model` | `ToolType`, `ToolUiState`, `ConnectionState`, `HistoryEntry` |
| `data` | Repository interfaces and implementations, wired in `Repositories` |
| `ui` | One package per area, plus shared `common` and `widget` components |

## Measurements

- **WiFi scan:** `WifiManager.startScan`, on opening the screen and on request. Android 9+ allows
  four scans per two minutes, and needs precise location access with location services on.
- **Signal:** polled once per second while the Signal Meter is visible.
- **Speed:** `speed.cloudflare.com` over HTTPS with four connections, up to 8 seconds or
  200/100 MB down/up (70/30 MB when metered). Packet loss uses the system `ping` command.

To make another tool work, set `isAvailable` in `ToolType` and add its repository to `Repositories`.
