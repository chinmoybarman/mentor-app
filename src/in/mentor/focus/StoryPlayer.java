package in.mentor.focus;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Dialog;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/** Full-screen stories about your own day. They end: there is no feed to fall into. */
final class StoryPlayer extends FrameLayout {
    private static final long PAGE_MS = 5000;

    static final class Page {
        final String emoji, big, line;

        Page(String emoji, String big, String line) {
            this.emoji = emoji;
            this.big = big;
            this.line = line;
        }
    }

    private final List<Page> pages;
    private final Runnable close;
    private final View[] bars;
    private final TextView emoji, big, line;
    private final boolean auto;
    private ValueAnimator motion;
    private int at;
    private float touchX;
    private boolean held;

    static void open(Activity a, List<Page> pages, int start) {
        Dialog d = new Dialog(a, android.R.style.Theme_Black_NoTitleBar);
        d.setContentView(new StoryPlayer(a, pages, start, d::dismiss));
        Ui.show(d);
    }

    private StoryPlayer(Activity a, List<Page> pages, int start, Runnable close) {
        super(a);
        this.pages = pages;
        this.close = close;
        // Timed pages would run away from a screen reader, or jump when motion is off.
        auto = ValueAnimator.areAnimatorsEnabled()
                && !a.getSystemService(AccessibilityManager.class).isTouchExplorationEnabled();
        setBackground(Ui.glow(a, 0));

        LinearLayout words = Ui.column(a);
        words.setGravity(Gravity.CENTER);
        int pad = Ui.dp(a, 32);
        words.setPadding(pad, pad, pad, pad);
        emoji = centred(a, 72, false);
        big = centred(a, 44, true);
        big.setMaxLines(4);
        big.setEllipsize(TextUtils.TruncateAt.END);
        line = centred(a, 18, false);
        words.addView(emoji);
        words.addView(big, Ui.top(a, 16));
        words.addView(line, Ui.top(a, 12));
        addView(words, new LayoutParams(-1, -1));

        LinearLayout top = Ui.column(a);
        top.setPadding(Ui.dp(a, 12), Ui.dp(a, 12), Ui.dp(a, 12), 0);
        LinearLayout row = Ui.row(a);
        bars = new View[pages.size()];
        for (int i = 0; i < bars.length; i++) {
            FrameLayout track = new FrameLayout(a);
            track.setBackground(Ui.round(a, 0x55FFFFFF, 2));
            bars[i] = new View(a);
            bars[i].setBackground(Ui.round(a, 0xFFFFFFFF, 2));
            bars[i].setPivotX(0);
            track.addView(bars[i], new LayoutParams(-1, -1));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, Ui.dp(a, 4), 1);
            if (i > 0) p.leftMargin = Ui.dp(a, 4);
            row.addView(track, p);
        }
        top.addView(row);
        ImageView x = Ui.icon(a, R.drawable.ic_close, 0xFFFFFFFF);
        int inner = Ui.dp(a, 12);
        x.setPadding(inner, inner, inner, inner);
        x.setContentDescription("Close");
        Ui.tap(x, close);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(Ui.dp(a, 48), Ui.dp(a, 48));
        p.gravity = Gravity.END;
        p.topMargin = Ui.dp(a, 4);
        top.addView(x, p);
        addView(top, new LayoutParams(-1, -2));

        setOnClickListener(v -> {
            if (held) return; // letting go after a pause is not a tap
            if (touchX > 0 && touchX < getWidth() / 3f) show(Math.max(0, at - 1));
            else next();
        });
        show(Math.max(0, Math.min(start, pages.size() - 1)));
    }

    private static TextView centred(Activity a, int sp, boolean bold) {
        TextView t = Ui.text(a, "", sp, 0xFFFFFFFF, bold);
        t.setGravity(Gravity.CENTER);
        return t;
    }

    private void next() {
        if (at + 1 < pages.size()) {
            show(at + 1);
        } else {
            stop();
            close.run();
        }
    }

    private void show(int index) {
        stop();
        at = index;
        Page p = pages.get(index);
        emoji.setText(p.emoji);
        big.setText(p.big);
        line.setText(p.line);
        setContentDescription(p.big + ". " + p.line + " Story " + (index + 1) + " of " + pages.size());
        for (int i = 0; i < bars.length; i++) bars[i].setScaleX(i < index || !auto && i == index ? 1 : 0);
        emoji.setScaleX(.4f);
        emoji.setScaleY(.4f);
        emoji.animate().scaleX(1).scaleY(1).setDuration(420).setInterpolator(Ui.SPRING).start();
        if (!auto) return;
        ValueAnimator m = ValueAnimator.ofFloat(0, 1);
        m.setDuration(PAGE_MS);
        m.setInterpolator(null);
        m.addUpdateListener(v -> bars[index].setScaleX((float) v.getAnimatedValue()));
        m.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator v) {
                if (v == motion) next(); // a cancelled page is no longer the current one
            }
        });
        motion = m;
        m.start();
    }

    private void stop() {
        ValueAnimator m = motion;
        motion = null;
        if (m != null) m.cancel();
    }

    /** Holding a finger down pauses the story. */
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int a = e.getActionMasked();
        if (a == MotionEvent.ACTION_DOWN) {
            touchX = e.getX();
            held = false;
            if (motion != null) motion.pause();
        } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
            held = e.getEventTime() - e.getDownTime() > 400;
            if (motion != null) motion.resume();
        }
        return super.onTouchEvent(e);
    }

    @Override
    protected void onDetachedFromWindow() {
        stop();
        super.onDetachedFromWindow();
    }
}
