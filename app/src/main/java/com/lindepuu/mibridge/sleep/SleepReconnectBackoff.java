package com.lindepuu.mibridge.sleep;

/** Main-thread retry policy. Repeated short-lived subscriptions count as failures. */
final class SleepReconnectBackoff {
    private static final long HEALTHY_SUBSCRIPTION_MS = 60_000L;
    private static final long NO_SUBSCRIPTION = -1L;
    private long subscribedAtMs = NO_SUBSCRIPTION;
    private int failures;

    void reset() {
        failures = 0;
        subscribedAtMs = NO_SUBSCRIPTION;
    }

    void subscribed(long elapsedMs) {
        subscribedAtMs = elapsedMs;
    }

    long failed(long elapsedMs) {
        if (subscribedAtMs != NO_SUBSCRIPTION &&
                elapsedMs - subscribedAtMs >= HEALTHY_SUBSCRIPTION_MS) {
            failures = 0;
        }
        subscribedAtMs = NO_SUBSCRIPTION;
        failures = Math.min(failures + 1, 4);
        return failures == 1 ? 5_000L : failures <= 3 ? 30_000L : 300_000L;
    }
}
