package in.mentor.focus;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** Seven days of reel minutes, oldest on the left, with the limit marked. */
final class ChartView extends View {
    private final String[] names;
    private final long[] reels, total;
    private final int limit;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** Arrays are newest first, as they are collected. */
    ChartView(Context c, String[] names, long[] reels, long[] total, int limit) {
        super(c);
        this.names = names;
        this.reels = reels;
        this.total = total;
        this.limit = limit;
        StringBuilder say = new StringBuilder("Reel minutes, last 7 days.");
        for (int i = 0; i < names.length; i++) {
            if (names[i] != null && total[i] > 0) {
                say.append(' ').append(names[i]).append(": ").append(reels[i]).append('.');
            }
        }
        setContentDescription(say);
    }

    @Override
    protected void onMeasure(int width, int height) {
        setMeasuredDimension(MeasureSpec.getSize(width), Ui.dp(getContext(), 200));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        Context c = getContext();
        float labelBottom = Ui.dp(c, 22), labelTop = Ui.dp(c, 18);
        float base = getHeight() - labelBottom, height = base - labelTop;
        long max = limit;
        for (long v : reels) max = Math.max(max, v);
        float slot = getWidth() / (float) reels.length;

        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(Ui.dp(c, 11));
        for (int i = 0; i < reels.length; i++) {
            if (names[i] == null) continue;
            float x = slot * (reels.length - 1 - i) + slot / 2;
            float top = base - Math.max(Ui.dp(c, 3), height * reels[i] / max);
            paint.setStyle(Paint.Style.FILL);
            if (total[i] > 0) {
                paint.setColor(Ui.level(reels[i], limit));
                canvas.drawRoundRect(new RectF(x - slot * .28f, top, x + slot * .28f, base),
                        Ui.dp(c, 6), Ui.dp(c, 6), paint);
                paint.setColor(Ui.INK);
                canvas.drawText(String.valueOf(reels[i]), x, top - Ui.dp(c, 4), paint);
            }
            paint.setColor(Ui.MUTED);
            canvas.drawText(names[i], x, getHeight() - Ui.dp(c, 6), paint);
        }

        float y = base - height * limit / max;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Ui.dp(c, 1));
        paint.setColor(Ui.MUTED);
        paint.setPathEffect(new DashPathEffect(new float[]{Ui.dp(c, 4), Ui.dp(c, 4)}, 0));
        canvas.drawLine(0, y, getWidth(), y, paint);
        paint.setPathEffect(null);
    }
}
