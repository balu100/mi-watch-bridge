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

## How it works in the integration branch

The [upstream v1.1.0 service](https://github.com/lindepuu/wearos-mi-complication-bridge/releases/tag/v1.1.0) is adapted as `ComplicationBridgeService` in the `:keepalive` process. It keeps a foreground binding to Xiaomi's watch-face provider, holds valid null bindings, and uses timed retry/backoff when binding fails. The Sleep service no longer shares this lifecycle.

No screen-on or connection-based per-source complication refresh broadcasts are sent by this fork. If the Xiaomi provider had already lost its underlying health subscription, rebinding may not make Wear OS reactivate its complications. Switch watch faces and back once to reactivate them. Sleep-only screen-on cleanup is independent of this mechanism and remains present.

See [integration notes and watch test matrix](upstream-v1.1.0-integration.md) for what changed and what is not verified on the watch.

## Supported Xiaomi Complications (35 Data Sources)

| Category | Complication Data Sources |
|---|---|
| **Activity & Vigor** | `StepComplicationDataSource`, `LatestStepsComplicationDataSource`, `StepsDistanceComplicationDataSource`, `TargetNumberStepsComplicationDataSource`, `CalorieComplicationDataSource`, `CalorieTargetComplicationDataSource`, `LatestCalorieComplicationDataSource`, `StandingComplicationDataSource`, `StandingLatestComplicationDataSource`, `StandingTargetComplicationDataSource`, `ModerateToHighIntensityComplicationDataSource`, `TargetModerateHighIntensityComplicationDataSource`, `LatestIntensityTimeComplicationDataSource` |
| **Heart Rate & SpO2** | `HeartRateComplicationDataSource`, `HeartRateRecentComplicationDataSource`, `BloodOxygenComplicationDataSource`, `RecentBloodOxygenComplicationDataSource` |
| **Sleep & Stress** | `SleepComplicationDataSource`, `SleepGoalsComplicationDataSource`, `LatestSleepComplicationDataSource`, `StressComplicationDataSource`, `StressRangeComplicationDataSource` |
| **Weather** | `WeatherComplicationService`, `WeatherConditionsComplicationService`, `AirComplicationDataSource`, `LatestAirComplicationDataSource`, `HumidityComplicationDataSource`, `UvIndexComplicationDataSource`, `WindComplicationDataSource`, `WindScaleComplicationDataSource`, `SunriseComplicationService`, `SunsetComplicationService` |
| **System & Sensors** | `BatteryComplicationDataSource`, `ElevationComplicationDataSource`, `AirPressureComplicationDataSource` |

