# SleepDND diagnostic integration

This branch is the read-only first phase. It does not activate or deactivate Do Not Disturb.
The existing foreground service runs if either Complication Bridge or Sleep monitor is enabled.
Sleep monitoring is opt-in; the existing complication toggle retains its default.

## Build and test

On Windows, with JDK/Android SDK configured for the existing Gradle project:

    .\gradlew.bat :app:assembleDebug
    adb -s <watch-serial> install -r app\build\outputs\apk\debug\app-debug.apk
    adb -s <watch-serial> shell am start -n com.lindepuu.mibridge.sleepdnd/com.lindepuu.mibridge.presentation.MainActivity

The debug variant uses application ID `com.lindepuu.mibridge.sleepdnd` to avoid overwriting the upstream signed APK.
Disable the upstream bridge (using its toggle) before testing the combined app, and stop the standalone probe.
Grant notifications if desired. Enable **Sleep monitor (test)** in the new app. Return to the watch face.

    adb -s <watch-serial> logcat -d -s SleepDND:I
    adb -s <watch-serial> shell dumpsys activity services com.lindepuu.mibridge.sleepdnd
    adb -s <watch-serial> shell run-as com.lindepuu.mibridge.sleepdnd cat /data/user_de/0/com.lindepuu.mibridge.sleepdnd/no_backup/sleep-events.log

The log uses UTC timestamps and contains only raw sleep-state values and connection diagnostics.
If rotated, the preceding file is sleep-events.previous.log in the same directory.
The initial callback after every subscription may be cached; subsequent events are not assumed fresh without testing.
No permanent wake lock or additional sensor polling is used. Wireless debugging can be turned off overnight.

Check that the service remains foreground with either feature enabled, that the complication bridge still works,
and that disabling sleep monitoring unsubscribes topic 5 without interrupting the bridge.
After collecting real sleep/wake transitions, DND behavior can be implemented and validated separately.

Rollback: disable the test app's toggles or uninstall only com.lindepuu.mibridge.sleepdnd, then re-enable the upstream bridge.
The release application ID remains unchanged.
