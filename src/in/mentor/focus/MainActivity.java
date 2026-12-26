package in.mentor.focus;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.IOException;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends Activity {
    private static final String[] TABS = {"Today", "History", "Settings"};

    private final Handler handler = new Handler(Looper.getMainLooper());
    private ScrollView scroll;
    private LinearLayout root, nav;
    private int tab;
    private long latest;
    private String updateNote = "";
    private boolean updating;
    private final String[] dayNames = new String[7];
    private final long[] dayReels = new long[7];
    private final long[] dayTotal = new long[7];

    private final Runnable refresh = new Runnable() {
        @Override
        public void run() {
            render();
            handler.postDelayed(this, 5000);
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.CARD);
        if (state != null) tab = state.getInt("tab");

        LinearLayout frame = new LinearLayout(this);
        frame.setOrientation(LinearLayout.VERTICAL);
        frame.setBackgroundColor(Ui.BG);
        scroll = new ScrollView(this);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(18), dp(18), dp(24));
        scroll.addView(root);
        frame.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        nav = new LinearLayout(this);
        nav.setBackgroundColor(Ui.CARD);
        nav.setPadding(dp(10), dp(8), dp(10), dp(8));
        frame.addView(nav);
        setContentView(frame);

        List<String> ask = new ArrayList<>();
        if (!granted(Manifest.permission.READ_CALENDAR)) ask.add(Manifest.permission.READ_CALENDAR);
        if (Build.VERSION.SDK_INT >= 33 && !granted(Manifest.permission.POST_NOTIFICATIONS)) {
            ask.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (!ask.isEmpty()) requestPermissions(ask.toArray(new String[0]), 1);
        checkForUpdate();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("tab", tab);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (Data.hasUsageAccess(this)) loadHistory();
        handler.post(refresh);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(refresh);
        super.onPause();
    }

    // ---- screens ----

    private void render() {
        root.removeAllViews();
        renderNav();
        header();
        if (!Data.hasUsageAccess(this)) {
            LinearLayout c = card("One permission needed");
            c.addView(text("Allow usage access so the app can measure your screen time.", 15, Ui.INK));
            c.addView(button("Open usage access settings", true,
                    () -> startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))), Ui.top(this, 12));
            updateCard();
        } else if (tab == 1) {
            history();
        } else if (tab == 2) {
            settings();
        } else {
            today();
        }
    }

    private void renderNav() {
        nav.removeAllViews();
        for (int i = 0; i < TABS.length; i++) {
            final int index = i;
            TextView t = Ui.text(this, TABS[i], 14, i == tab ? Ui.ACCENT : Ui.MUTED, true);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, dp(12), 0, dp(12));
            if (i == tab) t.setBackground(Ui.round(this, Ui.RAISED, 14));
            t.setSelected(i == tab);
            t.setOnClickListener(v -> {
                tab = index;
                render();
                scroll.scrollTo(0, 0);
            });
            nav.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        }
    }

    private void header() {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.addView(Ui.text(this, tab == 0 ? "Mentor" : TABS[tab], 28, Ui.INK, true));
        left.addView(text(new SimpleDateFormat("EEEE, d MMMM", Locale.ENGLISH).format(new Date()),
                13, Ui.MUTED));
        row.addView(left, new LinearLayout.LayoutParams(0, -2, 1));

        String exam = Data.prefs(this).getString("exam", "");
        String label = "Set GATE date";
        if (!exam.isEmpty()) {
            long days = ChronoUnit.DAYS.between(LocalDate.now(), LocalDate.parse(exam));
            label = days > 1 ? days + " days to GATE" : days == 1 ? "GATE tomorrow"
                    : days == 0 ? "GATE today" : "Set GATE date";
        }
        TextView pill = Ui.text(this, label, 13, Ui.ACCENT, true);
        pill.setBackground(Ui.round(this, Ui.CARD, 20));
        pill.setPadding(dp(14), dp(9), dp(14), dp(9));
        pill.setOnClickListener(v -> askExam());
        row.addView(pill);
        root.addView(row);
    }

    private void today() {
        Data.Usage u = Data.usageToday(this);
        List<Data.Event> events = Data.eventsToday(this);
        long reels = u.reelMinutes();
        int limit = Data.limit(this);

        if (latest > Updater.installedVersion(this)) updateCard();

        LinearLayout ring = card(null);
        ring.addView(new RingView(this, reels, limit), new LinearLayout.LayoutParams(-1, -2));
        String verdict = reels >= limit ? "Over your limit. Put it down."
                : reels * 4 >= limit * 3L ? "Close to your limit." : "You're on track.";
        TextView v = Ui.text(this, verdict, 15, Ui.level(reels, limit), true);
        v.setGravity(Gravity.CENTER);
        ring.addView(v);
        LinearLayout stats = new LinearLayout(this);
        stats.addView(stat(u.minutes(Data.YOUTUBE) + " min", "YouTube"));
        stats.addView(stat(duration(u.totalMinutes()), "Screen time"));
        ring.addView(stats, Ui.top(this, 10));
        ring.addView(button(GuardService.running ? "Stop focus guard" : "Start focus guard",
                !GuardService.running, this::toggleGuard), Ui.top(this, 14));

        LinearLayout plan = card("Today's plan");
        if (events.isEmpty()) plan.addView(text("No events, or calendar access is off.", 14, Ui.MUTED));
        long now = System.currentTimeMillis();
        SimpleDateFormat time = new SimpleDateFormat("HH:mm", Locale.ENGLISH);
        for (Data.Event e : events) {
            boolean live = e.begin <= now && now < e.end;
            boolean past = e.end <= now;
            LinearLayout row = new LinearLayout(this);
            row.setPadding(dp(10), dp(8), dp(10), dp(8));
            if (live) row.setBackground(Ui.round(this, Ui.RAISED, 12));
            TextView at = text(time.format(new Date(e.begin)), 14, live ? Ui.ACCENT : Ui.MUTED);
            row.addView(at, new LinearLayout.LayoutParams(dp(58), -2));
            row.addView(Ui.text(this, e.title, 15, past ? Ui.MUTED : Ui.INK, live),
                    new LinearLayout.LayoutParams(0, -2, 1));
            plan.addView(row);
        }

        LinearLayout apps = card("Most used");
        u.millis.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .limit(5)
                .forEach(x -> apps.addView(appRow(x.getKey(), x.getValue() / 60000), Ui.top(this, 6)));

        LinearLayout coach = card("Claude mentor");
        coach.addView(button("Send today's report to Claude", true, () -> share(report(u, events))),
                Ui.top(this, 6));
        coach.addView(button("Open daily tracker", false, this::openTracker), Ui.top(this, 8));
    }

    private void history() {
        int limit = Data.limit(this);
        LinearLayout c = card("Reel minutes, last 7 days");
        c.addView(new ChartView(this, dayNames, dayReels, dayTotal, limit), Ui.top(this, 8));
        c.addView(text("Dashed line: your " + limit + " minute limit", 12, Ui.MUTED));

        long sum = 0;
        int days = 0, over = 0;
        for (int i = 0; i < 7; i++) {
            if (dayTotal[i] == 0) continue;
            days++;
            sum += dayReels[i];
            if (dayReels[i] > limit) over++;
        }
        LinearLayout s = card("Summary");
        LinearLayout stats = new LinearLayout(this);
        stats.addView(stat(days == 0 ? "–" : sum / days + " min", "Daily average"));
        stats.addView(stat(days == 0 ? "–" : over + " of " + days, "Days over limit"));
        s.addView(stats, Ui.top(this, 6));
        s.addView(text("Days your phone has no record of are left out.", 12, Ui.MUTED));
    }

    private void settings() {
        LinearLayout goals = card("Goals");
        setting(goals, "Daily reel limit", Data.limit(this) + " min", this::askLimit);
        String exam = Data.prefs(this).getString("exam", "");
        setting(goals, "GATE exam date", exam.isEmpty() ? "Not set" : exam, this::askExam);
        setting(goals, "Daily tracker link",
                getPreferences(MODE_PRIVATE).getString("tracker", "").isEmpty() ? "Not set" : "Saved",
                this::askTracker);

        LinearLayout access = card("Permissions");
        Intent app = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + getPackageName()));
        setting(access, "Usage access", "On",
                () -> startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)));
        setting(access, "Study screen over reel apps", Settings.canDrawOverlays(this) ? "On" : "Off",
                () -> startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName()))));
        setting(access, "Calendar", granted(Manifest.permission.READ_CALENDAR) ? "On" : "Off",
                () -> startActivity(app));
        setting(access, "Battery and notifications", "Open", () -> startActivity(app));

        updateCard();
    }

    // ---- pieces ----

    private LinearLayout card(String title) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(18), dp(16), dp(18), dp(18));
        c.setBackground(Ui.round(this, Ui.CARD, 22));
        root.addView(c, Ui.top(this, 14));
        if (title != null) c.addView(Ui.text(this, title, 15, Ui.MUTED, true));
        return c;
    }

    private View stat(String value, String label) {
        LinearLayout s = new LinearLayout(this);
        s.setOrientation(LinearLayout.VERTICAL);
        s.setGravity(Gravity.CENTER);
        s.addView(Ui.text(this, value, 19, Ui.INK, true));
        s.addView(text(label, 12, Ui.MUTED));
        s.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
        return s;
    }

    private View appRow(String pkg, long minutes) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        ImageView icon = new ImageView(this);
        try {
            icon.setImageDrawable(getPackageManager().getApplicationIcon(pkg));
        } catch (PackageManager.NameNotFoundException e) {
            icon.setImageResource(R.drawable.ic_stat);
        }
        row.addView(icon, new LinearLayout.LayoutParams(dp(32), dp(32)));
        TextView name = text(Data.appName(this, pkg), 15, Ui.INK);
        name.setPadding(dp(12), 0, 0, 0);
        row.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(text(duration(minutes), 14, Ui.MUTED));
        return row;
    }

    private void setting(LinearLayout parent, String label, String value, Runnable action) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(48));
        row.addView(text(label, 15, Ui.INK), new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(text(value + "  ›", 14, Ui.ACCENT));
        row.setOnClickListener(v -> action.run());
        parent.addView(row);
    }

    private void updateCard() {
        LinearLayout c = card("App version " + Updater.installedVersion(this));
        c.addView(text(updateNote, 14, Ui.INK));
        boolean available = latest > Updater.installedVersion(this);
        c.addView(button(available ? "Install update" : "Check for updates", available,
                available ? this::startUpdate : this::checkForUpdate), Ui.top(this, 10));
    }

    private TextView text(String s, int sp, int color) {
        return Ui.text(this, s, sp, color, false);
    }

    private android.widget.Button button(String label, boolean primary, Runnable action) {
        return Ui.button(this, label, primary, action);
    }

    private int dp(int v) {
        return Ui.dp(this, v);
    }

    private static String duration(long minutes) {
        return minutes < 60 ? minutes + " min" : (minutes / 60) + " h " + (minutes % 60) + " min";
    }

    private boolean granted(String permission) {
        return checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    // ---- actions ----

    private void toggleGuard() {
        Intent i = new Intent(this, GuardService.class);
        Data.prefs(this).edit().putBoolean("guard", !GuardService.running).apply();
        if (GuardService.running) {
            stopService(i);
            GuardService.running = false;
        } else {
            startForegroundService(i);
            GuardService.running = true;
        }
        render();
    }

    private void loadHistory() {
        Calendar day = Calendar.getInstance();
        day.setTimeInMillis(Data.startOfDay());
        SimpleDateFormat name = new SimpleDateFormat("EEE d", Locale.ENGLISH);
        long end = System.currentTimeMillis();
        for (int i = 0; i < 7; i++) {
            long start = day.getTimeInMillis();
            Data.Usage u = Data.usage(this, start, end);
            dayNames[i] = name.format(new Date(start));
            dayReels[i] = u.reelMinutes();
            dayTotal[i] = u.totalMinutes();
            end = start;
            day.add(Calendar.DAY_OF_MONTH, -1);
        }
    }

    private void askLimit() {
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setText(String.valueOf(Data.limit(this)));
        new AlertDialog.Builder(this)
                .setTitle("Daily reel limit (minutes)")
                .setView(input)
                .setPositiveButton("Save", (d, w) -> {
                    String s = input.getText().toString().trim();
                    if (s.matches("[1-9][0-9]{0,2}")) {
                        Data.prefs(this).edit().putInt("limit", Integer.parseInt(s)).apply();
                        render();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void askExam() {
        String saved = Data.prefs(this).getString("exam", "");
        LocalDate start = saved.isEmpty() ? LocalDate.now() : LocalDate.parse(saved);
        new DatePickerDialog(this, (picker, y, m, d) -> {
            Data.prefs(this).edit().putString("exam", LocalDate.of(y, m + 1, d).toString()).apply();
            render();
        }, start.getYear(), start.getMonthValue() - 1, start.getDayOfMonth()).show();
    }

    private void openTracker() {
        String url = getPreferences(MODE_PRIVATE).getString("tracker", "");
        if (url.isEmpty()) {
            askTracker();
        } else {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        }
    }

    private void askTracker() {
        EditText input = new EditText(this);
        input.setHint("https://…");
        input.setText(getPreferences(MODE_PRIVATE).getString("tracker", ""));
        new AlertDialog.Builder(this)
                .setTitle("Paste your tracker link")
                .setView(input)
                .setPositiveButton("Save", (d, w) -> {
                    String url = input.getText().toString().trim();
                    if (url.startsWith("https://")) {
                        getPreferences(MODE_PRIVATE).edit().putString("tracker", url).apply();
                        render();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private String report(Data.Usage u, List<Data.Event> events) {
        String day = new SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).format(new Date());
        StringBuilder s = new StringBuilder("Mentor report " + day + "\n")
                .append("Reel apps: ").append(u.reelMinutes()).append(" min (limit ")
                .append(Data.limit(this)).append(")\n")
                .append("YouTube: ").append(u.minutes(Data.YOUTUBE)).append(" min\n")
                .append("Total screen: ").append(u.totalMinutes()).append(" min\n")
                .append("Calendar:\n");
        for (Data.Event e : events) s.append("- ").append(e.title).append('\n');
        s.append("Act as my ECE and GATE mentor. Tell me what went wrong and tomorrow's top two goals.");
        return s.toString();
    }

    private void share(String body) {
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_SUBJECT, body.substring(0, body.indexOf('\n')));
        send.putExtra(Intent.EXTRA_TEXT, body);
        startActivity(Intent.createChooser(send, "Send to Claude or save to Drive"));
    }

    // ---- updates ----

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (!Updater.ACTION_STATUS.equals(intent.getAction())) return;
        int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            startActivity(intent.getParcelableExtra(Intent.EXTRA_INTENT));
        } else if (status != PackageInstaller.STATUS_SUCCESS) {
            updateNote = "Update not installed: "
                    + intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
        }
        updating = false;
    }

    private void checkForUpdate() {
        updateNote = "Checking for updates…";
        new Thread(() -> {
            try {
                long v = Updater.latestVersion();
                handler.post(() -> {
                    latest = v;
                    updateNote = v > Updater.installedVersion(this) ? "Update available" : "Up to date";
                });
            } catch (IOException | NumberFormatException e) {
                handler.post(() -> updateNote = "Could not check for updates");
            }
        }).start();
    }

    private void startUpdate() {
        if (updating) return;
        updating = true;
        updateNote = "Downloading…";
        render();
        new Thread(() -> {
            try {
                Updater.install(this);
            } catch (IOException | RuntimeException e) {
                handler.post(() -> {
                    updating = false;
                    updateNote = "Update failed: " + e.getMessage();
                });
            }
        }).start();
    }
}
