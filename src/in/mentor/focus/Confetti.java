package in.mentor.focus;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;
import android.view.ViewGroup;

import java.util.Random;

/** One short burst over the whole screen. It never takes touches and removes itself. */
final class Confetti extends View {
    private static final int COUNT = 70;
    private static final int[] COLORS = {0xFF7C3AED, 0xFFDB2777, 0xFFFB7185, 0xFFFFC56B, 0xFF2DD4BF};
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] speedX = new float[COUNT], speedY = new float[COUNT], spin = new float[COUNT];
    private float t;

    private Confetti(Context c) {
        super(c);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        Random r = new Random();
        for (int i = 0; i < COUNT; i++) {
            speedX[i] = r.nextFloat() * 1.6f - .8f;
            speedY[i] = .5f + r.nextFloat() * .9f;
            spin[i] = r.nextFloat() * 1080 - 540;
        }
    }

    static void burst(Activity a) {
        if (!ValueAnimator.areAnimatorsEnabled()) return; // the user asked for less motion
        ViewGroup screen = a.findViewById(android.R.id.content);
        Confetti v = new Confetti(a);
        screen.addView(v, new ViewGroup.LayoutParams(-1, -1));
        ValueAnimator m = ValueAnimator.ofFloat(0, 1);
        m.setDuration(1700);
        m.setInterpolator(null); // steady clock; the path below does the easing
        m.addUpdateListener(x -> {
            v.t = (float) x.getAnimatedValue();
            v.invalidate();
        });
        m.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator x) {
                v.post(() -> screen.removeView(v));
            }
        });
        m.start();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth(), h = getHeight(), size = Ui.dp(getContext(), 5);
        for (int i = 0; i < COUNT; i++) {
            float x = w / 2 + speedX[i] * w * t, y = h * .55f - speedY[i] * h * t + 1.5f * h * t * t;
            paint.setColor(COLORS[i % COLORS.length]);
            paint.setAlpha(Math.round(255 * Math.min(1, (1 - t) * 3)));
            canvas.save();
            canvas.rotate(spin[i] * t, x, y);
            canvas.drawRect(x - size, y - size / 2, x + size, y + size / 2, paint);
            canvas.restore();
        }
    }
}
