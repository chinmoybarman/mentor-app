package in.mentor.focus;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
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

/** Colours, motion and view builders shared by every screen. */
final class Ui {
    static final Interpolator EASE = new PathInterpolator(.2f, 0f, 0f, 1f);
    static final Interpolator SPRING = new OvershootInterpolator(2.2f);

    private static Dialog showing;

    static boolean dark;
    static int bg, card, high, ink, muted, primary, onPrimary, tonal, onTonal, good, amber, over;

    /** Picks light or dark colours. */
    static void load(Context c) {
        dark = (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        if (dark) {
            bg = 0xFF000000; card = 0xFF161618; high = 0xFF2A2A2E; ink = 0xFFF5F5F7; muted = 0xFFB4B4BC;
            primary = 0xFFFF8AC2; onPrimary = 0xFF3B0020; tonal = 0xFF3A2140; onTonal = 0xFFFFD8EC;
            good = 0xFF5EEAD4; amber = 0xFFFFC56B; over = 0xFFFFB4AB;
        } else {
            bg = 0xFFFFFFFF; card = 0xFFF4F4F7; high = 0xFFE7E7ED; ink = 0xFF111114; muted = 0xFF55555F;
            primary = 0xFFB8135A; onPrimary = 0xFFFFFFFF; tonal = 0xFFFCE4F0; onTonal = 0xFF5A1038;
            good = 0xFF0F6E66; amber = 0xFF8A5100; over = 0xFFBA1A1A;
        }
    }

    /** The app's gradient. White text is readable on every part of it. */
    static GradientDrawable glow(Context c, int radius) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF7C3AED, 0xFFDB2777, 0xFFD61C46});
        d.setCornerRadius(dp(c, radius));
        return d;
    }

    static RippleDrawable glowRipple(Context c, int radius) {
        return new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), glow(c, radius), round(c, 0xFFFFFFFF, radius));
    }

    /** Runs the gradient through large text. */
    static void shine(TextView t) {
        int[] colors = dark ? new int[]{0xFFC4A1FF, 0xFFFF8AC2, 0xFFFF9AA8} : new int[]{0xFF7C3AED, 0xFFC4206B, 0xFFD61C46};
        t.addOnLayoutChangeListener((v, l, top, r, b, ol, ot, or, ob) -> {
            float width = t.getLayout() == null ? r - l : t.getLayout().getLineWidth(0);
            t.getPaint().setShader(new LinearGradient(0, 0, Math.max(1, width), 0, colors, null, Shader.TileMode.CLAMP));
            t.invalidate();
        });
    }

    static int mix(int a, int b, float t) {
        int out = 0xFF;
        for (int shift = 16; shift >= 0; shift -= 8) {
            int x = (a >> shift) & 0xFF, y = (b >> shift) & 0xFF;
            out = (out << 8) | Math.round(x + (y - x) * t);
        }
        return out;
    }

    /** Green while comfortable, amber near the limit, red once over it. */
    static int level(float minutes, int limit) {
        if (minutes >= limit) return over;
        return minutes >= limit * .75f ? amber : good;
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
        t.setAccessibilityHeading(true);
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
        b.setTextColor(filled ? 0xFFFFFFFF : onTonal);
        b.setStateListAnimator(null);
        b.setMinHeight(dp(c, 52));
        b.setPadding(dp(c, 24), dp(c, 8), dp(c, 24), dp(c, 8));
        b.setBackground(filled ? glowRipple(c, 26) : ripple(c, tonal, 26));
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
