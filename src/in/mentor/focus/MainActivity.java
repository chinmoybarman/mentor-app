package in.mentor.focus;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends Activity {
    private static final int BG = 0xFF0E141B, CARD = 0xFF18212B, INK = 0xFFEAF0F6,
            MUTED = 0xFF93A4B5, ACCENT = 0xFF4CC2A4, WARN = 0xFFFF8A65;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private LinearLayout root;
    private long latest;
    private String updateNote = "";
    private boolean updating;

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
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(20), dp(16), dp(24));
        scroll.addView(root);
        setContentView(scroll);

        List<String> ask = new ArrayList<>();
        if (checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
            ask.add(Manifest.permission.READ_CALENDAR);
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            ask.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (!ask.isEmpty()) requestPermissions(ask.toArray(new String[0]), 1);
        checkForUpdate();
    }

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

    private void updateCard() {
        LinearLayout c = card("App version " + Updater.installedVersion(this));
        c.addView(text(updateNote, 14, MUTED, false));
        if (latest > Updater.installedVersion(this)) {
            c.addView(button("Install update", this::startUpdate));
        } else {
            c.addView(button("Check for updates", this::checkForUpdate));
        }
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
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.post(refresh);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(refresh);
        super.onPause();
    }

    private void render() {
        root.removeAllViews();
        root.addView(text("Mentor", 28, INK, true));
        root.addView(text(new SimpleDateFormat("EEEE, d MMMM", Locale.ENGLISH).format(new Date()),
                14, MUTED, false));

        if (!Data.hasUsageAccess(this)) {
            LinearLayout c = card("One permission needed");
            c.addView(text("Allow usage access so the app can measure your screen time.", 15, INK, false));
            c.addView(button("Open usage access settings",
                    () -> startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))));
            updateCard();
            return;
        }

        Data.Usage u = Data.usageToday(this);
        long reels = u.reelMinutes();
        int color = reels >= Data.REEL_LIMIT_MIN ? WARN : ACCENT;

        LinearLayout today = card("Reel apps today");
        today.addView(text(reels + " min", 44, color, true));
        ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(Data.REEL_LIMIT_MIN);
        bar.setProgress((int) Math.min(reels, Data.REEL_LIMIT_MIN));
        bar.setProgressTintList(ColorStateList.valueOf(color));
        today.addView(bar);
        today.addView(text("Limit " + Data.REEL_LIMIT_MIN + " min · YouTube " + u.minutes(Data.YOUTUBE)
                + " min · all screen " + u.totalMinutes() + " min", 13, MUTED, false));
        today.addView(button(GuardService.running ? "Stop focus guard" : "Start focus guard", () -> {
            Intent i = new Intent(this, GuardService.class);
            if (GuardService.running) {
                stopService(i);
                GuardService.running = false;
            } else {
                startForegroundService(i);
                GuardService.running = true;
            }
            render();
        }));

        LinearLayout plan = card("Today's calendar");
        List<Data.Event> events = Data.eventsToday(this);
        if (events.isEmpty()) {
            plan.addView(text("No events, or calendar access is off.", 14, MUTED, false));
        }
        long now = System.currentTimeMillis();
        SimpleDateFormat time = new SimpleDateFormat("HH:mm", Locale.ENGLISH);
        for (Data.Event e : events) {
            boolean live = e.begin <= now && now < e.end;
            plan.addView(text(time.format(new Date(e.begin)) + "–" + time.format(new Date(e.end))
                    + "  " + e.title, 15, live ? ACCENT : (e.end < now ? MUTED : INK), live));
        }

        LinearLayout apps = card("Most used");
        u.millis.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .limit(5)
                .forEach(x -> apps.addView(text(Data.appName(this, x.getKey()) + "  ·  "
                        + (x.getValue() / 60000) + " min", 15, INK, false)));

        LinearLayout coach = card("Claude mentor");
        coach.addView(button("Send today's report to Claude", () -> share(report(u, events))));
        coach.addView(button("Open daily tracker", this::openTracker));
        coach.addView(button("Change tracker link", this::askTracker));
        updateCard();
    }

    private String report(Data.Usage u, List<Data.Event> events) {
        String day = new SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).format(new Date());
        StringBuilder s = new StringBuilder("Mentor report " + day + "\n")
                .append("Reel apps: ").append(u.reelMinutes()).append(" min (limit ")
                .append(Data.REEL_LIMIT_MIN).append(")\n")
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

    private LinearLayout card(String title) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(CARD);
        bg.setCornerRadius(dp(18));
        c.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(14);
        root.addView(c, lp);
        c.addView(text(title.toUpperCase(Locale.ENGLISH), 12, MUTED, true));
        return c;
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setPadding(0, dp(3), 0, dp(3));
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private Button button(String label, Runnable action) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextColor(Color.BLACK);
        b.setBackgroundTintList(ColorStateList.valueOf(ACCENT));
        b.setOnClickListener(v -> action.run());
        return b;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
