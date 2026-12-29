package in.mentor.focus;

import android.app.Activity;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.graphics.Paint;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/** The Track tab: pick a day, tick goals, log study, sleep and protein. */
final class TrackPage {
    private final Activity a;
    private LinearLayout box;
    private List<Data.Event> events;
    private LocalDate day = LocalDate.now();
    private Track track;
    private int ticked = -1;

    TrackPage(Activity a) {
        this.a = a;
    }

    void show(LinearLayout box, List<Data.Event> events) {
        this.box = box;
        this.events = events;
        LocalDate now = LocalDate.now();
        if (day.isAfter(now.plusDays(1)) || day.isBefore(now.minusDays(5))) day = now;
        draw();
    }

    private void draw() {
        box.removeAllViews();
        track = Track.load(a, day, events);
        strip();
        goals();
        numbers();
        ticked = -1;
    }

    private void strip() {
        LinearLayout row = Ui.row(a);
        LocalDate now = LocalDate.now();
        for (int i = -5; i <= 1; i++) {
            LocalDate d = now.plusDays(i);
            boolean on = d.equals(day);
            Track t = Track.load(a, d, events);
            LinearLayout cell = Ui.column(a);
            cell.setGravity(Gravity.CENTER);
            cell.setPadding(0, dp(10), 0, dp(10));
            cell.setBackground(Ui.ripple(a, on ? Ui.primary : Ui.card, on ? 24 : 16));
            cell.addView(centred(DateTimeFormatter.ofPattern("EEEEE", Locale.ENGLISH).format(d), 12,
                    on ? Ui.onPrimary : Ui.muted, false));
            cell.addView(centred(String.valueOf(d.getDayOfMonth()), 18, on ? Ui.onPrimary : Ui.ink, true));
            View dot = new View(a);
            boolean all = !t.goals.isEmpty() && t.done() == t.goals.size();
            int color = t.done() == 0 ? 0 : all ? (on ? Ui.onPrimary : Ui.primary) : Ui.amber;
            dot.setBackground(Ui.round(a, color, 3));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(6), dp(6));
            p.topMargin = dp(4);
            cell.addView(dot, p);
            cell.setSelected(on);
            cell.setContentDescription(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ENGLISH).format(d)
                    + ", " + t.done() + " of " + t.goals.size() + " goals done");
            Ui.tap(cell, () -> {
                day = d;
                draw();
            });
            LinearLayout.LayoutParams c = new LinearLayout.LayoutParams(0, -2, 1);
            if (i > -5) c.leftMargin = dp(4);
            row.addView(cell, c);
        }
        box.addView(row, Ui.top(a, 4));
    }

    private void goals() {
        LocalDate now = LocalDate.now();
        String name = day.equals(now) ? "Goals today" : day.equals(now.plusDays(1)) ? "Goals tomorrow"
                : "Goals on " + DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH).format(day);
        LinearLayout head = Ui.row(a);
        head.addView(Ui.label(a, name), new LinearLayout.LayoutParams(0, -2, 1));
        if (!track.goals.isEmpty()) {
            head.addView(Ui.text(a, track.done() + " of " + track.goals.size(), 14, Ui.muted, true));
        }
        box.addView(head, Ui.top(a, 24));

        LinearLayout list = Ui.column(a);
        for (int i = 0; i < track.goals.size(); i++) list.addView(goal(i));
        if (track.goals.isEmpty()) {
            TextView none = Ui.text(a, "Nothing here yet. Two clear goals beat ten vague ones.", 15, Ui.muted, false);
            none.setPadding(dp(20), dp(20), dp(20), dp(20));
            list.addView(none);
        }
        Ui.group(list);
        box.addView(list, Ui.top(a, 10));

        List<Track.Goal> left = day.equals(now)
                ? track.missingFrom(Track.load(a, day.minusDays(1), events)) : List.of();
        if (!left.isEmpty()) {
            box.addView(Ui.button(a, "Bring " + left.size() + " unfinished from yesterday", false, () -> {
                for (Track.Goal g : left) track.goals.add(new Track.Goal(g.text, false, false));
                track.save(a);
                draw();
            }), Ui.top(a, 10));
        }
        box.addView(Ui.button(a, "Add a goal", true, this::add), Ui.top(a, 10));
    }

    private View goal(int index) {
        Track.Goal g = track.goals.get(index);
        LinearLayout row = Ui.row(a);
        row.setMinimumHeight(dp(64));
        row.setPadding(dp(16), dp(8), dp(8), dp(8));
        ImageView check = Ui.icon(a, R.drawable.ic_check, g.done ? Ui.onPrimary : 0);
        check.setPadding(dp(5), dp(5), dp(5), dp(5));
        check.setBackground(g.done ? Ui.round(a, Ui.primary, 14) : Ui.outline(a, Ui.muted, 14));
        row.addView(check, new LinearLayout.LayoutParams(dp(28), dp(28)));
        if (index == ticked && g.done) {
            check.setScaleX(.3f);
            check.setScaleY(.3f);
            check.animate().scaleX(1).scaleY(1).setDuration(320).setInterpolator(Ui.SPRING).start();
        }
        TextView text = Ui.text(a, g.text, 16, g.done ? Ui.muted : Ui.ink, false);
        if (g.done) text.setPaintFlags(text.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
        text.setPadding(dp(16), 0, dp(8), 0);
        row.addView(text, new LinearLayout.LayoutParams(0, -2, 1));
        if (!g.fromCalendar) {
            ImageView remove = Ui.icon(a, R.drawable.ic_close, Ui.muted);
            remove.setPadding(dp(14), dp(14), dp(14), dp(14));
            remove.setContentDescription("Remove " + g.text);
            remove.setBackground(Ui.ripple(a, 0, 24));
            Ui.tap(remove, () -> {
                track.goals.remove(index);
                track.save(a);
                draw();
            });
            row.addView(remove, new LinearLayout.LayoutParams(dp(48), dp(48)));
        }
        row.setContentDescription(g.text + (g.done ? ", done" : ", not done"));
        Ui.tap(row, () -> {
            g.done = !g.done;
            track.save(a);
            ticked = index;
            draw();
            if (g.done && track.done() == track.goals.size()) Confetti.burst(a);
        });
        return row;
    }

    private void add() {
        EditText input = new EditText(a);
        input.setHint("One clear task");
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(120)});
        input.setTextColor(Ui.ink);
        input.setHintTextColor(Ui.muted);
        input.setBackground(Ui.round(a, Ui.high, 16));
        input.setPadding(dp(16), dp(16), dp(16), dp(16));
        Ui.sheet(a, "Add a goal", input, "Add", () -> {
            String text = input.getText().toString().trim();
            if (text.isEmpty() || track.has(text)) {
                input.setError(text.isEmpty() ? "Write the goal first" : "You already have this goal");
                return false;
            }
            track.goals.add(new Track.Goal(text, false, false));
            track.save(a);
            draw();
            return true;
        });
    }

    private void numbers() {
        if (day.isAfter(LocalDate.now())) return;
        box.addView(Ui.label(a, "Daily numbers"), Ui.top(a, 24));
        LinearLayout list = Ui.column(a);
        for (int i = 0; i < Track.KEYS.length; i++) {
            final int k = i;
            LinearLayout row = Ui.row(a);
            row.setMinimumHeight(dp(72));
            row.setPadding(dp(16), dp(10), dp(12), dp(10));
            row.addView(Ui.badge(a, Track.ICONS[i]));
            LinearLayout words = Ui.column(a);
            words.setPadding(dp(16), 0, 0, 0);
            words.addView(Ui.text(a, Track.LABELS[i], 14, Ui.muted, false));
            TextView value = Ui.text(a, Track.value(i, track.nums[i]), 18, Ui.ink, true);
            words.addView(value);
            row.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
            row.addView(step(R.drawable.ic_remove, "Less " + Track.LABELS[i], () -> change(k, -1, value)),
                    new LinearLayout.LayoutParams(dp(48), dp(48)));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(48), dp(48));
            p.leftMargin = dp(8);
            row.addView(step(R.drawable.ic_add, "More " + Track.LABELS[i], () -> change(k, 1, value)), p);
            list.addView(row);
        }
        Ui.group(list);
        box.addView(list, Ui.top(a, 10));
    }

    private void change(int k, int direction, TextView value) {
        float now = Math.max(0, track.nums[k]) + direction * Track.STEPS[k];
        track.nums[k] = now < 0 ? -1 : Math.min(Track.MAX[k], now); // below zero clears the entry
        track.save(a);
        value.setText(Track.value(k, track.nums[k]));
    }

    private View step(int icon, String say, Runnable action) {
        ImageView v = Ui.icon(a, icon, Ui.onTonal);
        v.setPadding(dp(12), dp(12), dp(12), dp(12));
        v.setBackground(Ui.ripple(a, Ui.tonal, 24));
        v.setContentDescription(say);
        Ui.tap(v, action);
        return v;
    }

    private TextView centred(String s, int sp, int color, boolean bold) {
        TextView t = Ui.text(a, s, sp, color, bold);
        t.setGravity(Gravity.CENTER);
        return t;
    }

    private int dp(int v) {
        return Ui.dp(a, v);
    }
}
