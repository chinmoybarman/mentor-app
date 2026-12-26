package in.mentor.focus;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

/** Animated progress ring. Tapping it switches between minutes used and minutes left. */
final class RingView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();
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

    void set(long minutes, int limit) {
        if (this.minutes == minutes && this.limit == limit) return;
        this.minutes = minutes;
        this.limit = limit;
        describe();
        if (motion != null) motion.cancel();
        motion = ValueAnimator.ofFloat(shown, minutes);
        motion.setDuration(900);
        motion.setInterpolator(Ui.EASE);
        motion.addUpdateListener(a -> {
            shown = (float) a.getAnimatedValue();
            invalidate();
        });
        motion.start();
    }

    private void describe() {
        setContentDescription(left ? remaining(minutes) + " reel minutes left. Tap for minutes used."
                : minutes + " of " + limit + " reel minutes used. Tap for minutes left.");
    }

    private long remaining(float used) {
        return Math.max(0, limit - Math.round(used));
    }

    @Override
    protected void onMeasure(int width, int height) {
        setMeasuredDimension(MeasureSpec.getSize(width), Ui.dp(getContext(), 236));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        Context c = getContext();
        float stroke = Ui.dp(c, 20);
        float r = (Math.min(getWidth(), getHeight()) - stroke) / 2f;
        float x = getWidth() / 2f, y = getHeight() / 2f;
        oval.set(x - r, y - r, x + r, y + r);
        int color = Ui.level(shown, limit);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(stroke);
        paint.setColor(Ui.high);
        canvas.drawCircle(x, y, r, paint);
        if (shown > 0) {
            paint.setColor(color);
            canvas.drawArc(oval, -90, 360f * Math.min(shown, limit) / limit, false, paint);
        }

        paint.setStyle(Paint.Style.FILL);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setColor(Ui.ink);
        paint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        paint.setTextSize(Ui.dp(c, 64));
        canvas.drawText(String.valueOf(left ? remaining(shown) : Math.round(shown)),
                x, y + Ui.dp(c, 14), paint);
        paint.setColor(Ui.muted);
        paint.setTypeface(Ui.medium());
        paint.setTextSize(Ui.dp(c, 14));
        canvas.drawText(left ? "reel min left" : "of " + limit + " reel min", x, y + Ui.dp(c, 42), paint);
    }
}
