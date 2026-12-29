package in.mentor.focus;

/** Decides when the app must ask for the phone's screen lock. Plain Java. */
final class LockRule {
    /** Long enough to visit a settings page and return, short enough for a phone left on a desk. */
    static final long GRACE_MS = 30000;

    static boolean locked(boolean enabled, boolean phoneHasLock, boolean unlocked) {
        return enabled && phoneHasLock && !unlocked;
    }

    /** True when the app was left too long ago. Zero means it was not left. */
    static boolean expired(long leftAt, long now) {
        return leftAt != 0 && (now < leftAt || now - leftAt > GRACE_MS);
    }
}
