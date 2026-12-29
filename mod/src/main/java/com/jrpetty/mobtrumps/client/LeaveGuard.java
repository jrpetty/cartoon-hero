package com.jrpetty.mobtrumps.client;

/**
 * Escape closes a screen at once, unless walking away would cost something:
 * then the first press only warns, and the second one leaves.
 */
final class LeaveGuard {

    private static final long WINDOW_MS = 2500L;

    private long armedAt = -1;

    /** An Escape press. True when it should close the screen. */
    boolean leaves(boolean costly) {
        if (!costly || armed() || !ClientPrefs.confirmLeave()) {
            return true;
        }
        armedAt = System.currentTimeMillis();
        return false;
    }

    /** Whether the warning is up, for the screen to print. */
    boolean armed() {
        return armedAt > 0 && System.currentTimeMillis() - armedAt < WINDOW_MS;
    }
}
