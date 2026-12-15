# Mi Watch Bridge

**An independent, on-watch toolkit for Xiaomi Watch 5 (Wear OS).**

Mi Watch Bridge extends [Mi Complication Bridge](https://github.com/lindepuu/wearos-mi-complication-bridge) with native sleep-event diagnostics and Do Not Disturb research. It is not affiliated with Xiaomi.

> **Alpha preview — 0.1.0-alpha.1**
> The complication bridge is inherited from upstream. Sleep monitoring is experimental and read-only. Automatic sleep-triggered DND is **not enabled**; do not rely on this preview to silence notifications while sleeping.

## Features and progress

| Module | Status |
| --- | --- |
| WFF complication keep-alive and refresh | Upstream functionality retained; 35 Xiaomi data sources |
| Native sleep-event monitor | Rootless Binder subscription and local diagnostic log verified |
| Manual DND controls | Tested on Android 16; independent manual DND preserved in observed test |
| Automatic sleep-triggered DND | State 5/4 delivered in first overnight test; automation not yet enabled |
| Wear OS Health Services capability probe | Debug only; ASLEEP not advertised on tested firmware |

The goal is a single low-overhead app with independent, opt-in experimental modules, sharing one foreground service. No root, permanently connected phone, added sleep sensor classifier, or periodic sleep-state polling is required by the current monitor. Actual incremental battery use has not yet been measured.

## Compatibility

Test device: **Xiaomi Watch 5 (blenny)**, global firmware `OS3.0.3.70.WO61WMIXM`, Android 16 (API 36). Earlier static analysis includes firmware .68. Other Xiaomi watches, Redmi watches, regions and versions have not been validated.

## Install / build

For an available preview APK, see [Releases](../../releases). Alternatively build the source using Android Studio or the Gradle wrapper with JDK/Android SDK 37 installed:

```sh
./gradlew :app:assembleDebug
adb -s <watch-serial> install -r app/build/outputs/apk/debug/app-debug.apk
```

On Windows use `gradlew.bat`. The app uses package ID `com.lindepuu.mibridge.sleepdnd` to coexist with the upstream package. Disable the upstream complication bridge before using the combined app, to avoid duplicate bindings. ADB is only needed for sideloading and optional diagnostics, not normal operation.

**Signing:** preview/debug APKs built on different machines may have different signing keys. An APK signed with a different key cannot update an existing installation. Build with the same local debug keystore to preserve existing app data; do not uninstall a running diagnostic build merely to update its branding. Export logs before any uninstall.

## Usage

- **Complication bridge:** enable Keep-Alive Bridge, then use a custom WFF face. If previously frozen, tap Unfreeze and reselect the face if needed.
- **Sleep monitor:** enable the experimental toggle to record native Topic 5 reports. It does not change DND.
- **Manual DND test:** grant notification policy access, test ON/OFF, and turn the test off afterward. Independent native/manual rules are not intentionally cleared.
- Turn wireless debugging off when no longer needed. Enabled features use the existing direct-boot-aware foreground service.

## Research and testing

- [Current research findings](findings.md) — firmware, protocol, verified results, open hypotheses and next steps.
- [Sleep/DND test guide](SLEEP_DND_TEST.md) — reproducible diagnostics and permission setup.
- [Original complication bridge technical background](docs/complication-bridge.md) — upstream mechanism and supported data sources.
- [Changelog](CHANGELOG.md)

Current milestone (2026-12-15): the first overnight diagnostic test delivered both state 5 (confirmed sleep) and state 4 (awake), with no recorded reconnect. State 3 appeared around both transitions and is ambiguous; invalid statistics also accompanied genuine-looking transitions. The next step is opt-in experimental automation using only candidate states 5/4, with safe DND ownership and reconnect handling. Independent timing correlation, repeatability and automatic DND behavior remain unverified.

## Privacy and support

Sleep reports are kept in bounded, device-local no-backup logs. They may contain health information; review and redact logs before posting an issue. This repository publishes research notes, not raw personal bugreports, proprietary firmware binaries or device-specific identifiers. When reporting an issue, include firmware version, enabled module, expected behavior and redacted relevant events.

## Credits

The original complication bridge was developed by [lindepuu](https://github.com/lindepuu/wearos-mi-complication-bridge). This fork extends that work; existing source attribution is retained.
