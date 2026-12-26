package in.mentor.focus;

import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.ContentUris;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Process;
import android.provider.CalendarContract;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Reads screen usage and calendar events. Nothing here leaves the phone. */
final class Data {
    static final int REEL_LIMIT_MIN = 45;
    static final String[] REEL_APPS = {
            "com.instagram.android", "com.facebook.katana", "com.snapchat.android"};
    static final String YOUTUBE = "com.google.android.youtube";

    static final class Usage {
        final Map<String, Long> millis = new HashMap<>();
        String foreground;

        long minutes(String pkg) {
            Long v = millis.get(pkg);
            return v == null ? 0 : v / 60000;
        }

        long reelMinutes() {
            long sum = 0;
            for (String p : REEL_APPS) {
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

    static final class Event {
        String title;
        long begin, end;

        boolean isStudy() {
            String t = title.toLowerCase();
            return t.contains("study") || t.contains("practical") || t.contains("gate");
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
        Usage u = new Usage();
        UsageStatsManager usm = (UsageStatsManager) c.getSystemService(Context.USAGE_STATS_SERVICE);
        long now = System.currentTimeMillis();
        UsageEvents events = usm.queryEvents(startOfDay(), now);
        Map<String, Set<String>> open = new HashMap<>();
        Map<String, Long> since = new HashMap<>();
        UsageEvents.Event e = new UsageEvents.Event();
        while (events.getNextEvent(e)) {
            String pkg = e.getPackageName();
            int type = e.getEventType();
            if (type == UsageEvents.Event.ACTIVITY_RESUMED) {
                Set<String> set = open.computeIfAbsent(pkg, k -> new HashSet<>());
                if (set.isEmpty()) since.put(pkg, e.getTimeStamp());
                set.add(String.valueOf(e.getClassName()));
                u.foreground = pkg;
            } else if (type == UsageEvents.Event.ACTIVITY_PAUSED
                    || type == UsageEvents.Event.ACTIVITY_STOPPED) {
                Set<String> set = open.get(pkg);
                if (set != null && set.remove(String.valueOf(e.getClassName())) && set.isEmpty()) {
                    add(u, pkg, e.getTimeStamp() - since.remove(pkg));
                    if (pkg.equals(u.foreground)) u.foreground = null;
                }
            } else if (type == UsageEvents.Event.SCREEN_NON_INTERACTIVE
                    || type == UsageEvents.Event.DEVICE_SHUTDOWN) {
                for (Map.Entry<String, Long> s : since.entrySet()) {
                    add(u, s.getKey(), e.getTimeStamp() - s.getValue());
                }
                since.clear();
                open.clear();
                u.foreground = null;
            }
        }
        for (Map.Entry<String, Long> s : since.entrySet()) add(u, s.getKey(), now - s.getValue());
        u.millis.remove(c.getPackageName());
        return u;
    }

    private static void add(Usage u, String pkg, long ms) {
        u.millis.merge(pkg, Math.max(0, ms), Long::sum);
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
                CalendarContract.Instances.END, CalendarContract.Instances.ALL_DAY};
        try (Cursor cur = c.getContentResolver().query(b.build(), cols, null, null,
                CalendarContract.Instances.BEGIN + " ASC")) {
            while (cur != null && cur.moveToNext()) {
                if (cur.getInt(3) == 1) continue;
                Event ev = new Event();
                ev.title = cur.getString(0) == null ? "(no title)" : cur.getString(0);
                ev.begin = cur.getLong(1);
                ev.end = cur.getLong(2);
                out.add(ev);
            }
        }
        return out;
    }
}
