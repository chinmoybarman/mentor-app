package in.mentor.focus;

import android.Manifest;
import android.app.Activity;
import android.app.DatePickerDialog;
import android.app.KeyguardManager;
import android.content.ActivityNotFoundException;
import android.content.ContentUris;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.CalendarContract;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

public class MainActivity extends Activity {
    private static final String[] TABS = {"Today", "Track", "History", "Settings"};
    private static final int[] TAB_ICONS = {R.drawable.ic_home, R.drawable.ic_track,
            R.drawable.ic_chart, R.drawable.ic_settings};
    private static final long REFRESH_MS = 5000;
    private static final int ASK_WRITE = 2, ASK_UNLOCK = 3, ASK_LOCK_OFF = 4;
    private static final String WRONG = "Numbers look wrong";

    // Shared by every copy of this screen, so turning the phone does not ask again.
    private static boolean unlocked, unlockAsked;
    private static long leftAt;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService reader = Executors.newSingleThreadExecutor();
    private ScrollView scroll;
    private LinearLayout root, nav;
    private int tab, selectedDay;
    private boolean access, opened, broken;

    // Latest readings. Null until the first read finishes.
    private Data.Usage usage;
    private List<Data.Event> events = Collections.emptyList();
    private Data.Day[] week;
    private long weekReadAt;

    // Views of the visible page that change while it is open. Null on other pages.
    private RingView ring;
    private TextView verdict, youtube, total, streakText, guardTitle, guardNote;
    private LinearLayout hero, guardCard, planBox, appsBox, summaryBox, dayBox, updateBox, trackBox, goalsBox;
    private ImageView guardIcon;
    private TrackPage trackPage;
    private ChartView chart;
    private Button sendButton;
    private TextView sendNote;

    private long latest;
    private String updateNote = "";
    private boolean updating, sending;

    private final Runnable refresh = new Runnable() {
        @Override
        public void run() {
            boolean newDay = DayChange.between(weekReadAt, System.currentTimeMillis(), ZoneId.systemDefault());
            if (newDay) {
                week = null; // its "Today" is now yesterday
                selectedDay = 0;
            }
            if (newDay || Data.hasUsageAccess(MainActivity.this) != access) showPage(false);
            read(newDay);
            handler.postDelayed(this, REFRESH_MS);
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Ui.load(this);
        Ui.systemBars(getWindow(), Ui.bg);
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(false);
        trackPage = new TrackPage(this);
        if (state != null) tab = state.getInt("tab");

        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(Ui.bg);
        scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        root = Ui.column(this);
        root.setPadding(dp(16), dp(24), dp(16), dp(112)); // room for the floating bar
        root.setClipChildren(false);
        root.setClipToPadding(false);
        scroll.addView(root);
        frame.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        nav = Ui.row(this);
        nav.setBackground(Ui.round(this, Ui.high, 34));
        nav.setElevation(dp(6));
        nav.setPadding(dp(8), dp(8), dp(8), dp(8));
        FrameLayout.LayoutParams bar = new FrameLayout.LayoutParams(-1, dp(68), Gravity.BOTTOM);
        bar.setMargins(dp(20), 0, dp(20), dp(14));
        frame.addView(nav, bar);
        setContentView(frame);

        List<String> ask = new ArrayList<>();
        if (!granted(Manifest.permission.READ_CALENDAR)) ask.add(Manifest.permission.READ_CALENDAR);
        if (Build.VERSION.SDK_INT >= 33 && !granted(Manifest.permission.POST_NOTIFICATIONS)) {
            ask.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (!ask.isEmpty()) requestPermissions(ask.toArray(new String[0]), 1);
        checkForUpdate();
        // Android opens a new copy of this screen when another one, such as the unlock prompt, was on top.
        if (state == null && (getIntent().getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) == 0) {
            installStatus(getIntent());
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("tab", tab);
    }

    /** Locks before anything shows, even when a system prompt keeps this screen from resuming. */
    @Override
    protected void onStart() {
        super.onStart();
        if (unlocked && LockRule.expired(leftAt, SystemClock.elapsedRealtime())) unlocked = unlockAsked = false;
        if (!locked()) return;
        Ui.closeDialog();
        if (opened) showPage(false);
    }

    @Override
    protected void onResume() {
        super.onResume();
        leftAt = 0;
        showPage(!opened); // also picks up permissions changed in system settings
        opened = true;
        read(true);
        handler.postDelayed(refresh, REFRESH_MS);
        if (locked() && !unlockAsked) unlock();
    }

    @Override
    protected void onStop() {
        leftAt = SystemClock.elapsedRealtime();
        super.onStop();
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(refresh);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        Ui.closeDialog();
        reader.shutdownNow();
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (tab == 0) super.onBackPressed();
        else openTab(0);
    }

    // ---- app lock ----

    private boolean locked() {
        return LockRule.locked(Data.prefs(this).getBoolean("lock", true),
                getSystemService(KeyguardManager.class).isDeviceSecure(), unlocked);
    }

    /** Asks for the phone's own fingerprint, PIN or pattern. Mentor never sees it. */
    private void unlock() {
        unlockAsked = true; // once by itself; after a cancel the button asks again
        askOwner("Unlock Mentor", "Your screen time and goals are private", ASK_UNLOCK);
    }

    private void askOwner(String title, String why, int code) {
        Intent ask = getSystemService(KeyguardManager.class).createConfirmDeviceCredentialIntent(title, why);
        try {
            if (ask != null) startActivityForResult(ask, code);
        } catch (ActivityNotFoundException | SecurityException e) {
            Log.w("Mentor", "Cannot ask for the screen lock", e);
            say("Your phone could not ask for its screen lock");
        }
    }

    @Override
    protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code != ASK_UNLOCK && code != ASK_LOCK_OFF || result != RESULT_OK) return;
        if (code == ASK_LOCK_OFF) Data.prefs(this).edit().putBoolean("lock", false).apply();
        unlocked = true; // onResume follows and draws the page
        leftAt = 0;
    }

    /** No figures here, only the way in and the update button. */
    private void lockPage() {
        LinearLayout c = card("Mentor is locked");
        c.addView(text("Use your phone's fingerprint, PIN or pattern to see your data.", 15, Ui.muted), Ui.top(this, 6));
        c.addView(Ui.button(this, "Unlock", true, this::unlock), Ui.top(this, 18));
        updateBox = box();
    }

    private void toggleLock() {
        if (!getSystemService(KeyguardManager.class).isDeviceSecure()) {
            open(new Intent(Settings.ACTION_SECURITY_SETTINGS), new Intent(Settings.ACTION_SETTINGS));
            return;
        }
        if (Data.prefs(this).getBoolean("lock", true)) {
            askOwner("Turn off app lock", "Anyone holding your phone could then open Mentor", ASK_LOCK_OFF);
            return;
        }
        Data.prefs(this).edit().putBoolean("lock", true).apply();
        unlocked = true; // it locks once the app is left
        showPage(false);
    }

    // ---- data ----

    /** Reads usage and calendar in the background, then updates the open page. */
    private void read(boolean withWeek) {
        if (withWeek) weekReadAt = System.currentTimeMillis();
        if (reader.isShutdown()) return;
        boolean allowed = Data.hasUsageAccess(this); // the plan and goals work without it
        reader.execute(() -> {
            try {
                Data.Usage u = allowed ? Data.usageToday(this) : null;
                List<Data.Event> e = Data.eventsToday(this);
                handler.post(() -> {
                    if (u != null) usage = u;
                    events = e;
                    guarded(this::updatePage);
                });
                if (!withWeek || !allowed) return;
                Data.Day[] w = Data.week(this);
                handler.post(() -> {
                    week = w;
                    guarded(() -> {
                        updatePage();
                        updateHistory();
                        if (chart != null) chart.animateIn();
                    });
                });
            } catch (RuntimeException ex) {
                Log.w("Mentor", "Could not read usage", ex); // access revoked mid-read; next tick retries
            }
        });
    }

    // ---- pages ----

    private void openTab(int index) {
        if (index == tab) {
            scroll.smoothScrollTo(0, 0);
            return;
        }
        tab = index;
        showPage(true);
        scroll.scrollTo(0, 0);
    }

    /** Draws the open tab. If that fails, the update button must still be reachable. */
    private void showPage(boolean animate) {
        broken = false;
        guarded(() -> drawPage(animate));
    }

    private void guarded(Runnable draw) {
        if (broken) return;
        try {
            draw.run();
        } catch (RuntimeException e) {
            Log.e("Mentor", "Screen failed", e);
            broken = true;
            ring = null;
            chart = null;
            sendButton = null;
            trackBox = null;
            root.removeAllViews();
            LinearLayout c = card("This screen could not load");
            c.addView(text("Your data is safe. Install the next update to fix it, and tell Claude: " + e, 15, Ui.muted),
                    Ui.top(this, 6));
            updateBox = box();
            showUpdate();
        }
    }

    private void drawPage(boolean animate) {
        ring = null;
        chart = null;
        sendButton = null;
        hero = guardCard = planBox = appsBox = summaryBox = dayBox = updateBox = trackBox = goalsBox = null;
        root.removeAllViews();
        access = Data.hasUsageAccess(this);
        boolean locked = locked();
        nav.setVisibility(locked ? View.GONE : View.VISIBLE);
        showNav(animate);
        header();
        if (locked) lockPage();
        else if (tab == 1) trackPage();
        else if (!access) accessPage();
        else if (tab == 2) historyPage();
        else if (tab == 3) settingsPage();
        else todayPage();
        updatePage();
        updateHistory();
        showUpdate();
        if (animate) {
            for (int i = 0; i < root.getChildCount(); i++) {
                View v = root.getChildAt(i);
                v.setAlpha(0);
                v.setTranslationY(dp(28));
                v.animate().alpha(1).translationY(0).setStartDelay(i * 40L).setDuration(380)
                        .setInterpolator(Ui.EASE).start();
            }
        }
    }

    private void showNav(boolean animate) {
        nav.removeAllViews();
        for (int i = 0; i < TABS.length; i++) {
            final int index = i;
            boolean on = i == tab;
            LinearLayout item = Ui.row(this);
            item.setGravity(Gravity.CENTER);
            item.setBackground(on ? Ui.glowRipple(this, 26) : Ui.ripple(this, Ui.high, 26));
            item.addView(Ui.icon(this, TAB_ICONS[i], on ? 0xFFFFFFFF : Ui.muted),
                    new LinearLayout.LayoutParams(dp(24), dp(24)));
            if (on) {
                TextView label = Ui.text(this, TABS[i], 14, 0xFFFFFFFF, true);
                label.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 14); // the bar cannot grow
                label.setSingleLine(true);
                label.setPadding(dp(8), 0, 0, 0);
                item.addView(label);
                if (animate) {
                    item.setScaleX(.7f);
                    item.animate().scaleX(1).setDuration(360).setInterpolator(Ui.SPRING).start();
                }
            }
            item.setSelected(on);
            item.setContentDescription(TABS[i]);
            Ui.tap(item, () -> openTab(index));
            nav.addView(item, new LinearLayout.LayoutParams(0, -1, on ? 1.9f : 1));
        }
    }

    private void header() {
        LinearLayout words = Ui.column(this);
        words.setPadding(dp(8), 0, 0, dp(4));
        words.addView(text(new SimpleDateFormat("EEEE, d MMMM", Locale.ENGLISH).format(new Date()), 14, Ui.muted));
        TextView title = Ui.text(this, tab == 0 ? greeting() : TABS[tab], 34, Ui.ink, true);
        Ui.shine(title);
        words.addView(title);
        root.addView(words);
    }

    private static String greeting() {
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        return Vibe.greeting(h);
    }

    /** Days until the exam, or -1 when no future date is set. */
    private long daysLeft() {
        String exam = Data.prefs(this).getString("exam", "");
        return exam.isEmpty() ? -1 : ChronoUnit.DAYS.between(LocalDate.now(), LocalDate.parse(exam));
    }

    private void accessPage() {
        LinearLayout c = card("One permission needed");
        c.addView(text("Mentor needs usage access to measure your screen time. The numbers stay on your phone.",
                15, Ui.muted), Ui.top(this, 6));
        c.addView(Ui.button(this, "Open usage access", true, this::openUsageAccess), Ui.top(this, 18));
        updateBox = box();
    }

    private void trackPage() {
        trackBox = box();
        trackPage.show(trackBox, events);
        trackBox.setTag(planKey());
    }

    private void todayPage() {
        updateBox = box();
        storyRow();
        hero = card(null);
        ring = new RingView(this);
        hero.addView(ring);
        verdict = Ui.text(this, "Reading your screen time…", 18, Ui.muted, true);
        verdict.setGravity(Gravity.CENTER);
        hero.addView(verdict, Ui.top(this, 12));
        LinearLayout stats = Ui.row(this);
        youtube = stat(stats, "YouTube");
        total = stat(stats, "Screen time");
        streakText = stat(stats, "Under limit");
        hero.addView(stats, Ui.top(this, 16));

        LinearLayout tiles = Ui.row(this);
        long days = daysLeft();
        LinearLayout exam = tile(tiles);
        exam.setBackground(Ui.ripple(this, Ui.tonal, 28));
        exam.addView(Ui.icon(this, R.drawable.ic_school, Ui.onTonal), new LinearLayout.LayoutParams(dp(26), dp(26)));
        exam.addView(Ui.text(this, days > 0 ? String.valueOf(days) : days == 0 ? "Today" : "Set date",
                days > 0 ? 34 : 24, Ui.onTonal, false), Ui.top(this, 12));
        exam.addView(text(days == 1 ? "day to GATE" : days > 1 ? "days to GATE" : "GATE", 14, Ui.onTonal));
        Ui.tap(exam, this::askExam);

        guardCard = tile(tiles);
        guardIcon = Ui.icon(this, R.drawable.ic_shield, Ui.primary);
        guardCard.addView(guardIcon, new LinearLayout.LayoutParams(dp(26), dp(26)));
        guardTitle = Ui.text(this, "", 34, Ui.ink, false);
        guardCard.addView(guardTitle, Ui.top(this, 12));
        guardNote = text("Focus guard", 14, Ui.muted);
        guardCard.addView(guardNote);
        Ui.tap(guardCard, this::toggleGuard);
        root.addView(tiles, Ui.top(this, 10));

        goalsBox = box();
        goalsBox.setClipChildren(false); // a swiped card may leave its place

        planBox = list("Today's plan");
        appsBox = list("Most used");

        root.addView(Ui.label(this, "Claude mentor"), Ui.top(this, 24));
        LinearLayout coach = card(null);
        sendNote = text("", 15, Ui.muted);
        coach.addView(sendNote);
        sendButton = Ui.button(this, "", true, this::sendReport);
        coach.addView(sendButton, Ui.top(this, 16));
        showSend();
        coach.addView(Ui.button(this, "Share in another app", false, this::share), Ui.top(this, 8));
    }

    /** Drawn once the calendar is read, because study blocks count as goals. */
    private void showGoals() {
        Track day = Track.load(this, LocalDate.now(), events);
        LinearLayout summary = Ui.column(this);
        summary.addView(goalsRow(day));
        goalsBox.addView(summary);
        List<Track.Goal> open = day.goals.stream().filter(g -> !g.done).collect(Collectors.toList());
        if (open.isEmpty()) return;
        LinearLayout swipe = Ui.column(this);
        swipe.setClipChildren(false);
        swipe.addView(new SwipeDeck(this, open, g -> {
            g.done = true;
            day.save(this);
            summary.removeAllViews();
            summary.addView(goalsRow(day));
            if (day.done() < day.goals.size()) return;
            swipe.setVisibility(View.GONE);
            Confetti.burst(this);
        }));
        TextView hint = text("Swipe right if you did it, left for later. Untick mistakes in Track.", 13, Ui.muted);
        hint.setPadding(dp(8), 0, dp(8), 0);
        swipe.addView(hint, Ui.top(this, 8));
        goalsBox.addView(swipe, Ui.top(this, 10));
    }

    private View goalsRow(Track day) {
        boolean all = !day.goals.isEmpty() && day.done() == day.goals.size();
        LinearLayout goals = Ui.row(this);
        goals.setPadding(dp(18), dp(16), dp(18), dp(16));
        goals.setBackground(Ui.ripple(this, Ui.card, 28));
        goals.addView(Ui.badge(this, R.drawable.ic_track));
        LinearLayout words = Ui.column(this);
        words.setPadding(dp(16), 0, 0, 0);
        words.addView(Ui.text(this, day.goals.isEmpty() ? "Set today's goals"
                : all ? "All goals done. It's a match \uD83D\uDC98"
                : day.done() + " of " + day.goals.size() + " goals done", 16, Ui.ink, true));
        words.addView(bar(day.goals.isEmpty() ? 0 : day.done() / (float) day.goals.size()), Ui.top(this, 8));
        goals.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        Ui.tap(goals, () -> openTab(1));
        return goals;
    }

    // ---- stories ----

    private void storyRow() {
        String[] names = {"Reels", "Goals", "Next up", "Exam"};
        String[] faces = {"\uD83D\uDCF1", "\uD83C\uDFAF", "\u23F3", "\uD83C\uDF93"};
        LinearLayout row = Ui.row(this);
        for (int i = 0; i < names.length; i++) {
            final int index = i;
            LinearLayout cell = Ui.column(this);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            TextView face = Ui.text(this, faces[i], 0, Ui.ink, false);
            face.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 28); // stays inside its circle
            face.setGravity(Gravity.CENTER);
            android.graphics.drawable.LayerDrawable ring = new android.graphics.drawable.LayerDrawable(
                    new android.graphics.drawable.Drawable[]{Ui.glow(this, 34), Ui.round(this, Ui.bg, 31),
                            Ui.round(this, Ui.card, 28)});
            ring.setLayerInset(1, dp(3), dp(3), dp(3), dp(3));
            ring.setLayerInset(2, dp(6), dp(6), dp(6), dp(6));
            face.setBackground(ring);
            cell.addView(face, new LinearLayout.LayoutParams(dp(68), dp(68)));
            TextView name = text(names[i], 13, Ui.ink);
            name.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 13);
            name.setSingleLine(true);
            name.setGravity(Gravity.CENTER);
            cell.addView(name, Ui.top(this, 6));
            cell.setContentDescription(names[i] + " story");
            Ui.tap(cell, () -> openStory(index));
            row.addView(cell, new LinearLayout.LayoutParams(0, -2, 1));
        }
        root.addView(row, Ui.top(this, 16));
    }

    private void openStory(int start) {
        if (usage == null) {
            say("Still reading your screen time. Try again in a moment.");
            return;
        }
        List<StoryPlayer.Page> pages = new ArrayList<>();
        long reels = usage.reelMinutes();
        int limit = Data.limit(this);
        pages.add(usage.plausible ? new StoryPlayer.Page("\uD83D\uDCF1", duration(reels) + " of reels",
                reels < limit ? duration(limit - reels) + " left today. " + Vibe.verdict(reels, limit) : Vibe.verdict(reels, limit))
                : new StoryPlayer.Page("\uD83D\uDCF1", WRONG, GuardService.running ? "The focus guard is still on." : "The focus guard is off."));

        Track day = Track.load(this, LocalDate.now(), events);
        int left = day.goals.size() - day.done();
        pages.add(day.goals.isEmpty() ? new StoryPlayer.Page("\uD83C\uDFAF", "No goals yet", "Add two in Track. Two beats ten.")
                : new StoryPlayer.Page("\uD83C\uDFAF", day.done() + " of " + day.goals.size() + " done",
                left == 0 ? "Ate and left no crumbs." : left == 1 ? "One to go. Finish it." : left + " to go. Pick one and start."));

        long now = System.currentTimeMillis();
        Data.Event next = null;
        for (Data.Event e : events) if (next == null && e.end > now) next = e;
        SimpleDateFormat time = new SimpleDateFormat("HH:mm", Locale.ENGLISH);
        pages.add(next == null ? new StoryPlayer.Page("\u23F3", "Nothing left today", "Plan tomorrow, then rest.")
                : new StoryPlayer.Page("\u23F3", next.title, next.begin <= now
                ? "Happening now, until " + time.format(new Date(next.end)) : "Starts at " + time.format(new Date(next.begin))));

        long days = daysLeft();
        pages.add(days > 0 ? new StoryPlayer.Page("\uD83C\uDF93", days + (days == 1 ? " day" : " days") + " to GATE",
                "Future you is watching.")
                : days == 0 ? new StoryPlayer.Page("\uD83C\uDF93", "GATE is today", "You've got this.")
                : new StoryPlayer.Page("\uD83C\uDF93", "GATE", "Set your exam date to start the countdown."));
        StoryPlayer.open(this, pages, start);
    }

    private LinearLayout tile(LinearLayout parent) {
        LinearLayout t = Ui.column(this);
        t.setPadding(dp(20), dp(18), dp(20), dp(18));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, 1);
        if (parent.getChildCount() > 0) p.leftMargin = dp(10);
        parent.addView(t, p);
        return t;
    }

    private View bar(float share) {
        LinearLayout track = new LinearLayout(this);
        track.setBackground(Ui.round(this, Ui.high, 4));
        View fill = new View(this);
        fill.setBackground(Ui.round(this, Ui.primary, 4));
        track.addView(fill, new LinearLayout.LayoutParams(0, dp(8), share));
        track.addView(new View(this), new LinearLayout.LayoutParams(0, dp(8), 1 - share));
        return track;
    }

    /** Heading plus an empty column whose rows become one grouped list. */
    private LinearLayout list(String title) {
        root.addView(Ui.label(this, title), Ui.top(this, 24));
        LinearLayout rows = Ui.column(this);
        root.addView(rows, Ui.top(this, 10));
        return rows;
    }

    private View notice(String message, String button, Runnable action) {
        LinearLayout n = Ui.column(this);
        n.setPadding(dp(20), dp(18), dp(20), dp(18));
        n.addView(text(message, 15, Ui.muted));
        n.addView(Ui.button(this, button, false, action), Ui.top(this, 12));
        return n;
    }

    private void historyPage() {
        LinearLayout c = card("Reel minutes");
        c.addView(text("Tap a day to see it. The dashed line is your " + Data.limit(this) + " minute limit.",
                14, Ui.muted), Ui.top(this, 2));
        chart = new ChartView(this, day -> {
            selectedDay = day;
            updateHistory();
        });
        chart.animateIn();
        c.addView(chart, Ui.top(this, 12));
        dayBox = section(null);
        summaryBox = section("This week");
    }

    private void settingsPage() {
        LinearLayout goals = list("Goals");
        String exam = Data.prefs(this).getString("exam", "");
        setting(goals, R.drawable.ic_timer, "Daily reel limit", Data.limit(this) + " minutes", this::askLimit);
        setting(goals, R.drawable.ic_school, "GATE exam date", exam.isEmpty() ? "Not set"
                : new SimpleDateFormat("d MMMM yyyy", Locale.ENGLISH).format(java.sql.Date.valueOf(exam)), this::askExam);
        setting(goals, R.drawable.ic_layers, "Apps that count as reels", reelNames(), this::askReels);
        Ui.group(goals);

        LinearLayout allow = list("Permissions");
        setting(allow, R.drawable.ic_chart, "Usage access", "On", this::openUsageAccess);
        setting(allow, R.drawable.ic_layers, "Study screen over reel apps",
                Settings.canDrawOverlays(this) ? "On" : "Off. Tap to allow",
                () -> open(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, self()), appInfo()));
        setting(allow, R.drawable.ic_event, "Calendar",
                granted(Manifest.permission.READ_CALENDAR) ? "On" : "Off. Tap to allow", this::allowCalendar);
        boolean notify = getSystemService(android.app.NotificationManager.class).areNotificationsEnabled();
        setting(allow, R.drawable.ic_bell, "Notifications", notify ? "On" : "Off. Tap to allow",
                () -> open(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()), appInfo()));
        setting(allow, R.drawable.ic_battery, "Battery", "Allow background use so the guard keeps running",
                () -> open(appInfo()));
        Ui.group(allow);

        LinearLayout privacy = list("Privacy");
        setting(privacy, R.drawable.ic_shield, "App lock",
                !getSystemService(KeyguardManager.class).isDeviceSecure() ? "Set a screen lock on your phone first"
                        : Data.prefs(this).getBoolean("lock", true) ? "On. Tap to turn off" : "Off. Tap to turn on",
                this::toggleLock);
        Ui.group(privacy);
        updateBox = box();
    }

    // ---- updating the open page in place ----

    private void updatePage() {
        if (trackBox != null) fill(trackBox, planKey(), () -> trackPage.show(trackBox, events));
        if (ring == null) return;
        boolean on = GuardService.running;
        guardTitle.setText(on ? "On" : "Off");
        guardTitle.setTextColor(on ? 0xFFFFFFFF : Ui.ink);
        guardNote.setTextColor(on ? 0xFFFFFFFF : Ui.muted);
        guardIcon.setImageTintList(ColorStateList.valueOf(on ? 0xFFFFFFFF : Ui.primary));
        guardCard.setContentDescription("Focus guard, " + (on ? "on" : "off"));
        guardCard.setBackground(on ? Ui.glowRipple(this, 28) : Ui.ripple(this, Ui.card, 28));
        if (usage == null) return;
        fill(goalsBox, planKey(), this::showGoals);

        long reels = usage.reelMinutes();
        int limit = Data.limit(this);
        boolean ok = usage.plausible;
        ring.set(ok ? reels : -1, limit);
        verdict.setText(ok ? Vibe.verdict(reels, limit) : WRONG);
        verdict.setTextColor(ok ? Ui.level(reels, limit) : Ui.muted);
        hero.setBackground(Ui.round(this, ok ? Ui.mix(Ui.card, Ui.level(reels, limit), .08f) : Ui.card, 32));
        youtube.setText(ok ? duration(usage.minutes(Data.YOUTUBE)) : "–");
        total.setText(ok ? duration(usage.totalMinutes()) : "–");
        if (week != null) {
            int run = Data.streak(week, limit);
            streakText.setText(run >= week.length ? week.length + "+ days" : run == 1 ? "1 day" : run + " days");
        }
        fill(planBox, planKey(), this::showPlan);
        fill(appsBox, ok ? top(usage, 5).toString() : WRONG, () -> {
            showApps(appsBox, usage, 5);
            Ui.group(appsBox);
        });
    }

    /** Rebuilds a list only when what it shows has changed, so taps are never interrupted. */
    private void fill(LinearLayout box, String key, Runnable build) {
        if (key.equals(box.getTag())) return;
        box.setTag(key);
        box.removeAllViews();
        build.run();
    }

    private String planKey() {
        long now = System.currentTimeMillis();
        StringBuilder s = new StringBuilder().append(LocalDate.now()).append(granted(Manifest.permission.READ_CALENDAR));
        for (Data.Event e : events) {
            s.append('|').append(e.id).append(e.title).append(e.begin).append(e.begin <= now).append(e.end <= now);
        }
        return s.toString();
    }

    private void showPlan() {
        if (!granted(Manifest.permission.READ_CALENDAR)) {
            planBox.addView(notice("Calendar access is off.", "Allow calendar", this::allowCalendar));
            Ui.group(planBox);
            return;
        }
        if (events.isEmpty()) {
            planBox.addView(notice("Nothing scheduled today.", "Open calendar", this::openCalendar));
            Ui.group(planBox);
            return;
        }
        long now = System.currentTimeMillis();
        SimpleDateFormat time = new SimpleDateFormat("HH:mm", Locale.ENGLISH);
        for (Data.Event e : events) {
            boolean live = e.begin <= now && now < e.end, past = e.end <= now;
            LinearLayout row = listRow();
            if (live) row.setTag(Ui.tonal);
            int color = live ? Ui.onTonal : past ? Ui.muted : Ui.ink;
            TextView at = Ui.text(this, time.format(new Date(e.begin)), 14, live ? Ui.onTonal : Ui.muted, true);
            at.setMinWidth(dp(56));
            at.setPadding(0, 0, dp(8), 0);
            row.addView(at, new LinearLayout.LayoutParams(-2, -2));
            LinearLayout words = Ui.column(this);
            words.addView(Ui.text(this, e.title, 16, color, live));
            words.addView(text(live ? "Now, until " + time.format(new Date(e.end))
                    : past ? "Finished" : "Until " + time.format(new Date(e.end)), 13, live ? Ui.onTonal : Ui.muted));
            row.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
            Ui.tap(row, () -> openEvent(e));
            planBox.addView(row);
        }
        Ui.group(planBox);
    }

    private List<Map.Entry<String, Long>> top(Data.Usage u, int count) {
        return u.millis.entrySet().stream()
                .map(e -> Map.entry(e.getKey(), e.getValue() / 60000))
                .filter(e -> e.getValue() > 0)
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .limit(count)
                .collect(Collectors.toList());
    }

    private void showApps(LinearLayout box, Data.Usage u, int count) {
        List<Map.Entry<String, Long>> apps = u.plausible ? top(u, count) : Collections.emptyList();
        if (apps.isEmpty()) {
            TextView none = text(u.plausible ? "No app use recorded yet." : WRONG, 15, Ui.muted);
            none.setPadding(dp(16), dp(18), dp(16), dp(18));
            box.addView(none);
        }
        for (Map.Entry<String, Long> app : apps) {
            LinearLayout row = listRow();
            ImageView icon = new ImageView(this);
            try {
                icon.setImageDrawable(getPackageManager().getApplicationIcon(app.getKey()));
            } catch (PackageManager.NameNotFoundException e) {
                icon = Ui.icon(this, R.drawable.ic_layers, Ui.muted); // app since removed
            }
            row.addView(icon, new LinearLayout.LayoutParams(dp(40), dp(40)));
            LinearLayout words = Ui.column(this);
            words.setPadding(dp(16), 0, 0, 0);
            LinearLayout line = Ui.row(this);
            line.addView(text(Data.appName(this, app.getKey()), 16, Ui.ink), new LinearLayout.LayoutParams(0, -2, 1));
            line.addView(Ui.text(this, duration(app.getValue()), 14, Ui.muted, true));
            words.addView(line);
            float share = app.getValue() / (float) apps.get(0).getValue();
            words.addView(bar(share), Ui.top(this, 6));
            row.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
            Ui.tap(row, () -> open(new Intent(Settings.ACTION_APP_USAGE_SETTINGS)
                            .putExtra(Intent.EXTRA_PACKAGE_NAME, app.getKey()),
                    new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + app.getKey()))));
            box.addView(row);
        }
    }

    private void updateHistory() {
        if (chart == null || week == null) return;
        int limit = Data.limit(this);
        chart.set(week, limit, selectedDay);

        Data.Day day = week[selectedDay];
        dayBox.removeAllViews();
        dayBox.addView(Ui.text(this, selectedDay == 0 ? "Today"
                : new SimpleDateFormat("EEEE, d MMMM", Locale.ENGLISH).format(new Date(day.start)), 16, Ui.ink, true));
        if (day.hasData()) {
            LinearLayout stats = Ui.row(this);
            TextView reels = stat(stats, "Reels");
            reels.setText(duration(day.usage.reelMinutes()));
            reels.setTextColor(Ui.level(day.usage.reelMinutes(), limit));
            stat(stats, "Screen time").setText(duration(day.usage.totalMinutes()));
            dayBox.addView(stats, Ui.top(this, 12));
            LinearLayout apps = Ui.column(this);
            showApps(apps, day.usage, 3);
            dayBox.addView(apps, Ui.top(this, 8));
        } else {
            dayBox.addView(text(day.usage.plausible ? "Your phone has no record of this day." : WRONG, 14, Ui.muted), Ui.top(this, 4));
        }

        long sum = 0;
        int days = 0, over = 0;
        for (Data.Day d : week) {
            if (!d.hasData()) continue;
            days++;
            sum += d.usage.reelMinutes();
            if (d.usage.reelMinutes() >= limit) over++;
        }
        summaryBox.removeAllViews();
        LinearLayout stats = Ui.row(this);
        stat(stats, "Daily average").setText(days == 0 ? "–" : duration(sum / days));
        stat(stats, "Days at or over limit").setText(days == 0 ? "–" : over + " of " + days);
        summaryBox.addView(stats);
    }

    private void showUpdate() {
        if (updateBox == null) return;
        updateBox.removeAllViews();
        boolean available = latest > Updater.installedVersion(this);
        if (tab == 0 && access && !available && !broken && !locked()) return;
        LinearLayout c = Ui.column(this);
        c.setPadding(dp(20), dp(18), dp(20), dp(20));
        c.setBackground(Ui.round(this, available ? Ui.tonal : Ui.card, 28));
        LinearLayout row = Ui.row(this);
        row.addView(Ui.icon(this, R.drawable.ic_update, available ? Ui.onTonal : Ui.muted),
                new LinearLayout.LayoutParams(dp(24), dp(24)));
        LinearLayout words = Ui.column(this);
        words.setPadding(dp(16), 0, 0, 0);
        words.addView(Ui.text(this, available ? "Update ready" : "Mentor " + versionName(), 16,
                available ? Ui.onTonal : Ui.ink, true));
        words.addView(text(updateNote, 14, available ? Ui.onTonal : Ui.muted));
        row.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        c.addView(row);
        Button b = Ui.button(this, updating ? "Please wait…" : available ? "Install update" : "Check for updates",
                available, available ? this::startUpdate : this::checkForUpdate);
        b.setEnabled(!updating);
        b.setAlpha(updating ? .6f : 1);
        c.addView(b, Ui.top(this, 16));
        updateBox.addView(c);
    }

    // ---- pieces ----

    private LinearLayout card(String title) {
        LinearLayout c = Ui.column(this);
        c.setPadding(dp(20), dp(20), dp(20), dp(20));
        c.setBackground(Ui.round(this, Ui.card, 28));
        root.addView(c, Ui.top(this, 12));
        if (title != null) c.addView(Ui.text(this, title, 16, Ui.ink, true));
        return c;
    }

    /** A card whose contents can be replaced without touching its title. */
    private LinearLayout section(String title) {
        LinearLayout content = Ui.column(this);
        card(title).addView(content, Ui.top(this, title == null ? 0 : 8));
        return content;
    }

    private LinearLayout box() {
        LinearLayout b = Ui.column(this);
        root.addView(b, Ui.top(this, 12));
        return b;
    }

    private LinearLayout listRow() {
        LinearLayout row = Ui.row(this);
        row.setMinimumHeight(dp(60));
        row.setPadding(dp(16), dp(8), dp(16), dp(8));
        row.setBackground(Ui.ripple(this, Ui.card, 16));
        return row;
    }

    private TextView stat(LinearLayout parent, String label) {
        LinearLayout s = Ui.column(this);
        s.setGravity(Gravity.CENTER);
        s.setPadding(dp(8), dp(12), dp(8), dp(12));
        s.setBackground(Ui.round(this, Ui.high, 20));
        TextView value = Ui.text(this, "–", 20, Ui.ink, true);
        value.setGravity(Gravity.CENTER);
        s.addView(value);
        TextView caption = text(label, 13, Ui.muted);
        caption.setGravity(Gravity.CENTER);
        s.addView(caption);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
        if (parent.getChildCount() > 0) p.leftMargin = dp(8);
        parent.addView(s, p);
        return value;
    }

    private void setting(LinearLayout parent, int icon, String label, String value, Runnable action) {
        LinearLayout row = listRow();
        row.setMinimumHeight(dp(72));
        row.addView(Ui.badge(this, icon));
        LinearLayout words = Ui.column(this);
        words.setPadding(dp(16), 0, 0, 0);
        words.addView(text(label, 16, Ui.ink));
        words.addView(text(value, 14, Ui.muted));
        row.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        Ui.tap(row, action);
        parent.addView(row);
    }

    private TextView text(String s, int sp, int color) {
        return Ui.text(this, s, sp, color, false);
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

    private void say(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }

    // ---- links ----

    /** Opens the first choice this phone supports, or says so instead of doing nothing. */
    private void open(Intent... choices) {
        for (Intent i : choices) {
            try {
                startActivity(i);
                return;
            } catch (ActivityNotFoundException | SecurityException e) {
                Log.w("Mentor", "Cannot open " + i.getAction(), e);
            }
        }
        say("Your phone has no app for this");
    }

    private Uri self() {
        return Uri.parse("package:" + getPackageName());
    }

    private Intent appInfo() {
        return new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, self());
    }

    private void openUsageAccess() {
        open(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS), appInfo());
    }

    private void openCalendar() {
        Uri day = ContentUris.withAppendedId(
                CalendarContract.CONTENT_URI.buildUpon().appendPath("time").build(), System.currentTimeMillis());
        open(new Intent(Intent.ACTION_VIEW, day),
                Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR));
    }

    private void openEvent(Data.Event e) {
        open(new Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, e.id))
                        .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, e.begin)
                        .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, e.end),
                Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR));
    }

    private void allowCalendar() {
        if (shouldShowRequestPermissionRationale(Manifest.permission.READ_CALENDAR)) {
            requestPermissions(new String[]{Manifest.permission.READ_CALENDAR}, 1);
        } else {
            open(appInfo());
        }
    }

    private void share() {
        if (usage == null) {
            say("Still reading your screen time. Try again in a moment.");
            return;
        }
        String day = LocalDate.now().toString();
        StringBuilder s = new StringBuilder("Mentor report " + day + "\n")
                .append(screenTime())
                .append("Calendar:\n");
        for (Data.Event e : events) s.append("- ").append(e.title).append('\n');
        s.append("Act as my ECE and GATE mentor. Tell me what went wrong and tomorrow's top two goals.");
        Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT, "Mentor report " + day)
                .putExtra(Intent.EXTRA_TEXT, s.toString());
        open(Intent.createChooser(send, "Send to Claude or save to Drive"));
    }

    // ---- one-tap report ----

    @Override
    public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        if (code != ASK_WRITE) return;
        if (granted(Manifest.permission.WRITE_CALENDAR)) sendReport();
        else say("Allow calendar access to send reports");
    }

    private void showSend() {
        if (sendButton == null) return;
        boolean today = LocalDate.now().toString().equals(Data.prefs(this).getString("sentDay", ""));
        sendButton.setText(sending ? "Sending…" : today ? "Send again" : "Send report to Claude");
        sendButton.setEnabled(!sending);
        sendButton.setAlpha(sending ? .6f : 1);
        sendNote.setText(sending ? "Uploading. This can take a minute; you can keep using your phone." : today ? Data.prefs(this).getString("sentNote", "")
                : "One tap sends today's numbers and goals for your nightly check-in.");
    }

    private void sendReport() {
        if (sending) return;
        if (usage == null) {
            say("Still reading your screen time. Try again in a moment.");
            return;
        }
        if (!granted(Manifest.permission.WRITE_CALENDAR)) {
            requestPermissions(new String[]{Manifest.permission.READ_CALENDAR,
                    Manifest.permission.WRITE_CALENDAR}, ASK_WRITE);
            return;
        }
        List<Report.Target> targets = Report.targets(this);
        if (targets.isEmpty()) {
            say("Add your Google account to this phone's calendar first");
            return;
        }
        String saved = Data.prefs(this).getString("reportAccount", "");
        for (Report.Target t : targets) {
            if (targets.size() == 1 || t.account.equals(saved)) {
                sendTo(t);
                return;
            }
        }
        String[] names = targets.stream().map(t -> t.account).toArray(String[]::new);
        Ui.show(new android.app.AlertDialog.Builder(this)
                .setTitle("Which account does Claude use?")
                .setItems(names, (d, i) -> {
                    Data.prefs(this).edit().putString("reportAccount", names[i]).apply();
                    sendTo(targets.get(i));
                })
                .create());
    }

    private void sendTo(Report.Target target) {
        sending = true;
        showSend();
        String body = numbers();
        new Thread(() -> {
            String note;
            boolean saved = false;
            try {
                Uri event = Report.save(this, target, body);
                saved = true;
                String at = new SimpleDateFormat("HH:mm", Locale.ENGLISH).format(new Date());
                note = Report.delivered(this, event, 90000) ? "Sent at " + at
                        : "Saved at " + at + ". It sends when your calendar syncs.";
            } catch (RuntimeException | InterruptedException e) {
                Log.w("Mentor", "Report not sent", e);
                note = saved ? "Saved. It sends when your calendar syncs." : "Not sent: " + e.getMessage();
            }
            String result = note;
            boolean ok = saved;
            handler.post(() -> {
                sending = false;
                if (ok) {
                    Data.prefs(this).edit().putString("sentDay", LocalDate.now().toString())
                            .putString("sentNote", result).apply();
                } else {
                    say(result);
                }
                showSend();
            });
        }).start();
    }

    /** Today's figures for a report, or a plain note when they cannot be true. */
    private String screenTime() {
        if (!usage.plausible) return "Screen time: left out, the numbers look wrong\n";
        return "Reel apps: " + usage.reelMinutes() + " min (limit " + Data.limit(this) + ")\n"
                + "YouTube: " + usage.minutes(Data.YOUTUBE) + " min\n"
                + "Total screen: " + usage.totalMinutes() + " min\n";
    }

    private String numbers() {
        StringBuilder s = new StringBuilder(screenTime())
                .append("Focus guard: ").append(GuardService.running ? "on" : "off").append('\n');
        Track day = Track.load(this, LocalDate.now(), events);
        s.append("Goals: ").append(day.done()).append(" of ").append(day.goals.size()).append(" done\n");
        for (Track.Goal g : day.goals) s.append(g.done ? "[x] " : "[ ] ").append(g.text).append('\n');
        for (int i = 0; i < Track.KEYS.length; i++) {
            s.append(Track.LABELS[i]).append(": ").append(Track.value(i, day.nums[i])).append('\n');
        }
        if (week != null) {
            s.append("Reel minutes, last 7 days:\n");
            for (Data.Day d : week) {
                s.append(new SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).format(new Date(d.start))).append(": ")
                        .append(d.hasData() ? d.usage.reelMinutes() : "no data").append('\n');
            }
        }
        return s.toString();
    }

    // ---- actions ----

    private void toggleGuard() {
        boolean on = !GuardService.running;
        Intent i = new Intent(this, GuardService.class);
        if (on) startForegroundService(i);
        else stopService(i);
        GuardService.running = on;
        Data.prefs(this).edit().putBoolean("guard", on).apply();
        updatePage();
    }

    private void askLimit() {
        int now = Data.limit(this);
        LinearLayout body = Ui.column(this);
        TextView value = Ui.text(this, now + " min", 44, Ui.primary, false);
        value.setGravity(Gravity.CENTER);
        body.addView(value);
        SeekBar bar = new SeekBar(this);
        bar.setMax(Math.max(180, now) / 5 - 1);
        bar.setProgress(Math.max(0, Math.round(now / 5f) - 1));
        bar.setProgressTintList(ColorStateList.valueOf(Ui.primary));
        bar.setThumbTintList(ColorStateList.valueOf(Ui.primary));
        bar.setContentDescription("Daily reel limit");
        int[] chosen = {now};
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar b, int progress, boolean fromUser) {
                chosen[0] = (progress + 1) * 5;
                value.setText(chosen[0] + " min");
                if (fromUser) b.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            }

            @Override
            public void onStartTrackingTouch(SeekBar b) { }

            @Override
            public void onStopTrackingTouch(SeekBar b) { }
        });
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(48));
        p.topMargin = dp(8);
        body.addView(bar, p);
        Ui.sheet(this, "Daily reel limit", body, "Save", () -> {
            Data.prefs(this).edit().putInt("limit", chosen[0]).apply();
            showPage(false);
            return true;
        });
    }

    private String reelNames() {
        List<String> names = Data.reelApps(this).stream().map(p -> Data.appName(this, p)).sorted()
                .collect(Collectors.toList());
        return names.isEmpty() ? "None chosen" : String.join(", ", names);
    }

    /** Lets the user pick which installed apps count toward the reel limit. */
    private void askReels() {
        Set<String> chosen = Data.reelApps(this);
        Map<String, String> apps = new LinkedHashMap<>();
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo r : getPackageManager().queryIntentActivities(launcher, 0)) {
            String pkg = r.activityInfo.packageName;
            if (!pkg.equals(getPackageName())) apps.put(pkg, r.loadLabel(getPackageManager()).toString());
        }
        for (String pkg : chosen) apps.putIfAbsent(pkg, Data.appName(this, pkg));
        List<Map.Entry<String, String>> sorted = new ArrayList<>(apps.entrySet());
        sorted.sort((a, b) -> {
            boolean ca = chosen.contains(a.getKey()), cb = chosen.contains(b.getKey());
            if (ca != cb) return ca ? -1 : 1;
            return a.getValue().compareToIgnoreCase(b.getValue());
        });

        LinearLayout list = Ui.column(this);
        Set<String> picked = new HashSet<>(chosen);
        for (Map.Entry<String, String> app : sorted) {
            CheckBox box = new CheckBox(this);
            box.setText(app.getValue());
            box.setTextSize(16);
            box.setTextColor(Ui.ink);
            box.setButtonTintList(ColorStateList.valueOf(Ui.primary));
            box.setMinHeight(dp(48));
            box.setChecked(picked.contains(app.getKey()));
            box.setOnCheckedChangeListener((b, on) -> {
                if (on) picked.add(app.getKey());
                else picked.remove(app.getKey());
            });
            list.addView(box);
        }
        ScrollView frame = new ScrollView(this);
        frame.addView(list);
        LinearLayout body = Ui.column(this);
        body.addView(text("Time in these apps counts toward your daily limit, and the focus guard watches them.",
                14, Ui.muted));
        body.addView(frame, new LinearLayout.LayoutParams(-1, Math.min(dp(360),
                getResources().getDisplayMetrics().heightPixels / 2)));
        Ui.sheet(this, "Apps that count as reels", body, "Save", () -> {
            if (picked.isEmpty()) {
                say("Pick at least one app");
                return false;
            }
            Data.setReelApps(this, picked);
            usage = null;
            week = null;
            showPage(false);
            read(true);
            return true;
        });
    }

    private void askExam() {
        String saved = Data.prefs(this).getString("exam", "");
        LocalDate start = saved.isEmpty() ? LocalDate.now() : LocalDate.parse(saved);
        Ui.show(new DatePickerDialog(this, (picker, y, m, d) -> {
            Data.prefs(this).edit().putString("exam", LocalDate.of(y, m + 1, d).toString()).apply();
            showPage(false);
        }, start.getYear(), start.getMonthValue() - 1, start.getDayOfMonth()));
    }

    // ---- updates ----

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        installStatus(intent);
    }

    private void installStatus(Intent intent) {
        if (!Updater.ACTION_STATUS.equals(intent.getAction())) return;
        updating = false;
        int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirm = null;
            try {
                confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT);
                if (confirm != null && !carriesNothing(confirm)) confirm = null;
            } catch (RuntimeException e) {
                Log.w("Mentor", "Unreadable install prompt", e); // not from Android
                confirm = null;
            }
            updateNote = confirm == null ? "The install prompt could not open. Try again." : "Confirm the install to finish";
            if (confirm != null) open(confirm);
        } else if (status == PackageInstaller.STATUS_FAILURE_ABORTED) {
            updateNote = "Update cancelled";
        } else if (status != PackageInstaller.STATUS_SUCCESS) {
            updateNote = "Not installed: " + intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
        }
        showUpdate();
    }

    /**
     * Any app can send this screen an intent, so the one inside must not reach private screens or
     * lend out this app's access. Android's own install prompt carries only a session number.
     */
    private boolean carriesNothing(Intent i) {
        i.removeFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
        boolean own = getPackageName().equals(i.getPackage())
                || i.getComponent() != null && getPackageName().equals(i.getComponent().getPackageName());
        return !own && i.getData() == null && i.getClipData() == null && i.getSelector() == null
                && !i.hasExtra(Intent.EXTRA_STREAM) && !i.hasExtra(Intent.EXTRA_INTENT);
    }

    private void checkForUpdate() {
        note("Checking for updates…");
        new Thread(() -> {
            try {
                long v = Updater.latestVersion();
                handler.post(() -> {
                    latest = v;
                    note(v > Updater.installedVersion(this) ? "Tap to install the new version" : "Up to date");
                });
            } catch (IOException | NumberFormatException e) {
                Log.w("Mentor", "Update check failed", e);
                handler.post(() -> note("Could not check. Is the internet on?"));
            }
        }).start();
    }

    private void startUpdate() {
        if (updating) return;
        updating = true;
        note("Downloading…");
        new Thread(() -> {
            try {
                Updater.install(this);
            } catch (IOException | RuntimeException e) {
                Log.w("Mentor", "Update failed", e);
                handler.post(() -> {
                    updating = false;
                    note("Update failed: " + e.getMessage());
                });
            }
        }).start();
    }

    private void note(String message) {
        updateNote = message;
        showUpdate();
    }
}
