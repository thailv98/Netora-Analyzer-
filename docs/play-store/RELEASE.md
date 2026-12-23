# Building a release

Version: `versionName` 1.0.0, `versionCode` 1 (`app/build.gradle.kts`). Raise `versionCode` for every upload.

The application ID is `com.netora.netoraanalyzer`. Google Play never lets you change it after the first
upload. The code's package stays `com.yourstudio.netoraanalyzer`, which Google Play does not use.

## 1. Create your upload key (once)

```bash
keytool -genkeypair -v -keystore netora-upload.jks -alias upload -keyalg RSA -keysize 4096 -validity 10000
```

Keep the file and its passwords outside the repository, with a backup.

## 2. Tell Gradle about it

Create `keystore.properties` in the project folder. Git ignores it.

```properties
storeFile=/absolute/path/netora-upload.jks
storePassword=...
keyAlias=upload
keyPassword=...
```

On a build server, set `NETORA_STOREFILE`, `NETORA_STOREPASSWORD`, `NETORA_KEYALIAS` and
`NETORA_KEYPASSWORD` instead.

## 3. Build

```bash
./gradlew clean testDebugUnitTest lintDebug bundleRelease
```

The bundle is `app/build/outputs/bundle/release/app-release.aab`. Without a key it is built unsigned,
and Google Play rejects it.

```bash
jarsigner -verify app/build/outputs/bundle/release/app-release.aab
```

## 4. Test and publish

Upload to **internal testing** with Play App Signing on, run the purchase tests in `CONSOLE.md` and the
checklist below, read the pre-launch report, then promote. New personal developer accounts must run a
closed test before they can publish; the Console shows the current requirement.

## Checklist for a real phone

- [ ] WiFi Analyzer lists networks; a denied permission and location turned off are explained
- [ ] Signal Meter follows you around; turning WiFi off clears the reading
- [ ] Heatmap: choose a photo, measure points, leave during a measurement, share the image (Premium)
- [ ] Dead Zone Finder: walk out of range and back
- [ ] Speed and Bufferbloat Test on WiFi and on mobile data; leave during a test
- [ ] Ping, traceroute, DNS lookup, IP information, device scan, port check of your router
- [ ] Scan a WiFi QR code and join the network
- [ ] Light and dark mode, large text, rotation, airplane mode
- [ ] One phone each with Android 7–9, 10–12 and 13 or newer

## Instrumentation tests

```bash
./gradlew connectedDebugAndroidTest
```

They open every screen, check storage and upgrades, and run all purchase flows against a fake Google
Play. They reset the premium status and must run on a test device.
