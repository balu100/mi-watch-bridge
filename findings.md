# Xiaomi Watch 5 — native integration findings

**Public research checkpoint | 2026-12-15 | First overnight callback validation**

This is a consolidated, public-safe revision of the investigation notes (including findings-v2). Exact private health statistics, personal sleep timestamps, host paths and raw diagnostic archives are omitted. Firmware offsets and technical observations are retained. The notes distinguish runtime evidence, static reconstruction and hypotheses; no firmware fix has been deployed.

## 1. Objective and status

Implement reliable, native sleep-triggered Do Not Disturb on Xiaomi Watch 5 (blenny), without root, a continuously connected phone, polling, extra sensor sampling or application-acquired wakelocks for sleep monitoring. Preserve manually activated DND. The existing complication bridge remains a separate module.

| Area | Status |
| --- | --- |
| Android DND actuation | Manual ON/OFF and independent native/manual DND preservation verified in a test |
| Native physiological detector | Genuine onset and wake transitions observed in MCU offline logs |
| Automatic screen sleep behavior | Wrist tilt suppressed during sleep and restored on wake |
| Xiaomi Binder interface | Binding, subscribe result 0, and callback delivery verified |
| Live Topic 5 onset/wake delivery | State 5 and 4 received during one natural overnight test; independent timing correlation and repeatability pending |
| Daytime state 3 | Associated with historical-statistics refresh; exact raw state unknown |
| CPC config ACK | Expected type 20, received type 8; mismatch and retry verified |
| Native automatic system sleep mode | Implementation identified; enabled behavior / Android DND integration unverified |
| WHS ASLEEP | Not advertised on tested firmware |
| Direct CPC access | Reflection probe fails before JNI; likely hidden API, not conclusively confirmed |

**Current decision:** Topic 5 is the primary candidate. The earlier installed diagnostic build is read-only. Alpha.2 implements a separate opt-in automation state machine; on-device validation is pending.

## 2. Device and diagnostic implementation

Global build `OS3.0.3.70.WO61WMIXM`, fingerprint `xiaomi/blenny/blenny:16/BP2A.250805.014/OS3.0.3.70.WO61WMIXM:user/release-keys`. Android 16/API 36, ARM32, locked verified boot. Some earlier APK captures are from .68; cross-version equivalence is not assumed.

Package `com.lindepuu.mibridge.sleepdnd`. Diagnostic baseline commit `d3dd7abf1821cf4f877e8dae18b7ac9a69e9a408`. SleepMonitor uses the existing foreground-service lifecycle, bounded 16 KiB current + one previous local log, serialized Binder operations and failure-only reconnect scheduling. No new classifier or periodic sleep-state query. Foreground service and live outgoing Binder binding verified on-device. Neither proves continuous delivery across suspension or measured battery impact.

```sh
adb shell run-as com.lindepuu.mibridge.sleepdnd cat /data/user_de/0/com.lindepuu.mibridge.sleepdnd/no_backup/sleep-events.log
```

Before the first overnight test, all received sleep reports were state 3. The overnight test changed that conclusion (see section 4). No DailyRemind event was observed. Initial reports may be cached, and subsequent reports are not proof of freshness. Manual test DND uses the modern app-associated Zen rule; do not clear a user's unrelated rule.

## 3. Android protocol

Exported component `com.xiaomi.miwear.healthservices/.MiHealthService`, action `com.xiaomi.miwear.healthservices.action.BIND_MI_HEALTH_SERVICE`.

| Interface | Relevant transactions |
| --- | --- |
| IMiHealthService | 4 subscribeTopic; 5 unsubscribeTopic; 7 controlDaily; 8 setCallback |
| IMiHealthServiceCallback | 5 DailyRemind; 7 TopicReport |

Topic 5 = sleep. States 3 SLEEP_INTO, 4 SLEEP_LEAVE, 5 SLEEP_REALIN. TopicSleep exposes state int, duration float (hours), quality int, evaluation int, without a source timestamp. The generated Java enum parser initializes state to 3 and only accepts 3/4/5. An absent or invalid enum therefore also appears as 3. Binder conversion loses this distinction. Static encoder analysis indicates the MCU can serialize an unvalidated byte; raw runtime wire bytes are not yet captured.

TopicManager caches a shared per-topic report and clients. Last unsubscribe can clear the cache. Fresh HAL delivery can still contain historical stats and can occur before subscribe returns. FusionCenter's sync getter is implemented by subscription, not a separate live getter.

Transport: CpcServiceManager.getService("mihealth.service") → IMiHealthOffload.setDataListener/sendBytes → reportBytes → Java protobuf → TopicManager → app. Google WHS uses a separate remote `health.service`.

## 4. Runtime findings

### Topic control: misleading diagnostic, not proven rejection

The offline sensor logs contain:
```text
[PbExtraMsg] process_topic_control_msg 182 0,5
[PbExtraMsg] unknown topic 5
[PbExtraMsg] topic control state 0
```
Across 20 compressed logs plus tmp.log, topic 1 had 30 subscribe / 29 unsubscribe / 0 unknown diagnostics; topic 5 had 9 / 8 / 17. **Correction of initial hypothesis:** static control flow explicitly handles topic 5 after the default diagnostic, sets or clears its subscription flag and sends a cached response. The log does not prove rejection.

### Native detector and historical statistics

The Vela AP log showed AWAKE → SLEEPING → SLEEPING_REAL → AWAKE on a captured night. MiWearScreen disabled wrist tilt at confirmed sleep and restored it at wake. The CP logged `ble_prop_change_sleep_state_cb: prop change err, ret -1` at both transitions; destination and effect are unresolved.

A daytime MCU historical-statistics recalculation immediately preceded `received TopicSleepMsg`, topic cache update, and an app state-3 callback while awake. Its duration/score matched historical data. That establishes association, not raw enum contents. The native report path copies historical statistics even during live events, so nonzero duration cannot identify stale events.

Manual DND was active before onset and remained active after wake in the recorded night. The absence of a sleep-cause DND transition is therefore confounded; do not claim native automatic DND was proven broken. Android persistent Health Services logs did not cover that overnight period.

### First natural overnight test (2026-12-14 to 15)

**Major result: both candidate transition states reached an ordinary third-party application through the existing Topic 5 subscription.** The app's persistent log contains seven new callbacks after the daytime baseline, with no intervening restart, reconnect or subscription entry recorded. Prior daytime diagnostics confirmed the foreground service and outgoing binding. This is runtime evidence of overnight callback delivery, not proof of continuous process execution or of all source-state timestamps.

The sequence below preserves event ordering and payload characteristics without publishing personal sleep times or valid sleep statistics:

| Phase | Callback sequence | Observations |
| --- | --- | --- |
| Before confirmed sleep | 3 | Ambiguous enum |
| Sleep-entry burst | 3 → 5 → 3 | All within 87 ms; 3 followed 5 by less than 1 ms |
| Wake burst | 3 → 4 → 4 | All within 511 ms; repeated 4 carried updated sleep statistics |

The interval between the 5 and first 4 is consistent with a night's sleep. The user confirmed that the observed transition times matched actual sleep/wake times. Independent MCU event timestamps were not captured for this night; repeatability remains to be established.

All transition reports before the final statistics update contain duration 0, evaluation 0 and the same impossible quality score (587801472). The final state-4 report has plausible sleep statistics. This confirms invalid statistics can accompany the otherwise meaningful candidate states; it does not by itself establish the cause (uninitialized native fields, serialization or decoding defect). A rule that rejects reports based on score or requires nonzero duration would miss both candidate transitions.

**Proposed policy:** ignore state 3 entirely, ignore the initial report after each subscription, treat subsequent 5 as candidate entry and 4 as candidate exit, make duplicate events idempotent. Do not treat 3 as wake or require a clean statistics payload. Preserve independent manual/native DND. Test missed wake, disconnect/reconnect, permission revocation, restart, manual override and stale reports before calling automation reliable. One observed night is not a measured error rate. No automation was active in this test.

### CPC config acknowledgment mismatch

A temporary high-precision setting change was restored afterward. The AP received fitness type 20 at /miwear/fitness/sleep and logged processing both changes; Android received the following bytes four times including retries:
```hex
08 06 3A 02 08 08
```
Outer protobuf ID 6 FITNESS, field 7 length 2, inner field 1 value 8. Expected CONFIG_SLEEP_SYNC_TO_MCU=20; observed CONFIG_BREATH_SYNC_TO_MCU=8. Android logged breath ACK and timed out type 20. Config handling is evidenced; exact ACK construction and durable application of all settings remain unverified. Separate from Topic 5 state ambiguity.

## 5. Firmware acquisition (reproducible, offline)

Matching full OTA, `ce2257070c7785e996dec74d1122f5537d315fc1.zip`. payload-dumper-go 2.1.0 with verification enabled; NanaZip can read AVB-wrapped ext images. Main executable package: `system/miwear/ota/mcu_bin.zip` inside system.img. Contains vela_ap.bin, vela_sensor.bin, vela_cp.bin, vela_audio.bin. The separately supplied mcu_res_ota.zip contains resource partitions, ROMFS system/app/vendor and OTA recovery image. No flashing or device root required.

Relevant Android native targets: mcumonitor (corruption/recovery, not physiological sleep), Xiaomi Health HAL, sensors.uorb.so, uORB/RPMsg kernel modules, miwearotad, CPC framework, libhealth_offload_aidl-cpp.so.

### Sensor firmware static reconstruction

Source: vela_sensor.bin SHA-256 `d3d1a4a45644129e94c6791dfa27eb14c44b1b32ce59a5a08cbfc41d5df01136`. Raw Thumb disassembly; addresses below are **file offsets**, literal pointers resolve with 0x2C000000 base. Descriptive names are working annotations, not recovered source symbols.

| Offset | Observed operation |
| --- | --- |
| 0x1033F0 | Topic-control handler |
| 0x103430–0x103436 | Default unknown-topic message |
| 0x10343A–0x103450 | Additional subscribe dispatch |
| 0x103452–0x10346C | Copy cached 16-byte report; set subscription flag object+0x350 |
| 0x103470–0x10348E | Call encoder 0x103360 |
| 0x103502–0x103514 | Clear sleep subscription flag |
| 0x1039F8 | Initialize cached state (object+0x340) to 4 |
| 0x104218–0x10422A | Recognized input states 3 and 4 write report byte |
| 0x104534–0x10453E | Alternate branch writes state only for 5 |
| 0x10422C–0x104246 | Copy cached stats and report back into cache |
| 0x10424A–0x104260 | Check subscription flag and publish |
| 0x1040AA–0x1040D4 | Historical update recomputes stats, preserves cached state |

Candidate native report layout: state at 0, duration at 4, quality at 8, evaluation at 12, 16 bytes total. Candidate protobuf descriptor at 0x2802E4; encoding notes are preliminary. Encoders at 0x103360 and 0x10370C.

**Strong hypothesis: uninitialized state byte.** Other algorithm values 0/1/2/6 are seen in real logs; the recognized-state branch may leave a temporary stack byte unwritten before copying the whole report to cache. A state-2 event was observed after real wake and before a later historical update. This may produce invalid state normalized to 3 by Java, or stale state 3. Static control-flow evidence is not runtime proof of stack corruption.

```c
// Descriptive reconstruction, not recovered source.
SleepReport report;
if (state == 3 || state == 4 || state == 5)
    report.state = state;
report.duration = cache.duration;
report.quality = cache.quality;
report.evaluation = cache.evaluation;
cache = report;
if (sleep_subscribed)
    serialize_and_send(report);
```

### AP firmware: alternate native state machine

Working annotations from subsequent static analysis of vela_ap.bin:
- 0x7BE410: algo_sleep consumer; maps 3/5/4 to internal SLEEPING/SLEEPING_REAL/AWAKE (1/2/3), ignores other values.
- 0x7BE748: state getter; 0x7C25EC event dispatcher; 0x7F89A4 apply_sleep_mode.
- 0x7C2078: system_is_in_sleep_mode; 0x5560F0 automatic_entry_sleep_mode_cb; 0x5561A0 detecting_sleep_cb; 0x7C2330/0x7C2348 automatic mode getter/setter; 0x7C20F4 transition handler.

The automatic system-mode subscriber appears to handle sleep entry 3 and exit 4. Screen suppression and system sleep mode are distinct: 19 captured system-mode diagnostics were 0, including during confirmed sleep; no automatic-entry callback log was found. Static native DND causes MANUAL/SLEEP/TIMER/NONE exist. Their exact integration with system mode and Android Zen remains open.

Identified properties: persist.sleep_mode.auto_sleep_mode_on, persist.sleep_mode.on, persist.sleep_mode.all_day_on, system.sleepmode, persist.disturb_current_cause, persist.disturb_is_in_dnd_mode. Screen attribute bit 0 (persist.screen.aod_attr, wrist_tilt_attr, touch_attr) appears to track confirmed sleep in the working screen handler. Android settings list showed no mirrors for these screen attributes. Secure mcu.system.sleepmode and mcu.persist.sleep_mode_guide were empty. The manual-disturb-state mirror exists; this is not evidence that automatic mode can be configured through Settings.

## 6. Alternative interfaces and diagnostic routes

| Route | Result |
| --- | --- |
| SleepStatusProvider | Hardcoded 888 |
| AndroidX WHS | USER_ACTIVITY_PASSIVE / USER_ACTIVITY_EXERCISE; ASLEEP_SUPPORTED=false |
| WHS OEM types | OEM_PASSIVE/EXERCISE/MEASURE defined; unknown sleep semantics |
| uORB | g_orb_sleep_state metadata in sensors.uorb.so, inferred 16-byte payload; no sleep_state node at capture; existing nodes 0660 system:system |
| MiAlgo1/MiAlgo2 | CUSTOM_SENSORS privileged permission |
| MiWearManagerService CPC | RECEIVE_CPC_CONNECT signature/privileged permission |
| CpcProperties | cpc-extension.jar on BOOTCLASSPATH; public static declarations in DEX, ordinary target-37 APK resolves class but get(String,String) fails with NoSuchMethodException; no matching hiddenapi log. JNI not reached |
| Core Service CPC mirror | CpcPropertiesManager.kt / Lc1/c; and Lc1/a;->b read/register/mirror selected properties; registry mapping incomplete |
| Force wake command | Accepted, no useful new report; not appropriate in production |
| dmesg and RPMsg | Shell denied direct kernel access; syslog driver loaded, forwarding not established |
| Android bugreport | MCU offline log collection succeeds; useful diagnostic, not production event source |

Bugreport do_mcu_log:1 produced a nested 22411_log.tar.gz in FS/data/miwear_common/app_log/mcu_log/. The MCU logs and persistent Android health/core logs enabled the above correlations. Bugreport takes a temporary wake lock. Do not automate recurring captures as the sleep input.

## 7. Next milestones

1. **First overnight test:** complete for candidate state delivery (5 and 4 observed). Correlate with actual/native sleep times and repeat across nights.
2. **Experimental automation:** prototype an opt-in state machine ignoring ambiguous 3 and initial/reconnect snapshots, preserving separate DND ownership. Test duplicates, missing wake, restart, manual override and power cost before enabling by default.
3. **Alternative input research:** keep Core Service CPC property registration mapping as a fallback if Topic 5 proves unreliable. Do not weaken hidden-API enforcement, SELinux, or firmware trust.
4. Continue static analysis of candidate sensor report initialization, descriptor/raw bytes and separate ACK construction as useful. No claim of fixed vendor firmware.

## 8. Alpha.2 implementation

The subscription-scoped state filter stores the last accepted 4/5 rather than the last raw value. Initial callbacks and reports before a successful subscription acknowledgment are ignored for actuation; all raw reports remain logged. Unknown values do not change the stored state, and duplicates do not rearm DND. The standalone JDK regression test covers the overnight 3,3,5,3,3,4,4 trace, invalid values, duplicate events and reconnect snapshots.

Automation is independently opt-in (default off) and requires Android 15+ notification policy access. It reuses the previously tested app-associated implicit Zen rule. Enabling automation clears the app's manual test rule; manual test buttons are disabled while automation is enabled. The app persists an ownership marker before requesting ON and requests OFF only for its own pending automatic rule on wake, disconnect, stop, opt-out or startup recovery. A one-shot, inexact non-wakeup elapsed-time alarm is scheduled for 12 hours as a best-effort missed-wake guard. It does not guarantee delivery during suspension, after force-stop, or after permission revocation. Failed cleanup remains marked and logged. No extra polling, sensors, wake locks or exact-alarm permission are added.

This is application-side mitigation, not a firmware repair. A first actual transition lost during subscribe, a false 4/5, or a reconnect while asleep can leave DND off; this is intentional fail-open behavior rather than asserting stale sleep. A duplicate 5 does not override a user deactivation. Safe end-to-end behavior, platform rule application, power usage and repeatability still require watch testing.

## 9. Alpha.3 reliability and power review

Static review identified an OFF failure followed by an ignored duplicate wake, stalled synchronous Binder operations, and overlapping complication rebind/refresh work. The app now tracks failed cleanup separately, permits a single immediate duplicate-wake OFF retry, schedules at most three failure-only non-wakeup retries, and offers cleanup on existing screen/app events. The ownership marker is restored if a preferences removal commit fails. ON is retried only for a known failure before submitting the platform request. A submitted ON is not reasserted from duplicates.

A subscription acknowledgment watchdog and serialized-worker idle gate prevent unbounded IPC queue growth. Binder calls themselves cannot be forcibly timed out; a genuinely stuck worker may require process restart. The complication bridge now uses per-attempt connection identity, coalesces delayed rebinds and refresh batches within five seconds for the same binding generation, but preserves the original 60-second screen-wake throttle and both target packages. The explicit WAKE_LOCK manifest permission is unchanged; permission alone is not acquisition. No new periodic tasks or wakeup alarms were added.

No measured incremental battery result yet. Test charger-disconnected intervals; native services and SysUI may account for indirect consumption. These are application-side changes, not additional firmware discoveries. Android integration tests remain pending.

## 10. Evidence and limits

Private evidence: matching OTA, watch5-mcu-main.zip, resource images, APK/framework/native extracts, and watch5-deep-diagnostics.zip (12 files, nested MCU logs). Published notes retain technical summaries and offsets, not the raw proprietary binaries or private health logs. Prior findings-v2 included original line references, detailed captures and artifact hashes; retained privately. This checkpoint carries forward verified observations and explicitly marked hypotheses; it is not a new binary-level validation pass. The diagnostic application, one overnight delivery of both candidate transition states, and manual DND behavior are demonstrated. Automatic DND, transition repeatability and incremental battery impact remain unverified.
