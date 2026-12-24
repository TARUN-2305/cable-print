package home.cableprint;

import android.graphics.*;
import android.view.*;

/** Straighten dial: drag sideways, one tick per degree, rests at zero. */
final class DialView extends View {
    interface Turned { void to(float deg, boolean done); }
    static final float MAX = 45;
    private final Ui ui; private final Turned out; private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); private float value, raw, last;
    DialView(Ui ui, Turned out) { super(ui.c); this.ui = ui; this.out = out; setContentDescription("Straighten dial"); }
    void set(float v) { value = Math.max(-MAX, Math.min(MAX, v)); invalidate(); }
    @Override protected void onMeasure(int w, int h) { setMeasuredDimension(MeasureSpec.getSize(w), ui.dp(56)); }
    @Override protected void onDraw(Canvas c) {
        float mid = getWidth() / 2f, step = ui.dp(9), y = ui.dp(20);
        for (int d = (int) -MAX; d <= MAX; d++) {
            float x = mid + (d - value) * step; if (x < 0 || x > getWidth()) continue;
            float fade = 1 - Math.abs(x - mid) / mid; boolean big = d % 5 == 0; p.setColor(Ui.alpha(d == 0 ? ui.accent : ui.ink, Math.max(0.12f, fade) * (big ? 1 : 0.6f))); p.setStrokeWidth(ui.dp(big ? 2 : 1)); c.drawLine(x, y, x, y + ui.dp(big ? 20 : 12), p);
        }
        p.setColor(ui.accent); p.setStrokeWidth(ui.dp(3)); p.setStrokeCap(Paint.Cap.ROUND); c.drawLine(mid, ui.dp(12), mid, ui.dp(46), p);
    }
    @Override public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: getParent().requestDisallowInterceptTouchEvent(true); last = e.getX(); raw = value; return true;
            case MotionEvent.ACTION_MOVE:
                raw = Math.max(-MAX, Math.min(MAX, raw - (e.getX() - last) / ui.dp(9))); last = e.getX();
                float v = Math.abs(raw) < 0.35f ? 0 : Math.round(raw * 10) / 10f;
                if ((int) Math.floor(v) != (int) Math.floor(value) || (v == 0 && value != 0)) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                if (v != value) { value = v; invalidate(); out.to(v, false); } return true;
            case MotionEvent.ACTION_UP: case MotionEvent.ACTION_CANCEL: out.to(value, true); return true;
        }
        return false;
    }
}