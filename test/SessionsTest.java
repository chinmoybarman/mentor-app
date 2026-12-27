package in.mentor.focus;

import java.util.Map;

public class SessionsTest {
    static int failed;

    static void check(String name, Object want, Object got) {
        boolean ok = want == null ? got == null : want.equals(got);
        if (!ok) failed++;
        System.out.println((ok ? "PASS " : "FAIL ") + name + (ok ? "" : ": want " + want + ", got " + got));
    }

    static final int R = Sessions.RESUMED, P = Sessions.PAUSED, S = Sessions.STOPPED;

    public static void main(String[] args) {
        Sessions a = new Sessions();
        a.event(R, "ig", "Main", 10);
        a.event(P, "ig", "Main", 40);
        a.event(S, "ig", "Main", 41);
        a.closeAll(100);
        check("simple session", 30L, a.millis.get("ig"));

        Sessions b = new Sessions();
        b.event(R, "ig", "Main", 0);
        b.event(P, "ig", "Main", 10);
        b.event(R, "ig", "Main", 10);
        b.event(S, "ig", "Main", 11);   // late stop of the older screen
        check("late stop keeps app in front", "ig", b.foreground);
        b.closeAll(100);
        check("late stop keeps counting", 100L, b.millis.get("ig"));

        Sessions c = new Sessions();
        c.event(P, "yt", "Main", 25);   // was already open at midnight
        c.closeAll(100);
        check("session open at start of day", 25L, c.millis.get("yt"));

        Sessions d = new Sessions();
        d.event(R, "ig", "Main", 0);
        d.event(Sessions.SCREEN_OFF, "android", "", 20);
        d.closeAll(100);
        check("screen off stops the clock", 20L, d.millis.get("ig"));

        Sessions e = new Sessions();     // Android sends the pause just after the screen goes off
        for (int t = 1000; t <= 3000; t += 1000) {
            e.event(R, "ig", "Main", t);
            e.event(Sessions.SCREEN_OFF, "android", "", t + 10);
            e.event(P, "ig", "Main", t + 11);
        }
        e.closeAll(5000);
        check("pause after screen off adds nothing", 30L, e.millis.get("ig"));

        Sessions g = new Sessions();     // open at midnight, then the screen goes off before the pause
        g.event(Sessions.SCREEN_OFF, "android", "", 20);
        g.event(P, "ig", "Main", 21);
        g.closeAll(100);
        check("carried session ends at screen off", 20L, g.millis.get("ig"));

        long min = 60000, hour = 60 * min;
        check("normal day is plausible", true, Sessions.plausible(Map.of("ig", hour, "yt", 2 * hour), 10 * hour));
        check("empty day is plausible", true, Sessions.plausible(Map.of(), 0));
        check("whole period in one app is plausible", true, Sessions.plausible(Map.of("ig", hour), hour));
        check("722 hours in a day is not", false, Sessions.plausible(Map.of("ig", 722 * hour), 24 * hour));
        check("total above the period is not", false,
                Sessions.plausible(Map.of("ig", 6 * hour, "yt", 6 * hour), 10 * hour));
        check("negative time is not", false, Sessions.plausible(Map.of("ig", -1L, "yt", hour), 10 * hour));
        check("app switches just after midnight are plausible", true,
                Sessions.plausible(Map.of("ig", min, "yt", min), 2 * min - 500));

        if (failed > 0) System.exit(1);
    }
}
