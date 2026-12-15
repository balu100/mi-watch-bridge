package com.lindepuu.mibridge.sleep;

public final class DndRetryPolicyTest {
    public static void main(String[] args) {
        long[] expected = {0, 60_000, 300_000, 1_800_000, 0, 0};
        for (int i = 0; i < expected.length; i++) {
            if (DndRetryPolicy.alarmDelayMs(i) != expected[i])
                throw new AssertionError("Incorrect retry delay at " + i);
            if (DndRetryPolicy.retryDuplicateWake(i) != (i == 1))
                throw new AssertionError("Duplicate wake retry budget at " + i);
        }
        if (DndRetryPolicy.alarmDelayMs(-1) != 0)
            throw new AssertionError("Invalid failure count");
        System.out.println("DndRetryPolicy: all checks passed");
    }
}
