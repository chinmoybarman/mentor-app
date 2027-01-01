package in.mentor.focus;

/** Decides when to warn that the reel limit is close. Plain Java. */
final class LimitRule {
    /** Once a day, from three quarters of the limit. The limit itself has its own, repeating warning. */
    static boolean warnEarly(long reels, int limit, boolean plausible, String warnedDay, String today) {
        return plausible && Vibe.verdict(reels, limit).equals(Vibe.CLOSE) && !today.equals(warnedDay);
    }
}
