package in.mentor.focus;

/** The app's voice. Playful, but a limit must still read as a limit. Plain Java. */
final class Vibe {
    static final String GOOD = "You're locked in \uD83D\uDD25";
    static final String CLOSE = "Careful, almost at your limit \uD83D\uDC40";
    static final String OVER = "Cooked \uD83D\uDC80 Limit hit. Put it down.";

    static String verdict(long reels, int limit) {
        return reels >= limit ? OVER : reels >= limit * .75f ? CLOSE : GOOD;
    }

    static String greeting(int hour) {
        return hour < 5 ? "Go to bed fr \uD83D\uDE34" : hour < 12 ? "Morning, main character"
                : hour < 17 ? "Time to lock in" : "Evening check-in";
    }

    /** The guard's warning. A count that cannot be true gives no figure. */
    static String limitHit(long reels, boolean plausible) {
        return (plausible ? reels + " minutes today. " : "") + "Your GATE date does not move.";
    }
}
