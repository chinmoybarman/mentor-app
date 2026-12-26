package in.mentor.focus;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

/** Circular progress toward the daily reel limit. */
final class RingView extends View {
    private final long minutes;
    private final int limit;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    RingView(Context c, long minutes, int limit) {
        super(c);
        this.minutes = minutes;
        this.limit = limit;
        setContentDescription(minutes + " of " + limit + " reel minutes used");
    }

    @Override
    protected void onMeasure(int width, int height) {
        setMeasuredDimension(MeasureSpec.getSize(width), Ui.dp(getContext(), 220));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float stroke = Ui.dp(getContext(), 16);
        float r = (Math.min(getWidth(), getHeight()) - stroke) / 2f;
        float x = getWidth() / 2f, y = getHeight() / 2f;
        RectF oval = new RectF(x - r, y - r, x + r, y + r);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(stroke);
        paint.setColor(Ui.RAISED);
        canvas.drawArc(oval, 0, 360, false, paint);
        if (minutes > 0) {
            paint.setColor(Ui.level(minutes, limit));
            canvas.drawArc(oval, -90, 360f * Math.min(minutes, limit) / limit, false, paint);
        }

        paint.setStyle(Paint.Style.FILL);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setColor(Ui.INK);
        paint.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        paint.setTextSize(Ui.dp(getContext(), 60));
        canvas.drawText(String.valueOf(minutes), x, y + Ui.dp(getContext(), 10), paint);
        paint.setColor(Ui.MUTED);
        paint.setTypeface(Typeface.DEFAULT);
        paint.setTextSize(Ui.dp(getContext(), 14));
        canvas.drawText("of " + limit + " reel min", x, y + Ui.dp(getContext(), 38), paint);
    }
}
