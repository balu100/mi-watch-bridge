# Original complication bridge — technical background

Original implementation and investigation: [lindepuu/wearos-mi-complication-bridge](https://github.com/lindepuu/wearos-mi-complication-bridge).

The following describes the upstream design; regression testing of the combined preview is ongoing.

## Why Xiaomi Complications Break (Root Cause)

Xiaomi's `MiWatchFace` app (`com.xiaomi.miwear.watchface`) breaks on third-party
Watch Face Format (WFF) watch faces because its engineers built the complication
providers under the assumption that `MiWatchFace` would always be the active
wallpaper host. When a custom WFF face is active, three architectural flaws in
Xiaomi's app cause the update pipeline to collapse:

1. **Zero-Second Poll Period (`UPDATE_PERIOD_SECONDS = 0`):** In `MiWatchFace`'s
   `AndroidManifest.xml`, every complication service (`StepComplicationDataSource`,
   `HeartRateComplicationDataSource`, `CalorieComplicationDataSource`,
   `WeatherComplicationService`, etc.) is hardcoded with
   `android.support.wearable.complications.UPDATE_PERIOD_SECONDS = "0"`. This
   instructs Wear OS (`com.google.wear.services`) to **never** poll or refresh
   these complications on a timer. Wear OS binds to the service once when the
   watch face loads, reads the initial cached value, and immediately unbinds —
   waiting passively for Xiaomi's app to push updates via `requestUpdateAll()`
   (implemented in Xiaomi's `pl.smali`).
2. **Unprotected Background Push Pipeline (`ft0` / `MiHealthServiceManager`):**
   Instead of subscribing to standard Wear OS Health Services, Xiaomi's
   complication base class (`ka.smali`) registers listeners with an internal
   data-provider manager (`rr.smali` / `de0.smali`). That manager uses
   `ft0.smali` (`MiHealthServiceManager`) to bind to a private Xiaomi service
   (`com.xiaomi.miwear.healthservices/.MiHealthService` with action
   `BIND_MI_HEALTH_SERVICE`), which pushes sensor and health updates every ~5
   seconds via `topicReportCallback`. When a built-in Xiaomi watch face is
   active, `MiWatchFace` hosts the active `WallpaperService`, giving the process
   foreground/perceptible priority (`SVC`) so `ft0` stays connected. When you
   switch to a custom WFF watch face, rendering moves to Google's
   `com.google.wear.watchface.runtime`, leaving `MiWatchFace` with **zero
   foreground components and zero bound services**.
3. **No Recovery from Android's Cached-App Freezer (`am_freeze`):**
   - When a WFF watch face is active and `MiWatchFace` has no bound clients,
     Android's activity manager demotes `com.xiaomi.miwear.watchface` to standby
     bucket `5` (`RESTRICTED`) and suspends the entire process in the
     **Cached-App Freezer (`am_freeze`)** within minutes.
   - Once frozen, `MiWatchFace` can no longer receive the 5-second
     `topicReportCallback` binder transactions from `MiHealthService`, and its 3
     client `ConnectionRecord`s in `MiHealthService` are dropped.
   - Because `ft0` (`MiHealthServiceManager`) only initializes its subscription
     when `ka.onComplicationActivated()` is called by Wear OS (when a watch face
     is first selected or edited), even if `MiWatchFace` briefly unfreezes
     later, its `MiHealthService` subscription is already gone and nothing inside
     Xiaomi's code re-subscribes.
   - As a result, `pl.requestUpdateAll()` is never called again, and the WFF
     runtime (`com.google.wear.watchface.runtime`) displays the last cached
     number forever.

## How it works

One foreground service (`KeepAliveService`) holds a persistent `bindService()`
connection (`BIND_AUTO_CREATE | BIND_IMPORTANT`) to Xiaomi's `TransmitRXService`
in `com.xiaomi.miwear.watchface`:

- Our process is foreground → we are never frozen by Android.
- Android's cached-app freezer will not freeze a process that another,
  non-frozen process holds a binding to → the Xiaomi watch-face process stays
  runnable, keeps its MiHealthService subscription, and the ~5-second topic
  pushes keep refreshing the complications.
- If the binding dies (`onBindingDied` / `onServiceDisconnected`), the service
  re-binds automatically with a backoff (`5s` → `30s` → `5m`). Re-binding also
  re-creates the Xiaomi process if it was killed.
- If `onNullBinding` fires (Xiaomi's `onBind()` returns null for unrecognized
  actions), the connection is **held**, not dropped — a registered
  ServiceConnection still pins the provider out of the freezer.
- Every (re)connect and every screen wake (throttled to once a minute)
  automatically broadcasts `ACTION_REQUEST_UPDATE_ALL` to SysUI
  (`com.google.wear.services` and `com.google.android.wearable.app`) across all
  35 Xiaomi complication data sources — the recovery path for a watch that was
  already in the broken state before the app was installed.
- All persisted state lives in **device-protected storage** (the service is
  `directBootAware` and starts at `LOCKED_BOOT_COMPLETED`, before the user
  unlocks the watch — credential-encrypted prefs would crash it there).
- The service restarts at boot (`LOCKED_BOOT_COMPLETED` / `BOOT_COMPLETED`)
  and after app updates (`MY_PACKAGE_REPLACED`).

The **Unfreeze** button forces a clean re-bind (dropping any stale connection
first) and re-requests a SysUI refresh — but you normally never need it:
refreshes also happen automatically on every connect and screen wake.

## Supported Xiaomi Complications (35 Data Sources)

| Category | Complication Data Sources |
|---|---|
| **Activity & Vigor** | `StepComplicationDataSource`, `LatestStepsComplicationDataSource`, `StepsDistanceComplicationDataSource`, `TargetNumberStepsComplicationDataSource`, `CalorieComplicationDataSource`, `CalorieTargetComplicationDataSource`, `LatestCalorieComplicationDataSource`, `StandingComplicationDataSource`, `StandingLatestComplicationDataSource`, `StandingTargetComplicationDataSource`, `ModerateToHighIntensityComplicationDataSource`, `TargetModerateHighIntensityComplicationDataSource`, `LatestIntensityTimeComplicationDataSource` |
| **Heart Rate & SpO2** | `HeartRateComplicationDataSource`, `HeartRateRecentComplicationDataSource`, `BloodOxygenComplicationDataSource`, `RecentBloodOxygenComplicationDataSource` |
| **Sleep & Stress** | `SleepComplicationDataSource`, `SleepGoalsComplicationDataSource`, `LatestSleepComplicationDataSource`, `StressComplicationDataSource`, `StressRangeComplicationDataSource` |
| **Weather** | `WeatherComplicationService`, `WeatherConditionsComplicationService`, `AirComplicationDataSource`, `LatestAirComplicationDataSource`, `HumidityComplicationDataSource`, `UvIndexComplicationDataSource`, `WindComplicationDataSource`, `WindScaleComplicationDataSource`, `SunriseComplicationService`, `SunsetComplicationService` |
| **System & Sensors** | `BatteryComplicationDataSource`, `ElevationComplicationDataSource`, `AirPressureComplicationDataSource` |

