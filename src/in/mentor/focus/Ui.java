package in.mentor.focus;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.Interpolator;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.function.BooleanSupplier;

/** Material You colours, motion and view builders shared by every screen. */
final class Ui {
    static final Interpolator EASE = new PathInterpolator(.2f, 0f, 0f, 1f);
    static final Interpolator SPRING = new OvershootInterpolator(2.2f);

    private static Dialog showing;

    static boolean dark;
    static int bg, card, high, ink, muted, primary, onPrimary, tonal, onTonal, amber, over;

    /** Picks light or dark, and the phone's wallpaper colours on Android 12 and newer. */
    static void load(Context c) {
        dark = (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        amber = dark ? 0xFFFFC56B : 0xFF8A5100;
        over = dark ? 0xFFFFB4AB : 0xFFBA1A1A;
        if (Build.VERSION.SDK_INT >= 31) {
            int n900 = c.getColor(android.R.color.system_neutral1_900);
            int n800 = c.getColor(android.R.color.system_neutral1_800);
            bg = dark ? n900 : c.getColor(android.R.color.system_neutral1_10);
            card = dark ? mix(n900, n800, .45f) : c.getColor(android.R.color.system_neutral1_50);
            high = dark ? mix(n900, c.getColor(android.R.color.system_neutral1_700), .55f)
                    : c.getColor(android.R.color.system_neutral1_100);
            ink = c.getColor(dark ? android.R.color.system_neutral1_100 : android.R.color.system_neutral1_900);
            muted = c.getColor(dark ? android.R.color.system_neutral2_200 : android.R.color.system_neutral2_700);
            primary = c.getColor(dark ? android.R.color.system_accent1_200 : android.R.color.system_accent1_600);
            onPrimary = c.getColor(dark ? android.R.color.system_accent1_800 : android.R.color.system_accent1_0);
            tonal = c.getColor(dark ? android.R.color.system_accent2_700 : android.R.color.system_accent2_100);
            onTonal = c.getColor(dark ? android.R.color.system_accent2_100 : android.R.color.system_accent2_900);
        } else if (dark) {
            bg = 0xFF0F1512; card = 0xFF1B211E; high = 0xFF303633; ink = 0xFFDEE4DF; muted = 0xFFBFC9C2;
            primary = 0xFF84D7B7; onPrimary = 0xFF003828; tonal = 0xFF344C42; onTonal = 0xFFCEE9DB;
        } else {
            bg = 0xFFF5FBF6; card = 0xFFE9EFEA; high = 0xFFDEE4DF; ink = 0xFF171D1A; muted = 0xFF404944;
            primary = 0xFF006C4F; onPrimary = 0xFFFFFFFF; tonal = 0xFFCEE9DB; onTonal = 0xFF092018;
        }
    }

    static int mix(int a, int b, float t) {
        int out = 0xFF;
        for (int shift = 16; shift >= 0; shift -= 8) {
            int x = (a >> shift) & 0xFF, y = (b >> shift) & 0xFF;
            out = (out << 8) | Math.round(x + (y - x) * t);
        }
        return out;
    }

    /** Main colour while comfortable, amber near the limit, red once over it. */
    static int level(float minutes, int limit) {
        if (minutes >= limit) return over;
        return minutes >= limit * .75f ? amber : primary;
    }

    static void systemBars(Window w, int navColor) {
        w.setStatusBarColor(bg);
        w.setNavigationBarColor(navColor);
        w.getDecorView().setSystemUiVisibility(dark ? 0
                : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
    }

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static Typeface medium() {
        return Typeface.create("sans-serif-medium", Typeface.NORMAL);
    }

    static TextView text(Context c, String s, int sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(medium());
        return t;
    }

    static GradientDrawable round(Context c, int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(c, radius));
        return d;
    }

    static RippleDrawable ripple(Context c, int color, int radius) {
        int touch = (ink & 0x00FFFFFF) | 0x1F000000;
        return new RippleDrawable(ColorStateList.valueOf(touch), round(c, color, radius),
                round(c, 0xFFFFFFFF, radius));
    }

    static GradientDrawable outline(Context c, int color, int radius) {
        GradientDrawable d = round(c, 0, radius);
        d.setStroke(dp(c, 2), color);
        return d;
    }

    /** Section heading that sits above a group of rows. */
    static TextView label(Context c, String s) {
        TextView t = text(c, s, 15, primary, true);
        t.setPadding(dp(c, 8), 0, 0, 0);
        return t;
    }

    /** Icon in a soft circle. */
    static View badge(Context c, int res) {
        ImageView v = icon(c, res, onTonal);
        int pad = dp(c, 10);
        v.setPadding(pad, pad, pad, pad);
        v.setBackground(round(c, tonal, 22));
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(c, 44), dp(c, 44)));
        return v;
    }

    /**
     * Turns the children into one grouped list: large corners at the ends, small ones between.
     * A child tagged with a colour keeps that colour.
     */
    static void group(LinearLayout list) {
        Context c = list.getContext();
        int n = list.getChildCount();
        for (int i = 0; i < n; i++) {
            View v = list.getChildAt(i);
            float up = dp(c, i == 0 ? 26 : 6), down = dp(c, i == n - 1 ? 26 : 6);
            float[] corners = {up, up, up, up, down, down, down, down};
            GradientDrawable fill = new GradientDrawable(), mask = new GradientDrawable();
            fill.setColor(v.getTag() instanceof Integer ? (int) v.getTag() : card);
            fill.setCornerRadii(corners);
            mask.setColor(0xFFFFFFFF);
            mask.setCornerRadii(corners);
            v.setBackground(new RippleDrawable(ColorStateList.valueOf((ink & 0x00FFFFFF) | 0x1F000000), fill, mask));
            v.setLayoutParams(top(c, i == 0 ? 0 : 3));
        }
    }

    static LinearLayout.LayoutParams top(Context c, int margin) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(c, margin);
        return p;
    }

    static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    static ImageView icon(Context c, int res, int color) {
        ImageView v = new ImageView(c);
        v.setImageResource(res);
        v.setImageTintList(ColorStateList.valueOf(color));
        return v;
    }

    /** Makes any view respond to touch: it dips when pressed, ticks, then runs the action. */
    static void tap(View v, Runnable action) {
        v.setOnTouchListener((view, e) -> {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) {
                view.animate().scaleX(.97f).scaleY(.97f).setDuration(90).start();
            } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                view.animate().scaleX(1).scaleY(1).setDuration(260).setInterpolator(EASE).start();
            }
            return false;
        });
        v.setOnClickListener(view -> {
            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            action.run();
        });
    }

    static Button button(Context c, String label, boolean filled, Runnable action) {
        Button b = new Button(c);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setTypeface(medium());
        b.setTextColor(filled ? onPrimary : onTonal);
        b.setStateListAnimator(null);
        b.setMinHeight(dp(c, 52));
        b.setPadding(dp(c, 24), 0, dp(c, 24), 0);
        b.setBackground(ripple(c, filled ? primary : tonal, 26));
        tap(b, action);
        return b;
    }

    /** Bottom sheet. The action returns true when the sheet may close. */
    static Dialog sheet(Activity a, String title, View content, String action, BooleanSupplier onAction) {
        Dialog d = new Dialog(a, R.style.Sheet);
        LinearLayout box = column(a);
        int pad = dp(a, 24);
        box.setPadding(pad, dp(a, 12), pad, pad);
        box.setBackground(round(a, card, 32));
        View handle = new View(a);
        handle.setBackground(round(a, high, 2));
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(dp(a, 32), dp(a, 4));
        hp.gravity = Gravity.CENTER_HORIZONTAL;
        box.addView(handle, hp);
        box.addView(text(a, title, 22, ink, false), top(a, 18));
        box.addView(content, top(a, 16));
        box.addView(button(a, action, true, () -> {
            if (onAction.getAsBoolean()) d.dismiss();
        }), top(a, 22));
        box.addView(button(a, "Cancel", false, d::dismiss), top(a, 8));

        LinearLayout margin = column(a);
        margin.setPadding(dp(a, 10), 0, dp(a, 10), dp(a, 10));
        margin.addView(box);
        d.setContentView(margin);
        Window w = d.getWindow();
        w.setGravity(Gravity.BOTTOM);
        w.setLayout(-1, -2);
        w.setDimAmount(.5f);
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        show(d);
        return d;
    }

    /** Shows a dialog that closes again when the app locks or its screen ends. */
    static void show(Dialog d) {
        closeDialog();
        showing = d;
        d.show();
    }

    static void closeDialog() {
        if (showing != null && showing.isShowing()) showing.dismiss();
        showing = null;
    }
}
