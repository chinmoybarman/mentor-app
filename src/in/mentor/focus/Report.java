package in.mentor.focus;

import android.accounts.Account;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.CalendarContract;
import android.provider.CalendarContract.Calendars;
import android.provider.CalendarContract.Events;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

/**
 * Saves the daily report as one private all-day event in the user's own Google Calendar,
 * where Claude's calendar connector can read it. Call off the main thread.
 */
final class Report {
    static final String TITLE = "Mentor report";
    private static final long DAY_MS = 24L * 60 * 60 * 1000;

    static final class Target {
        long id;
        String account, type;
    }

    /** Main Google calendar of each account on the phone. */
    static List<Target> targets(Context c) {
        List<Target> out = new ArrayList<>();
        try (Cursor cur = c.getContentResolver().query(Calendars.CONTENT_URI,
                new String[]{Calendars._ID, Calendars.ACCOUNT_NAME, Calendars.ACCOUNT_TYPE},
                Calendars.ACCOUNT_TYPE + "='com.google' AND " + Calendars.OWNER_ACCOUNT + "="
                        + Calendars.ACCOUNT_NAME + " AND " + Calendars.SYNC_EVENTS + "=1",
                null, Calendars.ACCOUNT_NAME)) {
            while (cur != null && cur.moveToNext()) {
                Target t = new Target();
                t.id = cur.getLong(0);
                t.account = cur.getString(1);
                t.type = cur.getString(2);
                out.add(t);
            }
        }
        return out;
    }

    /** Creates or replaces today's report, asks for a sync, and returns the event. */
    static Uri save(Context c, Target to, String text) {
        ContentResolver r = c.getContentResolver();
        long start = LocalDate.now().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
        ContentValues v = new ContentValues();
        v.put(Events.DESCRIPTION, text);
        v.put(Events.ACCESS_LEVEL, Events.ACCESS_PRIVATE);
        Uri event = find(r, to, start);
        if (event != null) {
            if (r.update(event, v, null, null) == 0) throw new IllegalStateException("Calendar refused the report");
        } else {
            v.put(Events.CALENDAR_ID, to.id);
            v.put(Events.TITLE, TITLE);
            v.put(Events.ALL_DAY, 1);
            v.put(Events.DTSTART, start);
            v.put(Events.DTEND, start + DAY_MS);
            v.put(Events.EVENT_TIMEZONE, "UTC"); // required for all-day events
            v.put(Events.AVAILABILITY, Events.AVAILABILITY_FREE);
            event = r.insert(Events.CONTENT_URI, v);
            if (event == null) throw new IllegalStateException("Calendar refused the report");
        }
        Bundle now = new Bundle();
        now.putBoolean(ContentResolver.SYNC_EXTRAS_UPLOAD, true);
        now.putBoolean(ContentResolver.SYNC_EXTRAS_EXPEDITED, true);
        ContentResolver.requestSync(new Account(to.account, to.type), CalendarContract.AUTHORITY, now);
        return event;
    }

    private static Uri find(ContentResolver r, Target to, long start) {
        try (Cursor cur = r.query(Events.CONTENT_URI, new String[]{Events._ID},
                Events.CALENDAR_ID + "=? AND " + Events.TITLE + "=? AND " + Events.DTSTART + "=? AND "
                        + Events.ORGANIZER + "=? COLLATE NOCASE AND " // never someone else's invite
                        + Events.ALL_DAY + "=1 AND " + Events.DELETED + "=0",
                new String[]{String.valueOf(to.id), TITLE, String.valueOf(start), to.account}, null)) {
            return cur != null && cur.moveToFirst()
                    ? ContentUris.withAppendedId(Events.CONTENT_URI, cur.getLong(0)) : null;
        }
    }

    /** True once Google has the event. Waits up to the given time. */
    static boolean delivered(Context c, Uri event, long waitMs) throws InterruptedException {
        long end = System.currentTimeMillis() + waitMs;
        do {
            Thread.sleep(1000);
            try (Cursor cur = c.getContentResolver().query(event,
                    new String[]{Events.DIRTY, Events._SYNC_ID}, null, null, null)) {
                if (cur != null && cur.moveToFirst() && cur.getInt(0) == 0 && cur.getString(1) != null) return true;
            }
        } while (System.currentTimeMillis() < end);
        return false;
    }
}
