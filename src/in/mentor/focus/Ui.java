package in.mentor.focus;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Colours and small view builders shared by the screens. */
final class Ui {
    static final int BG = 0xFF0B1015, CARD = 0xFF141C25, RAISED = 0xFF202B37, INK = 0xFFEDF2F7,
            MUTED = 0xFF8C9CAD, ACCENT = 0xFF4CD3B0, AMBER = 0xFFFFC15E, OVER = 0xFFFF7A66,
            ON_ACCENT = 0xFF05221B;

    /** Green while comfortable, amber near the limit, coral once over it. */
    static int level(long minutes, int limit) {
        if (minutes >= limit) return OVER;
        return minutes * 4 >= limit * 3L ? AMBER : ACCENT;
    }

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static TextView text(Context c, String s, int sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setPadding(0, dp(c, 2), 0, dp(c, 2));
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    static GradientDrawable round(Context c, int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(c, radius));
        return d;
    }

    static LinearLayout.LayoutParams top(Context c, int margin) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(c, margin);
        return p;
    }

    static Button button(Context c, String label, boolean primary, Runnable action) {
        Button b = new Button(c);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        b.setTextColor(primary ? ON_ACCENT : INK);
        b.setStateListAnimator(null);
        b.setMinHeight(dp(c, 50));
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF),
                round(c, primary ? ACCENT : RAISED, 14), null));
        b.setOnClickListener(v -> action.run());
        return b;
    }
}
