package in.mentor.focus;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.function.IntConsumer;

/** Seven days of reel minutes, oldest on the left. Tap a bar to select that day. */
final class ChartView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF bar = new RectF();
    private final IntConsumer onSelect;
    private Data.Day[] days = {};
    private int limit = 1, selected;
    private float grow, touchX;

    ChartView(Context c, IntConsumer onSelect) {
        super(c);
        this.onSelect = onSelect;
        setClickable(true);
    }

    /** Days are newest first. */
    void set(Data.Day[] days, int limit, int selected) {
        this.days = days;
        this.limit = limit;
        this.selected = selected;
        StringBuilder say = new StringBuilder("Reel minutes by day.");
        for (int i = days.length - 1; i >= 0; i--) {
            say.append(' ').append(label(i)).append(": ")
                    .append(days[i].hasData() ? days[i].usage.reelMinutes() + "." : "no data.");
        }
        setContentDescription(say);
        invalidate();
    }

    void animateIn() {
        ValueAnimator a = ValueAnimator.ofFloat(0, 1);
        a.setDuration(700);
        a.setInterpolator(Ui.EASE);
        a.addUpdateListener(v -> {
            grow = (float) v.getAnimatedValue();
            invalidate();
        });
        a.start();
    }

    private String label(int i) {
        return i == 0 ? "Today" : new SimpleDateFormat("EEE", Locale.ENGLISH).format(new Date(days[i].start));
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) touchX = e.getX();
        return super.onTouchEvent(e);
    }

    @Override
    public boolean performClick() {
        super.performClick();
        if (days.length == 0) return true;
        if (touchX == 0) { // a screen reader gives no position, so step through the days
            onSelect.accept((selected + 1) % days.length);
            announceForAccessibility(label(selected) + " selected");
            return true;
        }
        int column = (int) (touchX / (getWidth() / (float) days.length));
        int next = days.length - 1 - Math.max(0, Math.min(days.length - 1, column));
        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        selected = next;
        invalidate();
        onSelect.accept(next);
        touchX = 0;
        return true;
    }

    @Override
    protected void onMeasure(int width, int height) {
        setMeasuredDimension(MeasureSpec.getSize(width), Ui.dp(getContext(), 230));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (days.length == 0) return;
        Context c = getContext();
        float base = getHeight() - Ui.dp(c, 34), height = base - Ui.dp(c, 24);
        float slot = getWidth() / (float) days.length, half = Math.min(slot * .34f, Ui.dp(c, 18));
        long max = limit;
        for (Data.Day d : days) if (d.hasData()) max = Math.max(max, d.usage.reelMinutes());

        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Ui.medium());
        paint.setTextSize(Ui.dp(c, 12));
        for (int i = 0; i < days.length; i++) {
            float x = slot * (days.length - 1 - i) + slot / 2;
            boolean on = i == selected;
            long v = days[i].usage.reelMinutes();
            paint.setStyle(Paint.Style.FILL);
            if (days[i].hasData()) {
                float top = base - Math.max(Ui.dp(c, 6), height * v / max * grow);
                int color = Ui.level(v, limit);
                paint.setColor(on ? color : Ui.mix(Ui.card, color, .45f));
                bar.set(x - half, top, x + half, base);
                canvas.drawRoundRect(bar, Ui.dp(c, 10), Ui.dp(c, 10), paint);
                paint.setColor(on ? Ui.ink : Ui.muted);
                canvas.drawText(String.valueOf(v), x, top - Ui.dp(c, 6), paint);
            }
            if (on) {
                paint.setColor(Ui.tonal);
                bar.set(x - slot * .47f, base + Ui.dp(c, 8), x + slot * .47f, getHeight());
                canvas.drawRoundRect(bar, Ui.dp(c, 13), Ui.dp(c, 13), paint);
            }
            paint.setColor(on ? Ui.onTonal : Ui.muted);
            canvas.drawText(label(i), x, getHeight() - Ui.dp(c, 9), paint);
        }

        float y = base - height * limit / max;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Ui.dp(c, 1.5f));
        paint.setColor(Ui.muted);
        paint.setPathEffect(new DashPathEffect(new float[]{Ui.dp(c, 5), Ui.dp(c, 5)}, 0));
        canvas.drawLine(0, y, getWidth(), y, paint);
        paint.setPathEffect(null);
    }
}
