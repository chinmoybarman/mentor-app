package in.mentor.focus;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Turns a time-ordered stream of usage events into foreground time per app. Plain Java. */
final class Sessions {
    static final int RESUMED = 0, PAUSED = 1, STOPPED = 2, SCREEN_OFF = 3;
    private static final long SLACK_MS = 60000; // apps can overlap for a moment while switching
    /** How far before the period to read, to learn which app was already open when it began. */
    static final long LEAD_MS = 3 * 60 * 60 * 1000;
    private final long start;

    final Map<String, Long> millis = new HashMap<>();
    String foreground;

    // Until the first resume, one app may still be on screen from before the events began.
    private boolean mayBeCarried = true;
    private long screenOffAt = Long.MAX_VALUE;

    private final Map<String, Set<String>> open = new HashMap<>();
    private final Map<String, Long> since = new HashMap<>();

    Sessions() {
        this(0);
    }

    Sessions(long start) {
        this.start = start;
    }

    /** Events from before the start only show what was open: none of that time is counted. */
    void event(int type, String pkg, String cls, long at) {
        long time = Math.max(at, start);
        if (type == RESUMED) {
            mayBeCarried = false;
            Set<String> set = open.computeIfAbsent(pkg, k -> new HashSet<>());
            if (set.isEmpty()) since.put(pkg, time);
            set.add(cls);
            foreground = pkg;
        } else if (type == PAUSED) {
            // STOPPED is ignored: it can arrive late, after the same screen has resumed again.
            Set<String> set = open.get(pkg);
            if (set == null) {
                // A pause without a resume. Later ones only trail a screen-off that already closed the app.
                if (mayBeCarried) add(pkg, Math.min(time, screenOffAt) - start);
                mayBeCarried = false;
            } else if (set.remove(cls) && set.isEmpty()) {
                add(pkg, time - since.remove(pkg));
                if (pkg.equals(foreground)) foreground = null;
            }
        } else if (type == SCREEN_OFF) {
            closeAll(time);
            screenOffAt = Math.min(screenOffAt, time);
            open.clear();
            foreground = null;
        }
    }

    /** Counts whatever is still on screen up to the given time. */
    void closeAll(long time) {
        for (Map.Entry<String, Long> s : since.entrySet()) add(s.getKey(), time - s.getValue());
        since.clear();
    }

    /** False when the figures cannot be true: negative time, or more time than has passed. */
    static boolean plausible(Map<String, Long> millis, long elapsed) {
        long sum = 0;
        for (long ms : millis.values()) {
            if (ms < 0) return false;
            sum += ms;
        }
        return sum <= elapsed + SLACK_MS;
    }

    private void add(String pkg, long ms) {
        millis.merge(pkg, Math.max(0, ms), Long::sum);
    }
}
