# Mi Watch Bridge — Xiaomi Watch 5 Automatic Sleep DND

**Automatically turn on Do Not Disturb (DND) when you fall asleep and turn it off when you wake up on Xiaomi Watch 5.**

Mi Watch Bridge is a rootless, standalone Wear OS app for Xiaomi Watch 5 (blenny) that provides **sleep detection-based DND automation**, without a fixed bedtime schedule, a continuously connected phone or periodic sleep polling. It uses Xiaomi's native sleep detector and Android's app-associated DND rule. It also extends [Mi Complication Bridge](https://github.com/lindepuu/wearos-mi-complication-bridge) to keep health and weather complications updating on custom Watch Face Format (WFF) watch faces.

Looking for automatic sleep mode or Bedtime Mode on Xiaomi Watch 5? If your goal is to silence notifications automatically based on detected sleep rather than manually enabling DND or using a schedule, the Automatic Sleep DND feature is intended for that use case. It controls notification interruptions; it does not replace Xiaomi's native sleep mode or toggle the entire system Bedtime Mode.

![Version](https://img.shields.io/badge/version-0.1.0--alpha.7-orange)
![Platform](https://img.shields.io/badge/platform-Wear%20OS-blue)
![Device](https://img.shields.io/badge/device-Xiaomi%20Watch%205-orange)
![Root](https://img.shields.io/badge/root-not%20required-brightgreen)
[![Download APK](https://img.shields.io/badge/download-APK-brightgreen)](https://github.com/balu100/mi-watch-bridge/releases/download/v0.1.0-alpha.7/Mi-Watch-Bridge-v0.1.0-alpha.7.apk)

> [!IMPORTANT]
> **On-device milestone (2026-12-16):** Automatic Sleep DND completed four consecutive sleep/wake cycles during a natural overnight test on Xiaomi Watch 5. All four ON requests returned ACTIVE and all four OFF requests returned INACTIVE for the app's own Zen rule. This is an experimental alpha; longer-term reliability, effective notification behavior throughout sleep, and battery impact still need validation. Do not rely on it for critical notifications.

## Features

| Feature | What it does |
| --- | --- |
| **Automatic Sleep DND** | Requests DND when the native sleep detector reports sleep onset, and releases the app's DND rule when you wake up. |
| **Complication Bridge** | Keeps the Xiaomi watch-face provider from being frozen by Android, helping custom Watch Face Format (WFF) faces continue receiving complication updates. Supports 35 Xiaomi data sources. |
| **Independent controls** | Use either feature alone or both together. Disabling Automatic Sleep DND also stops its sleep subscription. |
| **Standalone operation** | Runs directly on the watch, without root or a continuously connected phone. |
| **Event-driven design** | Uses Xiaomi's existing sleep events instead of polling or implementing a second sleep detector. |
| **Recovery and diagnostics** | Includes bounded cleanup retries, connection recovery, app-specific DND readback and optional developer tools. |

## Compatibility

| | |
| --- | --- |
| Tested device | **Xiaomi Watch 5 (blenny)** |
| Tested firmware | Global `OS3.0.3.70.WO61WMIXM` |
| Tested Android version | Android 16 (API 36) |
| Automatic DND requirement | Android 15 (API 35) or newer, with notification policy access |

Other Xiaomi Watch models, Redmi watches, firmware versions and regional variants have not been validated. This is not a generic sleep automation app for all Wear OS devices.

## Installation

### Download APK

**[Download Mi Watch Bridge v0.1.0-alpha.7 APK](https://github.com/balu100/mi-watch-bridge/releases/download/v0.1.0-alpha.7/Mi-Watch-Bridge-v0.1.0-alpha.7.apk)** · [Release notes and all downloads](../../releases)

This is a debug-signed alpha prerelease, not a production release.

Enable developer options and wireless debugging on the watch, then pair/connect using ADB. Run the following in the directory containing the downloaded APK:

```bash
adb devices -l
adb -s <watch-serial> install -r Mi-Watch-Bridge-v0.1.0-alpha.7.apk
```

Replace `<watch-serial>` with your watch's actual serial or IP address and port.

SHA-256 (published release asset):

```text
7c55469fb031c0e951a087ed6d0e91fff087e4953f76eef15d3c6531e195fc5c
```

### Build from source

You need Git, the Android SDK 37, a compatible JDK for the project's Gradle wrapper, and ADB platform tools.

```bash
git clone https://github.com/balu100/mi-watch-bridge.git
cd mi-watch-bridge
./gradlew :app:assembleDebug
```

On Windows, run:

```powershell
.\gradlew.bat :app:assembleDebug
```

Enable developer options and wireless debugging on the watch, pair/connect using ADB, and check its serial:

```bash
adb devices -l
adb -s <watch-serial> install -r app/build/outputs/apk/debug/app-debug.apk
```

Replace `<watch-serial>` with the connected watch's actual serial or IP address and port.

**If you already use the original Mi Complication Bridge:** disable its bridge before enabling this fork to avoid duplicate bindings. This app has a separate package ID (`com.lindepuu.mibridge.sleepdnd`) and does not overwrite the original app.

**Updating:** APK updates must use the same signing key as the installed app. A locally built debug APK may be signed differently from the published APK. Do not uninstall just to resolve a signature mismatch without first disabling automation and exporting any diagnostic logs you want to keep.

## How to automatically enable DND when sleeping on Xiaomi Watch 5

The main screen has two independent switches.

### Automatic Sleep DND

1. Open Mi Watch Bridge.
2. Select **Grant DND access** if permission is missing.
3. Return to the app and turn on **Automatic Sleep DND**.
4. Use the watch normally. The app waits for a new accepted sleep event rather than activating DND based on the initial, potentially cached report.

The switch controls both native sleep monitoring and DND automation. Turning it off stops monitoring and requests deactivation of the app-owned DND rule. Native/manual DND rules are not intentionally changed.

If the watch does not expose the DND access settings screen, grant access from ADB:

```bash
adb -s <watch-serial> shell cmd notification allow_dnd com.lindepuu.mibridge.sleepdnd
```

If the app displays **Recovery pending**, restore DND access if necessary and use **Retry cleanup**. Unconfirmed rule state is not treated as verified success.

### Complication Bridge

1. Enable **Complication Bridge**.
2. Select a compatible custom WFF watch face with Xiaomi complications.
3. If updates remain frozen, use **Unfreeze** and reselect the watch face if necessary.

The bridge is enabled by default; automatic sleep DND is opt-in. If you only need sleep automation, turn off Complication Bridge. When both features are disabled, the shared foreground service is no longer needed for normal monitoring.

After setup, you can turn off wireless debugging. ADB is not required for normal operation.

## Frequently asked questions

### Can Xiaomi Watch 5 automatically turn on Do Not Disturb when I fall asleep?

Mi Watch Bridge provides this functionality as an experimental third-party app. Install the [alpha APK](https://github.com/balu100/mi-watch-bridge/releases/download/v0.1.0-alpha.7/Mi-Watch-Bridge-v0.1.0-alpha.7.apk), grant DND access, and enable Automatic Sleep DND. Four complete automatic sleep/wake cycles were verified through app-rule readback in an overnight test on firmware OS3.0.3.70.WO61WMIXM. This is evidence for the app's functionality, not a claim about whether all stock Xiaomi firmware versions offer a similar feature.

### Does automatic sleep DND need a schedule, root, Tasker, a phone app or a permanent ADB connection?

No. It runs on the watch and listens to the native Xiaomi sleep events. ADB is needed for sideloading and may be needed for initial permission setup, but not for normal automation. No external automation app is required.

### Does it turn DND off automatically when I wake up?

Yes, on receipt of an accepted native wake event it requests OFF for its own Android DND rule. It does not intentionally disable separate manual or scheduled DND rules. Missed events, revoked permissions and unconfirmed cleanup are handled on a best-effort basis, as described below.

### Does this enable full Wear OS Bedtime Mode or fix Xiaomi's native sleep mode?

No. This is sleep-triggered Do Not Disturb automation, not a replacement for full Bedtime Mode. It does not change always-on display, wrist gestures, display brightness or the native sleep classifier.

### Does it work on Xiaomi Watch 2, Watch 2 Pro, Redmi Watch or other Wear OS watches?

Those models have not been validated. The supported test target is Xiaomi Watch 5 (blenny), running Android 16 on global firmware OS3.0.3.70.WO61WMIXM. The DND API requires Android 15+, but that alone does not establish hardware or firmware compatibility.

### Can it also fix Xiaomi Watch 5 steps, heart rate or weather complications not updating on a custom watch face?

The separate Complication Bridge feature retains the original keep-alive and refresh mechanism for 35 Xiaomi data sources. It can be enabled independently of sleep DND. An intermittent refresh issue has been observed; long-term stability is still under test.

## How it works

The sleep module listens to Xiaomi's native health service through a Binder subscription to Topic 5. It does not collect a new stream of heart-rate or motion measurements.

| Native sleep state | Automation |
| --- | --- |
| `5` | Request app DND ON |
| `4` | Request app DND OFF |
| `3` or unsupported values | Ignore for state transitions |

Initial subscription reports and reports received before successful subscription are ignored for actuation. Repeated sleep states do not continuously reassert DND. State detection and successful DND actuation are tracked separately.

On Android 15+, the app uses its associated implicit Zen rule rather than deliberately changing unrelated DND rules or global notification policy. The priority notification policy determines which notifications may still interrupt you.

Connection loss, service shutdown and restart recovery request cleanup of the app's rule. A best-effort 12-hour non-wakeup expiry protects against missed wake events. This is not a hard deadline: suspend, Doze, force-stop, permission revocation or unavailable rule readback can delay or prevent cleanup. Persistent unconfirmed cleanup can also prevent the next automatic activation.

## Battery and privacy

- No periodic sleep-state polling, extra sleep sensor sampling, application-acquired wakelock for sleep monitoring, or wakeup alarm for DND expiry/retries.
- Both modules share one foreground service. The complication bridge intentionally keeps Xiaomi's watch-face provider runnable and may add power consumption.
- Actual incremental battery use has not yet been measured.
- Sleep diagnostics are stored locally in bounded no-backup logs (two files, up to 16 KiB each under normal operation).
- Logs may contain health-related data. Review and redact them before sharing.

## Developer tools and troubleshooting

Tap the **Mi Watch Bridge** title seven times in succession to reveal Developer tools:

- Read-only native sleep diagnostics, without DND automation.
- Manual DND ON/OFF tests and app-rule/global DND status checks.
- Detailed complication bridge and connection status.

Disable automation before manual DND tests and always turn test DND off afterward. Hide the developer tools using the hide button or by tapping the title seven more times. Diagnostic-only monitoring remains active until explicitly stopped; its status is visible on the main screen.

For debug builds, retrieve the current sleep log with:

```bash
adb -s <watch-serial> shell run-as com.lindepuu.mibridge.sleepdnd cat /data/user_de/0/com.lindepuu.mibridge.sleepdnd/no_backup/sleep-events.log
```

When [reporting an issue](../../issues), include your watch model, firmware, app version, enabled feature, expected and actual behavior, and relevant redacted logs.

## Project status

| Component | Status |
| --- | --- |
| Complication bridge | Retained; updates observed working with sleep automation both enabled and disabled. An intermittent refresh issue was reported and recovered; cause and long-term stability remain open. |
| Native sleep/wake subscription | Verified across two natural overnight captures, including repeated sleep/wake events |
| Manual DND and independent native/manual DND preservation | Verified in a separate on-device test |
| Automatic sleep-to-DND cycle | Verified on-device: 4/4 ON and 4/4 OFF app-rule readbacks in one overnight automation test |
| Alpha.7 interface | APK prerelease published; full UI regression testing pending |
| Battery impact | Measurement pending |

### Overnight validation

The automation test on 2026-12-16 recorded eight accepted transitions (four sleep, four wake), all followed by the expected app-rule readback. No cleanup failure, reconnect, or retry was recorded during the test interval. The observed callback-to-readback interval was approximately 18–105 ms across all eight transitions; this measures app-side response, not the native detector's latency. The operator approximately confirmed the repeated awakenings. Exact physiological timing and notification suppression throughout each interval were not independently measured. See [research findings](findings.md#11-overnight-automatic-dnd-validation-2026-12-16) for evidence and limits.

## Documentation

- [Research findings](findings.md) — firmware analysis, native sleep protocol and evidence.
- [Sleep/DND testing guide](SLEEP_DND_TEST.md) — setup, diagnostics and regression checklist.
- [Complication bridge technical background](docs/complication-bridge.md) — original mechanism and supported data sources.
- [Changelog](CHANGELOG.md) — version history and reliability improvements.

## Credits

Mi Watch Bridge builds on [Mi Complication Bridge](https://github.com/lindepuu/wearos-mi-complication-bridge) by [lindepuu](https://github.com/lindepuu). Original attribution is retained.

This is an independent community project, not affiliated with or endorsed by Xiaomi or Google.
