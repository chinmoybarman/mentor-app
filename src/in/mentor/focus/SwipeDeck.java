package in.mentor.focus;

import android.content.Context;
import android.graphics.Rect;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/** Goal cards: swipe right when done, left for later. The buttons do the same without a swipe. */
final class SwipeDeck extends LinearLayout {
    private final Deck<Track.Goal> deck;
    private final Consumer<Track.Goal> onDone;
    private final FrameLayout pile;
    private final Button later, did;
    private View card;
    private TextView yes, no;
    private float downX, downY;
    private boolean dragging, leaving;

    SwipeDeck(Context c, List<Track.Goal> goals, Consumer<Track.Goal> onDone) {
        super(c);
        this.onDone = onDone;
        deck = new Deck<>(goals);
        setOrientation(VERTICAL);
        setClipChildren(false);
        pile = new FrameLayout(c);
        pile.setClipChildren(false);
        addView(pile, new LayoutParams(-1, -2));
        LinearLayout buttons = Ui.row(c);
        later = Ui.button(c, "Later", false, () -> leave(false));
        did = Ui.button(c, "Did it", true, () -> leave(true));
        buttons.addView(later, new LayoutParams(0, -2, 1));
        LayoutParams p = new LayoutParams(0, -2, 1);
        p.leftMargin = Ui.dp(c, 10);
        buttons.addView(did, p);
        addView(buttons, Ui.top(c, 12));
        deal();
    }

    private void deal() {
        Context c = getContext();
        pile.removeAllViews();
        leaving = dragging = false;
        Track.Goal goal = deck.top();
        if (goal == null) return;
        later.setVisibility(deck.size() > 1 ? VISIBLE : GONE); // the last card has nothing to wait behind
        later.setContentDescription("Later: " + goal.text);
        did.setContentDescription("Did it: " + goal.text);
        if (deck.size() > 1) {
            View under = new View(c);
            under.setBackground(Ui.round(c, Ui.high, 28));
            under.setScaleX(.92f);
            under.setTranslationY(Ui.dp(c, 8));
            pile.addView(under, new FrameLayout.LayoutParams(-1, -1));
        }
        LinearLayout top = Ui.column(c);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setMinimumHeight(Ui.dp(c, 190));
        int pad = Ui.dp(c, 24);
        top.setPadding(pad, pad, pad, pad);
        top.setBackground(Ui.glow(c, 28));
        LinearLayout stamps = Ui.row(c);
        no = Ui.text(c, "LATER", 18, 0xFFFFFFFF, true);
        yes = Ui.text(c, "DONE", 18, 0xFFFFFFFF, true);
        yes.setGravity(Gravity.END);
        no.setAlpha(0);
        yes.setAlpha(0);
        no.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        yes.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        // The card moves right for done, so its stamp sits on the left edge that stays in view.
        stamps.addView(yes, new LayoutParams(-2, -2));
        stamps.addView(new View(c), new LayoutParams(0, 1, 1));
        stamps.addView(no, new LayoutParams(-2, -2));
        top.addView(stamps);
        TextView text = Ui.text(c, goal.text, 24, 0xFFFFFFFF, true);
        top.addView(text, Ui.top(c, 12));
        top.addView(Ui.text(c, deck.size() == 1 ? "Last one" : deck.size() + " left", 14, 0xFFFFFFFF, false),
                Ui.top(c, 12));
        top.setOnTouchListener((v, e) -> touch(e));
        // Near the screen edge a swipe must move the card, not trigger Android's back gesture.
        top.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) ->
                v.setSystemGestureExclusionRects(Collections.singletonList(new Rect(0, 0, r - l, b - t))));
        card = top;
        pile.addView(top, new FrameLayout.LayoutParams(-1, -2));
        top.setScaleX(.94f);
        top.setScaleY(.94f);
        top.animate().scaleX(1).scaleY(1).setDuration(320).setInterpolator(Ui.SPRING).start();
    }

    private void nextCard() {
        deal();
        if (deck.top() != null) announceForAccessibility(deck.top().text);
    }

    private boolean touch(MotionEvent e) {
        if (leaving) return true;
        float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getRawX();
                downY = e.getRawY();
                dragging = false;
                break;
            case MotionEvent.ACTION_MOVE:
                if (!dragging && Math.abs(dx) > ViewConfiguration.get(getContext()).getScaledTouchSlop()
                        && Math.abs(dx) > Math.abs(dy)) {
                    dragging = true;
                    getParent().requestDisallowInterceptTouchEvent(true); // sideways is ours, up and down scrolls
                }
                if (dragging) move(dx);
                break;
            case MotionEvent.ACTION_UP:
                if (dragging && Math.abs(dx) > getWidth() * .3f) leave(dx > 0);
                else back();
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                back();
                downX = Float.NaN; // a second finger ends the swipe until the next touch
                break;
            case MotionEvent.ACTION_CANCEL:
                back();
                break;
            default:
        }
        return true;
    }

    private void move(float dx) {
        float share = dx / Math.max(1, getWidth());
        card.setTranslationX(dx);
        card.setRotation(share * 14);
        yes.setAlpha(Math.max(0, Math.min(1, share * 3.3f)));
        no.setAlpha(Math.max(0, Math.min(1, -share * 3.3f)));
    }

    private void back() {
        dragging = false;
        yes.setAlpha(0);
        no.setAlpha(0);
        card.animate().translationX(0).rotation(0).setDuration(320).setInterpolator(Ui.SPRING).start();
    }

    private void leave(boolean done) {
        if (leaving || deck.top() == null) return;
        if (!done && deck.size() == 1) {
            back();
            return;
        }
        leaving = true;
        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        (done ? yes : no).setAlpha(1);
        // Saved at once, so closing the app mid-animation loses nothing.
        Track.Goal goal = done ? deck.done() : null;
        if (!done) deck.later();
        card.animate().translationX((done ? 1.4f : -1.4f) * Math.max(1, getWidth())).rotation(done ? 18 : -18)
                .setDuration(260).setInterpolator(Ui.EASE).withEndAction(this::nextCard).start();
        if (goal != null) onDone.accept(goal);
    }
}
