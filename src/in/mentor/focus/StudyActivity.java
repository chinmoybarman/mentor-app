package in.mentor.focus;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Full-screen page shown over a reel app during a study block. */
public class StudyActivity extends Activity {
    private static final long SNOOZE_MS = 5 * 60 * 1000;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(Ui.BG);
        int pad = Math.round(32 * getResources().getDisplayMetrics().density);
        root.setPadding(pad, pad, pad, pad);
        root.addView(text("This is study time.", 28));
        root.addView(text(getIntent().getStringExtra("event"), 16));

        root.addView(Ui.button(this, "Close and go back to work", true, this::goHome), Ui.top(this, 12));
        root.addView(Ui.button(this, "I need 5 minutes", false, () -> {
            Data.prefs(this).edit()
                    .putLong("snoozeUntil", System.currentTimeMillis() + SNOOZE_MS).apply();
            finish();
        }), Ui.top(this, 10));
        setContentView(root);
    }

    private TextView text(String s, int sp) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(0xFFEAF0F6);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, 0, 0, sp);
        return t;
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
