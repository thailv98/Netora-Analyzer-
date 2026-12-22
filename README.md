# Netora Analyzer

Android app for WiFi analysis and network diagnostics. Kotlin, XML views, MVVM.

**Status: Phase 1.** Foundation, navigation and UI for every screen. Live measurements are not
implemented yet, and the app says so instead of showing simulated values.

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

To add a real measurement source, implement `MeasurementRepository` / `HistoryRepository` and
return the new implementation from `Repositories`.
