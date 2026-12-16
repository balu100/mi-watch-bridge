# Mi Watch Bridge 0.1.0

First regular release of Mi Watch Bridge for Xiaomi Watch 5 (blenny).

## Features

- Native sleep-triggered Do Not Disturb: ON when asleep, OFF when awake.
- Independent Complication Bridge for custom Wear OS watch faces.
- Rootless, standalone, event-driven operation.
- Shorter **Auto Sleep DND** switch and clearer descriptions, with live status retained.
- Existing app-specific DND ownership and recovery logic unchanged.

## Validation

The previous alpha implementation completed four natural overnight sleep/wake cycles with matching app-rule readbacks (4/4 ON and 4/4 OFF) on global firmware OS3.0.3.70.WO61WMIXM. This release changes UI wording and documentation, not the automation logic. Full round-screen UI validation, longer-term reliability and incremental battery impact remain open. An intermittent complication refresh issue is under investigation.

## Installation

Sideload the APK with ADB. Updates require the same signing key as the installed app. The APK is debug-signed; regular release status is not a guarantee of production-grade reliability.

See the [installation guide](https://github.com/balu100/xiaomi-watch-5-sleep-dnd/blob/main/docs/installation.md) and [technical findings](https://github.com/balu100/xiaomi-watch-5-sleep-dnd/blob/main/findings.md).
