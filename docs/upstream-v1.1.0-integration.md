# Upstream Bridge v1.1.0 integration review

Upstream: [lindepuu v1.1.0, `397cfc3`](https://github.com/lindepuu/wearos-mi-complication-bridge/tree/397cfc362f6d0b35d670520c720d8bfa8bd5e9fb); fork base: [`28ec3e7`](https://github.com/balu100/xiaomi-watch-5-sleep-dnd/tree/28ec3e752971d02a03c5778246d56e830fae8deb). This is an experimental review branch, not a released or watch-validated APK.

- The original `KeepAliveService` component, app process, package ID, device-protected Sleep preferences, DND rule, health subscription/filter, permission, and expiry receiver remain. It now runs only for Sleep automation/diagnostics or while bounded OFF cleanup is in progress. If cleanup reaches the existing retry limit with Sleep disabled, the Sleep service stops. While Bridge is enabled, a real screen-on forwards a recovery signal only when the app-private cleanup deadline is due and still belongs to the current boot. The default process rechecks the pending ownership and backoff before requesting OFF; Bridge cannot set DND. Opening the app, boot and manual recovery remain available even with Bridge off. No retry alarm or periodic task was added.
- The adapted upstream `ComplicationBridgeService` alone runs in `:keepalive`. It keeps the watch-face binding, no per-source refresh broadcasts, 60s timeout, new intent URIs on retries, and 5s/30s/5min backoff for binding failures and provider exits. Short successful binds retain the failure count; a connection that lasts at least 60 seconds restores the first-failure delay. Each binding has its own callback identity. It has a distinct notification ID and channel from Sleep. A remote-process failure or Bridge toggle must not run or stop Sleep.
- Upgrade reads the existing `bridge_enabled` from the original device-protected preferences until a Bridge toggle saves to the upstream config file. The default stays on for fresh installs. Sleep settings are never migrated to the Bridge files. Upgrading an APK requires the same signing key as before; no package ID or permission change is required.
- The prior foreground status fix (`101d09d`) is ported for both services. Failed promotion cannot surface as running, and the persisted Bridge state is scoped to the process PID; the original Sleep lifecycle flag still gates recovery independently of presentation. A healthy binding is not proof of working complication delivery.

## Acceptance checks (not executed on a watch for this integration)

Use the Xiaomi Watch 5 Global, record exact firmware/APK and start from the checked fork baseline. Record both process names, foreground states and whether the app-only rule and effective notification behavior match expectations.

| Case | Expected |
| --- | --- |
| Upgrade with Bridge disabled, Sleep and diagnostics off | Neither service starts after app launch or reboot; Bridge stays disabled. |
| Bridge only (including upgrade with it enabled) | Only Bridge service is foreground in `:keepalive`; no Sleep subscription or app DND changes. |
| Sleep only | Only the default-process service is foreground; native `5 → 4` changes the app's rule as before; test actual notification vibration too. |
| Both on and active Sleep DND; toggle Bridge off/on | Same Sleep subscription and owned rule through the Bridge toggle; live `4` still releases it. No notification collision. |
| Both on; toggle Sleep off/on | Bridge binding and notification remain; own Sleep rule is released, native/manual DND stays intact; Sleep diagnostics off unless explicitly reenabled. |
| Force Sleep rule OFF readback failure with Sleep disabled | No monitoring or extra alarms. After the budget, with Bridge on and retry due, waking the screen forwards recovery without an ongoing Sleep service. With Bridge off, app-resume/manual/boot recovery remains available. |
| Boot locked, unlock, then update | Each enabled service restarts independently; verify device-protected state and old Sleep ownership recovery; repeat with all four switch configurations. |
| Inject foreground promotion failure independently (test build) | Only the corresponding service reports promotion failure; neither lifecycle nor the other service's display is inferred from that failure. Reattempt success restores the display. |
| Repeated provider exits | Brief connect/disconnect cycles escalate to 5s/30s/5min rather than rapid rebind; a stable connection restores initial delay. Sleep does not rebind merely because Bridge does. |
| Warm and cold Bridge/WFF | Already-healthy values continue; if stale after Xiaomi provider exit, changing watch face and back reactivates the subscription. Confirm no refresh broadcast batches. |
| Power test | Matched idle/screen-off nights with neither, Sleep only, Bridge only and both. Compare percentage-points/hour and Xiaomi/System activity, not only app-UID battery attribution. |

Static boundary check: `python3 tests/verify_sleep_bridge_integration.py`. For the host reconnect and screen-deadline policy test, compile `tests/BridgeRecoveryPolicyTest.kt` with `BridgeReconnectBackoff.kt` and `PostBudgetCleanupDeadline.kt` using Kotlin/JVM and run the resulting JAR. These do not execute Android lifecycle, Binder or Zen APIs. Before release also build the APK normally and repeat the existing Sleep checks in [SLEEP_DND_TEST.md](../SLEEP_DND_TEST.md).
