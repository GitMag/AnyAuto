package com.mag.anyauto;

/** Decisions for the shared display group. A missing lock signal never authorizes blanking. */
final class SmartScreen {
    enum Policy { INDEPENDENT, LIT, DARK, SMART }

    // Only the legacy modes couple phone typing to a permanently lit panel.
    static Policy policy(boolean ownGroup, boolean keepPhoneOn, boolean keyboardHere, boolean smart) {
        if (!smart && (keepPhoneOn || !keyboardHere)) return Policy.LIT;
        if (ownGroup) return Policy.INDEPENDENT;
        return smart ? Policy.SMART : Policy.DARK;
    }

    enum Action { NONE, RELEASE, WAKE, BLANK, SHOW }
    private enum Phase { IDLE, SLEEPING, WAKING, DARK, ACCESS, STOPPED }

    private static final long LOCK_SETTLE_MS = 500;
    private static final long WAKE_SETTLE_MS = 1000;
    private static final long UNLOCK_MS = 15_000;
    private Phase phase = Phase.IDLE;
    private long deadline;
    private boolean opening;
    private int attempts;
    private int relights;

    Action step(long now, boolean locked, boolean interactive, boolean panelOff) {
        if (!locked) {
            boolean active = phase != Phase.IDLE;
            phase = Phase.IDLE;
            attempts = 0;
            relights = 0;
            opening = false;
            return active ? Action.RELEASE : Action.NONE;
        }
        if (phase == Phase.STOPPED) return Action.NONE;
        if (phase == Phase.WAKING && now < deadline) return Action.NONE;
        if (!interactive) {
            if (phase != Phase.SLEEPING) {
                // With only the panel blanked, pressing power actually puts Android to sleep.
                // Return to the lock screen and give the user time to authenticate.
                opening = phase == Phase.DARK;
                phase = Phase.SLEEPING;
                deadline = now + LOCK_SETTLE_MS;
                return Action.RELEASE;
            }
            if (now < deadline) return Action.NONE;
            if (++attempts > 3) return stop();
            phase = Phase.WAKING;
            deadline = now + WAKE_SETTLE_MS;
            return Action.WAKE;
        }
        switch (phase) {
            case SLEEPING: // The user woke the phone before we did.
                phase = Phase.IDLE;
                return Action.NONE;
            case WAKING:
                if (!opening) return blank();
                return access(now);
            case DARK:
                if (!panelOff) {
                    if (++relights > 2) return stop();
                    return access(now);
                }
                break;
            case ACCESS:
                if (now >= deadline) return blank();
                break;
            default:
                break;
        }
        return Action.NONE;
    }

    private Action access(long now) {
        phase = Phase.ACCESS;
        deadline = now + UNLOCK_MS;
        return Action.SHOW;
    }

    private Action blank() {
        phase = Phase.DARK;
        return Action.BLANK;
    }

    private Action stop() {
        phase = Phase.STOPPED;
        return Action.RELEASE;
    }
}
