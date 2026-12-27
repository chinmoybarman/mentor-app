package in.mentor.focus;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

/** Animated progress ring. Tapping it switches between minutes used and minutes left. */
final class RingView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final int WAVES = 20;
    private final RectF oval = new RectF();
    private final Path wave = new Path();
    private float shown;
    private long minutes = -1;
    private int limit = 1;
    private boolean left;
    private ValueAnimator motion;

    RingView(Context c) {
        super(c);
        Ui.tap(this, () -> {
            left = !left;
            describe();
            invalidate();
        });
    }

    /** Minutes below zero mean unknown. */
    void set(long minutes, int limit) {
        if (this.minutes == minutes && this.limit == limit) return;
        this.minutes = minutes;
        this.limit = limit;
        describe();
        if (motion != null) motion.cancel();
        motion = ValueAnimator.ofFloat(shown, Math.max(0, minutes));
        motion.setDuration(900);
        motion.setInterpolator(Ui.EASE);
        motion.addUpdateListener(a -> {
            shown = (float) a.getAnimatedValue();
            invalidate();
        });
        motion.start();
    }

    private void describe() {
        setContentDescription(minutes < 0 ? "Reel minutes not known" : left ? remaining(minutes) + " reel minutes left. Tap for minutes used."
                : minutes + " of " + limit + " reel minutes used. Tap for minutes left.");
    }

    private long remaining(float used) {
        return Math.max(0, limit - Math.round(used));
    }

    @Override
    protected void onMeasure(int width, int height) {
        setMeasuredDimension(MeasureSpec.getSize(width), Ui.dp(getContext(), 250));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        Context c = getContext();
        float stroke = Ui.dp(c, 12), swing = Ui.dp(c, 4);
        float r = (Math.min(getWidth(), getHeight()) - stroke) / 2f - swing;
        float x = getWidth() / 2f, y = getHeight() / 2f;
        oval.set(x - r, y - r, x + r, y + r);
        float sweep = 360f * Math.min(shown, limit) / limit;

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeWidth(stroke);
        float gap = sweep > 0 ? 12 : 0; // clear space between used and left
        if (sweep + 2 * gap < 360) {
            paint.setColor(Ui.mix(Ui.card, Ui.ink, .14f));
            canvas.drawArc(oval, -90 + sweep + gap, 360 - sweep - 2 * gap, false, paint);
        }
        if (sweep > 0) {
            wave.rewind();
            for (float a = 0; ; a = Math.min(sweep, a + 1.5f)) {
                double at = Math.toRadians(a - 90);
                float d = r + swing * (float) Math.sin(Math.toRadians(a * WAVES));
                float px = x + d * (float) Math.cos(at), py = y + d * (float) Math.sin(at);
                if (a == 0) wave.moveTo(px, py);
                else wave.lineTo(px, py);
                if (a >= sweep) break;
            }
            paint.setColor(Ui.level(shown, limit));
            canvas.drawPath(wave, paint);
        }

        paint.setStyle(Paint.Style.FILL);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setColor(Ui.ink);
        paint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        paint.setTextSize(Ui.dp(c, 72));
        canvas.drawText(minutes < 0 ? "–" : String.valueOf(left ? remaining(shown) : Math.round(shown)),
                x, y + Ui.dp(c, 16), paint);
        paint.setColor(Ui.muted);
        paint.setTypeface(Ui.medium());
        paint.setTextSize(Ui.dp(c, 14));
        canvas.drawText(left ? "reel min left" : "of " + limit + " reel min", x, y + Ui.dp(c, 46), paint);
    }
}
