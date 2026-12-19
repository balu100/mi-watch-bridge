# Ultimate Edition — integration test branch

This is a review branch, not a released APK or an on-watch validation result.
It builds on integration commit `5ed21b6` (upstream Bridge v1.1.0, `397cfc3`).
The original Sleep feature branch is in its history; the foreground-status fix
from `101d09d` was ported to the split services rather than cherry-picked.

## What stays the same

- The Sleep service stays in the app process, and the optional Bridge stays in
  the separate `:keepalive` process. Each toggle controls its own service.
- Sleep continues to use the native Xiaomi health callback, ignores the first
  possibly cached report and unknown state 3, and accepts live 5/4 transitions.
  No reliable source event timestamp is available. The old behavior on native
  health reconnect remains fail-open. Do not equate that with a phone link drop.
- Sleep only changes its own DND rule. Manual/native DND, existing timeout and
  non-wakeup retry policy, package ID and signing config are not intentionally changed.

## What is different

- Bridge uses a capped 5 s / 30 s / 5 min retry schedule on repeated failures.
  A short-lived bind does not reset that backoff. The Sleep health callback also
  retains its existing retry ladder during short-lived re-subscriptions; it
  resets after at least 60 seconds of an acknowledged subscription.
- Bridge displays **Connection held** once the Xiaomi provider binding is
  held. This does not confirm that individual complication values refreshed.
- If the Sleep service is off and its automatic OFF retries were exhausted, a
  running Bridge can pass a real screen-on signal to the Sleep process, only
  while there is a due same-boot cleanup hint. The Sleep process checks its
  authoritative DND state. There is no new polling, wake lock or wakeup alarm.
- Foreground promotion happens before starting monitoring, binding, or receivers.
  Failure shuts down the affected service without a sticky restart, and remains
  visible as a failure rather than a running state.
- Bridge config and status readers no longer remove staging files from the
  other process; the single writer publishes each complete file atomically.
- See [the integration notes](upstream-v1.1.0-integration.md) and
  [Sleep validation](../SLEEP_DND_TEST.md) for existing behavior and scope.

## Before merging or releasing

1. Build with `gradlew.bat --no-daemon :app:assembleDebug` on Windows or
   `./gradlew --no-daemon :app:assembleDebug` on Unix (project's JDK/SDK needed).
   Test the resulting APK on a
   Xiaomi Watch 5 Global. Check the same signing identity before replacing an
   installed APK; do not uninstall or reset settings for an ordinary comparison.
2. Run the four switch combinations, including repeated independent toggles,
   locked reboot/unlock, and update with a pending OFF cleanup. Verify effective
   notification vibration in addition to the owned rule's status.
3. Exercise a rejected foreground promotion, short repeated provider
   disconnects, and real native health reconnect as separate cases. Confirm
   no duplicate live binding, no unexpected rule change and backoff in the log.
4. Compare the old and new builds on the same watch with both features on,
   and then with Bridge off to isolate Sleep. Match firmware, display/AOD,
   radios, health tracking, screen time, battery range, and unplugged duration;
   leave wireless debugging off during each interval. Record battery percentage
   points per hour, app CPU/wakelocks, Xiaomi watch-face and Wear OS activity.
   Repeat matched intervals before drawing a conclusion. App UID CPU is not
   total drain; an unchanged source does not prove equal battery life.

The original logged baseline had four successful owned-rule ON/OFF readbacks
without observed reconnect, not four tests of this branch. See
[findings](../findings.md#11-overnight-automatic-dnd-validation-2026-12-16).
