package com.lindepuu.mibridge.sleep;

public final class SleepReconnectBackoffTest {
    private static void expect(long expected, long actual) {
        if (actual != expected) throw new AssertionError("Expected " + expected + ", got " + actual);
    }

    public static void main(String[] args) {
        SleepReconnectBackoff backoff = new SleepReconnectBackoff();

        // A healthy first subscription still recovers quickly on its first loss.
        backoff.subscribed(0L);
        expect(5_000L, backoff.failed(3_600_000L));

        // Short successful acknowledgments are not proof that the provider is stable.
        backoff.subscribed(3_605_000L);
        expect(30_000L, backoff.failed(3_605_001L));
        backoff.subscribed(3_635_001L);
        expect(30_000L, backoff.failed(3_695_000L)); // 59,999 ms, just short of healthy
        backoff.subscribed(3_725_000L);
        expect(300_000L, backoff.failed(3_725_001L));
        expect(300_000L, backoff.failed(4_025_001L)); // retry failed before acknowledgement

        backoff.subscribed(4_325_001L);
        expect(5_000L, backoff.failed(4_385_001L)); // exactly 60,000 ms
        expect(30_000L, backoff.failed(4_390_001L));

        // Re-enable does not inherit prior failures or a stale acknowledgement time.
        backoff.subscribed(4_420_001L);
        backoff.reset();
        expect(5_000L, backoff.failed(4_420_002L));
        expect(30_000L, backoff.failed(4_425_002L));
        System.out.println("SleepReconnectBackoff: all checks passed");
    }
}
