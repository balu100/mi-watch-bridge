# Mi Watch Bridge 0.1.0-alpha.1

First experimental combined-project preview for Xiaomi Watch 5 (blenny). The original complication bridge remains intact; this version adds opt-in native sleep diagnostics and manual DND test controls.

**Automatic sleep-triggered DND is not implemented/enabled.** Do not rely on this preview for automatic notification silencing.

Tested diagnostic baseline: global OS3.0.3.70.WO61WMIXM / Android 16. The repackaged build requires its own regression test. See [findings.md](https://github.com/balu100/wearos-mi-complication-bridge/blob/main/findings.md) and [SLEEP_DND_TEST.md](https://github.com/balu100/wearos-mi-complication-bridge/blob/main/SLEEP_DND_TEST.md).

APK: debug-signed diagnostic preview, package com.lindepuu.mibridge.sleepdnd. CI debug signing keys may differ from existing local builds; an incompatible signature prevents in-place upgrade. Build locally with the same keystore to preserve data. Do not uninstall an active diagnostic test. No proprietary firmware or private bugreports are distributed.
