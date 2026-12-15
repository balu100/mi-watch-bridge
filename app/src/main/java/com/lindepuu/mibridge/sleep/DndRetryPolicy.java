package com.lindepuu.mibridge.sleep;

/** Failure-only, bounded non-wakeup retry policy. No periodic task. */
public final class DndRetryPolicy {
    private DndRetryPolicy() {}

    public static long alarmDelayMs(int failures) {
        switch (failures) {
            case 1: return 60_000L;
            case 2: return 300_000L;
            case 3: return 1_800_000L;
            default: return 0L;
        }
    }

    public static boolean retryDuplicateWake(int failures) {
        // Permit one immediate second OFF attempt, then rely on backoff.
        return failures == 1;
    }
}
