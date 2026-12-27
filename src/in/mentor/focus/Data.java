package in.mentor.focus;

import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ResolveInfo;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Process;
import android.provider.CalendarContract;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Reads screen usage and calendar events. Nothing here leaves the phone. */
final class Data {
    static final int DEFAULT_LIMIT_MIN = 45;

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("settings", Context.MODE_PRIVATE);
    }

    static int limit(Context c) {
        return prefs(c).getInt("limit", DEFAULT_LIMIT_MIN);
    }
    static final String[] REEL_APPS = {
            "com.instagram.android", "com.facebook.katana", "com.snapchat.android"};
    static final String YOUTUBE = "com.google.android.youtube";

    /** The apps that count as reels: the user's own choice, or the defaults above. */
    static Set<String> reelApps(Context c) {
        Set<String> saved = prefs(c).getStringSet("reels", null);
        return saved == null ? new HashSet<>(Arrays.asList(REEL_APPS)) : new HashSet<>(saved);
    }

    static void setReelApps(Context c, Set<String> apps) {
        prefs(c).edit().putStringSet("reels", new HashSet<>(apps)).apply();
    }

    static final class Usage {
        final Map<String, Long> millis = new HashMap<>();
        Set<String> reels = new HashSet<>(Arrays.asList(REEL_APPS));
        String foreground;
        /** False when the counting broke. The figures must then not be shown or reported. */
        boolean plausible = true;

        long minutes(String pkg) {
            Long v = millis.get(pkg);
            return v == null ? 0 : v / 60000;
        }

        long reelMinutes() {
            long sum = 0;
            for (String p : reels) {
                Long v = millis.get(p);
                if (v != null) sum += v;
            }
            return sum / 60000;
        }

        long totalMinutes() {
            long sum = 0;
            for (long v : millis.values()) sum += v;
            return sum / 60000;
        }
    }

    static final class Day {
        final long start;
        final Usage usage;

        Day(long start, Usage usage) {
            this.start = start;
            this.usage = usage;
        }

        /** Android forgets old events, so an empty day means no record, not zero use. */
        boolean hasData() {
            return usage.plausible && usage.totalMinutes() > 0;
        }
    }

    /** Days in a row under the reel limit, counting back from today. A day with no record ends the run. */
    static int streak(Day[] week, int limit) {
        int n = 0;
        for (int i = 0; i < week.length; i++) {
            Day d = week[i];
            if (i == 0 && !d.hasData()) continue; // nothing used yet today
            if (!d.hasData() || d.usage.reelMinutes() >= limit) break;
            n++;
        }
        return n;
    }

    /** The last seven days, newest first. Slow: call off the main thread. */
    static Day[] week(Context c) {
        Day[] out = new Day[7];
        Calendar day = Calendar.getInstance();
        long end = day.getTimeInMillis();
        day.setTimeInMillis(startOfDay());
        for (int i = 0; i < out.length; i++) {
            long start = day.getTimeInMillis();
            out[i] = new Day(start, usage(c, start, end));
            end = start;
            day.add(Calendar.DAY_OF_MONTH, -1);
        }
        return out;
    }

    static final class Event {
        String title;
        long id, begin, end;

        boolean isStudy() {
            return StudyTitle.matches(title);
        }
    }

    static boolean hasUsageAccess(Context c) {
        AppOpsManager ops = (AppOpsManager) c.getSystemService(Context.APP_OPS_SERVICE);
        int mode = ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(), c.getPackageName());
        return mode == AppOpsManager.MODE_ALLOWED;
    }

    static long startOfDay() {
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        return cal.getTimeInMillis();
    }

    /** Foreground time per app since midnight, built from usage events. */
    static Usage usageToday(Context c) {
        return usage(c, startOfDay(), System.currentTimeMillis());
    }

    static Usage usage(Context c, long from, long to) {
        UsageStatsManager usm = (UsageStatsManager) c.getSystemService(Context.USAGE_STATS_SERVICE);
        UsageEvents events = usm.queryEvents(from - Sessions.LEAD_MS, to);
        Sessions s = new Sessions(from);
        UsageEvents.Event e = new UsageEvents.Event();
        while (events.getNextEvent(e)) {
            int type;
            switch (e.getEventType()) {
                case UsageEvents.Event.ACTIVITY_RESUMED: type = Sessions.RESUMED; break;
                case UsageEvents.Event.ACTIVITY_PAUSED: type = Sessions.PAUSED; break;
                case UsageEvents.Event.SCREEN_NON_INTERACTIVE:
                case UsageEvents.Event.DEVICE_SHUTDOWN: type = Sessions.SCREEN_OFF; break;
                default: continue;
            }
            s.event(type, e.getPackageName(), String.valueOf(e.getClassName()), e.getTimeStamp());
        }
        s.closeAll(to);
        Usage u = new Usage();
        u.reels = reelApps(c);
        u.millis.putAll(s.millis);
        u.foreground = s.foreground;
        u.millis.remove(c.getPackageName());
        u.millis.remove(homeApp(c));
        u.plausible = Sessions.plausible(u.millis, to - from);
        return u;
    }

    private static String homeApp(Context c) {
        ResolveInfo r = c.getPackageManager().resolveActivity(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0);
        return r == null ? "" : r.activityInfo.packageName;
    }

    static String appName(Context c, String pkg) {
        try {
            PackageManager pm = c.getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (PackageManager.NameNotFoundException ex) {
            return pkg;
        }
    }

    static List<Event> eventsToday(Context c) {
        List<Event> out = new ArrayList<>();
        if (c.checkSelfPermission(android.Manifest.permission.READ_CALENDAR)
                != PackageManager.PERMISSION_GRANTED) return out;
        long start = startOfDay();
        Uri.Builder b = CalendarContract.Instances.CONTENT_URI.buildUpon();
        ContentUris.appendId(b, start);
        ContentUris.appendId(b, start + 24L * 60 * 60 * 1000 - 1);
        String[] cols = {CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.END, CalendarContract.Instances.ALL_DAY,
                CalendarContract.Instances.EVENT_ID};
        try (Cursor cur = c.getContentResolver().query(b.build(), cols, null, null,
                CalendarContract.Instances.BEGIN + " ASC")) {
            while (cur != null && cur.moveToNext()) {
                if (cur.getInt(3) == 1) continue;
                Event ev = new Event();
                ev.title = cur.getString(0) == null ? "(no title)" : cur.getString(0);
                ev.begin = cur.getLong(1);
                ev.end = cur.getLong(2);
                ev.id = cur.getLong(4);
                out.add(ev);
            }
        }
        return out;
    }
}
