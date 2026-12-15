# Mi Watch Bridge

**An independent, on-watch toolkit for Xiaomi Watch 5 (Wear OS).**

Mi Watch Bridge extends [Mi Complication Bridge](https://github.com/lindepuu/wearos-mi-complication-bridge) with native sleep-event diagnostics and Do Not Disturb research. It is not affiliated with Xiaomi.

> **Alpha preview — 0.1.0-alpha.7**
> Automatic sleep-triggered DND is implemented as an experimental opt-in (default OFF). State 5/4 delivery and manual DND were tested separately; this combined automation build is not yet validated on-device. Do not rely on it for critical notification behavior.

## Features and progress

| Module | Status |
| --- | --- |
| WFF complication keep-alive and refresh | Upstream functionality retained; 35 Xiaomi data sources |
| Native sleep-event monitor | Rootless Binder subscription and local diagnostic log verified |
| Manual DND controls | Tested on Android 16; independent manual DND preserved in observed test |
| Automatic sleep-triggered DND | Opt-in state machine implemented; end-to-end testing pending |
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

- **Complication Bridge:** enable the switch, then use a custom WFF face. If previously frozen, tap Unfreeze and reselect the face if needed.
- **Automatic Sleep DND:** grant DND access first, then enable the switch. It enables monitoring, clears any previous app test rule and waits for a new accepted transition. State 5 requests app DND ON; 4 requests OFF; 3 is ignored and duplicates do not reassert a successful ON. Turning the switch off stops monitoring and requests release of the app-owned DND rule. The complication bridge is independent.
- **Developer tools:** tap the title seven times in succession to reveal standalone sleep diagnostics, raw status, and manual DND ON/OFF/status tests. Manual tests require automation to be off. Always turn test DND off afterward. Independent native/manual rules are not intentionally cleared.
- Turn wireless debugging off when no longer needed. Enabled features use the existing direct-boot-aware foreground service.

## Research and testing

- [Current research findings](findings.md) — firmware, protocol, verified results, open hypotheses and next steps.
- [Sleep/DND test guide](SLEEP_DND_TEST.md) — reproducible diagnostics and permission setup.
- [Original complication bridge technical background](docs/complication-bridge.md) — upstream mechanism and supported data sources.
- [Changelog](CHANGELOG.md)

Current milestone (2026-12-15): the first overnight diagnostic test delivered both state 5 (confirmed sleep) and state 4 (awake), with no recorded reconnect. State 3 appeared around both transitions and is ambiguous; invalid statistics also accompanied genuine-looking transitions. The timestamps matched the user's reported sleep/wake times. The next step is on-device testing of the opt-in automation now implemented. Initial subscription snapshots and pre-subscribe-success reports are ignored; disconnect, stop and startup recovery request OFF for the app-owned rule. A best-effort, inexact 12-hour non-wakeup alarm guards missed wake events. It may be delayed during suspend/Doze and is not guaranteed after force-stop or permission revocation. Alpha.3 also separates failed actuation from detected state, retries OFF with bounded non-wakeup backoff, avoids unbounded Binder retry queues and coalesces overlapping complication refresh batches within the same binding generation. A genuinely blocked synchronous Binder transaction is not forcibly interrupted. Alpha.4 reads back the app-owned implicit rule after requests, logs unknown/unconfirmed results, and fixes failed binding cleanup and retry backoff. Readback uses a public API with the observed AOSP implicit rule ID; vendor visibility and activation timing must be checked on the watch. Alpha.5 keeps cleanup pending on UNKNOWN readback and restores pending retry alarms during startup/update recovery without replenishing the retry budget. Persistent UNKNOWN can prevent later automatic activation; validate rule visibility on-device first. Alpha.6 also distinguishes absent implicit rules from unknown state when prior visibility was established, and associates retry deadlines with BOOT_COUNT to handle missed reboot broadcasts. Repeatability, automatic DND behavior and battery impact remain unverified.

## Privacy and support

Sleep reports are kept in bounded, device-local no-backup logs. They may contain health information; review and redact logs before posting an issue. This repository publishes research notes, not raw personal bugreports, proprietary firmware binaries or device-specific identifiers. When reporting an issue, include firmware version, enabled module, expected behavior and redacted relevant events.

## Credits

The original complication bridge was developed by [lindepuu](https://github.com/lindepuu/wearos-mi-complication-bridge). This fork extends that work; existing source attribution is retained.

### Simplified controls (alpha.7)

The main screen has two independent switches: **Complication Bridge** and **Automatic Sleep DND**. Automatic Sleep DND controls both the native monitor and automation. If permission is missing, grant DND access and then explicitly enable the feature. Tap the title seven times in succession to reveal Developer tools (raw monitor-only mode, manual ON/OFF and DND status check). Tap seven times again or use Hide developer tools to hide them. Existing monitor-only opt-ins remain visible with a Stop diagnostics action. The main status reads the app rule when the UI is visible; it does not poll in the background. UNKNOWN or absent/hidden readback is not displayed as confirmed DND active.
