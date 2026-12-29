package in.mentor.focus;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Daily goals and numbers, kept on this phone. */
final class Track {
    static final String[] KEYS = {"study", "sleep", "protein"};
    static final String[] LABELS = {"Study", "Sleep", "Protein"};
    static final String[] UNITS = {"h", "h", "g"};
    static final float[] STEPS = {.5f, .5f, 10}, MAX = {16, 14, 300};
    static final int[] ICONS = {R.drawable.ic_school, R.drawable.ic_moon, R.drawable.ic_food};

    static final class Goal {
        final String text;
        boolean done;
        final boolean fromCalendar;

        Goal(String text, boolean done, boolean fromCalendar) {
            this.text = text;
            this.done = done;
            this.fromCalendar = fromCalendar;
        }
    }

    final List<Goal> goals = new ArrayList<>();
    /** One value per KEYS entry; -1 means not logged. */
    final float[] nums = {-1, -1, -1};
    private final LocalDate date;

    private Track(LocalDate date) {
        this.date = date;
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("track", Context.MODE_PRIVATE);
    }

    /** Saved goals for the day, plus any study blocks in today's calendar. */
    static Track load(Context c, LocalDate date, List<Data.Event> events) {
        Track t = new Track(date);
        String saved = prefs(c).getString(date.toString(), "");
        if (!saved.isEmpty()) {
            try {
                JSONObject o = new JSONObject(saved);
                JSONArray g = o.getJSONArray("goals");
                for (int i = 0; i < g.length(); i++) {
                    JSONObject x = g.getJSONObject(i);
                    t.goals.add(new Goal(x.getString("text"), x.getBoolean("done"), x.optBoolean("calendar")));
                }
                for (int i = 0; i < KEYS.length; i++) t.nums[i] = (float) o.optDouble(KEYS[i], -1);
            } catch (JSONException e) {
                Log.w("Mentor", "Unreadable day " + date); // the error text would hold the goals
            }
        }
        if (date.equals(LocalDate.now())) {
            DateTimeFormatter time = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH);
            for (Data.Event e : events) {
                if (!e.isStudy()) continue;
                String text = time.format(Instant.ofEpochMilli(e.begin).atZone(ZoneId.systemDefault()))
                        + "  " + e.title;
                if (!t.has(text)) t.goals.add(new Goal(text, false, true));
            }
        }
        return t;
    }

    void save(Context c) {
        try {
            JSONArray g = new JSONArray();
            for (Goal x : goals) {
                // Unticked calendar goals come from the calendar again, so a moved block leaves no copy.
                if (x.fromCalendar && !x.done) continue;
                g.put(new JSONObject().put("text", x.text).put("done", x.done).put("calendar", x.fromCalendar));
            }
            JSONObject o = new JSONObject().put("goals", g);
            for (int i = 0; i < KEYS.length; i++) if (nums[i] >= 0) o.put(KEYS[i], nums[i]);
            prefs(c).edit().putString(date.toString(), o.toString()).apply();
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    boolean has(String text) {
        for (Goal g : goals) if (g.text.equalsIgnoreCase(text)) return true;
        return false;
    }

    int done() {
        int n = 0;
        for (Goal g : goals) if (g.done) n++;
        return n;
    }

    /** Own unfinished goals from another day that are not already here. */
    List<Goal> missingFrom(Track other) {
        List<Goal> out = new ArrayList<>();
        for (Goal g : other.goals) if (!g.done && !g.fromCalendar && !has(g.text)) out.add(g);
        return out;
    }

    static String value(int i, float v) {
        if (v < 0) return "Not logged";
        return (v == Math.rint(v) ? String.valueOf((int) v) : String.valueOf(v)) + " " + UNITS[i];
    }
}
