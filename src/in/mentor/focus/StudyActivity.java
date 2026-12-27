package in.mentor.focus;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Full-screen page shown over a reel app during a study block. */
public class StudyActivity extends Activity {
    private static final long SNOOZE_MS = 5 * 60 * 1000;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Ui.load(this);
        Ui.systemBars(getWindow(), Ui.bg);
        LinearLayout root = Ui.column(this);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(Ui.bg);
        int pad = Ui.dp(this, 32);
        root.setPadding(pad, pad, pad, pad);

        LinearLayout badge = Ui.row(this);
        badge.setGravity(Gravity.CENTER);
        badge.setBackground(Ui.round(this, Ui.tonal, 48));
        int size = Ui.dp(this, 44);
        badge.addView(Ui.icon(this, R.drawable.ic_shield, Ui.onTonal), new LinearLayout.LayoutParams(size, size));
        root.addView(badge, new LinearLayout.LayoutParams(Ui.dp(this, 96), Ui.dp(this, 96)));
        badge.setScaleX(.5f);
        badge.setScaleY(.5f);
        badge.animate().scaleX(1).scaleY(1).setDuration(450).setInterpolator(Ui.EASE).start();

        TextView title = Ui.text(this, "Study time. Lock in \uD83D\uDD12", 28, Ui.ink, false);
        title.setGravity(Gravity.CENTER);
        root.addView(title, Ui.top(this, 28));
        TextView event = Ui.text(this, getIntent().getStringExtra("event"), 16, Ui.muted, false);
        event.setGravity(Gravity.CENTER);
        root.addView(event, Ui.top(this, 8));
        int snoozed = snoozesToday();
        if (snoozed > 0) {
            TextView count = Ui.text(this, snoozed == 1 ? "You've asked for 5 minutes once today."
                    : "You've asked for 5 minutes " + snoozed + " times today.", 14, Ui.amber, true);
            count.setGravity(Gravity.CENTER);
            root.addView(count, Ui.top(this, 16));
        }

        root.addView(Ui.button(this, "Close it and lock in", true, this::goHome), Ui.top(this, 36));
        root.addView(Ui.button(this, "I need 5 minutes", false, () -> {
            Data.prefs(this).edit()
                    .putLong("snoozeUntil", System.currentTimeMillis() + SNOOZE_MS)
                    .putString("snoozeDay", java.time.LocalDate.now().toString())
                    .putInt("snoozeCount", snoozesToday() + 1).apply();
            finish();
        }), Ui.top(this, 10));
        ScrollView scroll = new ScrollView(this); // keeps both buttons reachable on a short screen
        scroll.setBackgroundColor(Ui.bg);
        scroll.setFillViewport(true);
        scroll.addView(root);
        setContentView(scroll);
    }

    /** How often the 5-minute break was taken today. */
    private int snoozesToday() {
        boolean today = java.time.LocalDate.now().toString().equals(Data.prefs(this).getString("snoozeDay", ""));
        return today ? Data.prefs(this).getInt("snoozeCount", 0) : 0;
    }

    private void goHome() {
        startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        finish();
    }

    @Override
    public void onBackPressed() {
        goHome();
    }
}
