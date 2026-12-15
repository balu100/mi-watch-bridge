package com.lindepuu.mibridge.sleep;

/** Main-thread, subscription-scoped filter. Zero means no accepted transition. */
public final class SleepStateFilter {
    private int state;

    public int accept(int raw, boolean initial) {
        if (initial || (raw != 4 && raw != 5) || raw == state) return 0;
        state = raw;
        return state;
    }

    public int getState() { return state; }
    public void reset() { state = 0; }
}
