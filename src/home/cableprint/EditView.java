package home.cableprint;

import android.animation.ValueAnimator;
import android.graphics.*;
import android.view.*;
import android.view.animation.DecelerateInterpolator;

/** The page being edited, with a crop frame you can drag by its corners, edges or middle. */
final class EditView extends View {
    static final int CROP = 0, LOOK = 1, COVER = 2;
    private final Ui ui; private final Bitmap src; private final int w, h; private final Runnable changed;
    Edit e; int mode = CROP; float ratio; int coverColour;
    private float cx, cy, scale = 1, px, py, sx, sy; private boolean placed, touching; private int grab; private RectF f;
    private final Paint pic = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG), p = new Paint(Paint.ANTI_ALIAS_FLAG); private final ScaleGestureDetector pinch; private ValueAnimator move; private boolean pinching;

    EditView(Ui ui, Bitmap small, int w, int h, Edit e, Runnable changed) {
        super(ui.c); this.ui = ui; src = small; this.w = w; this.h = h; this.e = e; this.changed = changed; f = e.frame(w, h); setContentDescription("Page preview");
        pinch = new ScaleGestureDetector(ui.c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector d) { if (mode != CROP) return false; pinching = true; float k = 1 / d.getScaleFactor(), a = f.width() * k / 2, b = f.height() * k / 2; RectF l = EditView.this.e.limits(EditView.this.w, EditView.this.h); float z = Math.min(1, Math.min(l.width() / 2 / a, l.height() / 2 / b)); a *= z; b *= z; if (Math.min(a, b) < 60) return true; f.set(f.centerX() - a, f.centerY() - b, f.centerX() + a, f.centerY() + b); inside(l); fit(false); keep(); return true; }
        });
    }
    /** Call after changing the edit from outside. */
    void sync(boolean glide) { f = e.frame(w, h); if (e.crop != null) { inside(e.limits(w, h)); e.crop = new RectF(f); } fit(glide); invalidate(); }
    private void keep() { e.crop = new RectF(f); RectF o = Edit.full(w, h, e.quarter); if (Math.abs(f.left - o.left) + Math.abs(f.top - o.top) + Math.abs(f.right - o.right) + Math.abs(f.bottom - o.bottom) < 6) e.crop = null; changed.run(); invalidate(); }
    private void inside(RectF l) {
        if (f.width() > l.width()) { f.left = l.left; f.right = l.right; } if (f.height() > l.height()) { f.top = l.top; f.bottom = l.bottom; }
        f.offset(f.left < l.left ? l.left - f.left : f.right > l.right ? l.right - f.right : 0, f.top < l.top ? l.top - f.top : f.bottom > l.bottom ? l.bottom - f.bottom : 0);
    }
    void shape(float r) {
        ratio = r; if (r == 0) return; RectF l = e.limits(w, h); float a = Math.min(f.width(), f.height() * r), b = a / r, x = f.centerX(), y = f.centerY();
        f.set(x - a / 2, y - b / 2, x + a / 2, y + b / 2); inside(l); keep(); fit(true);
    }
    private void fit(boolean glide) {
        if (getWidth() == 0) return; int m = ui.dp(28); float s = Math.min((getWidth() - 2f * m) / f.width(), (getHeight() - 2f * m) / f.height()), x = f.centerX(), y = f.centerY(); if (move != null) move.cancel();
        if (!glide) { scale = s; cx = x; cy = y; invalidate(); return; }
        float s0 = scale, x0 = cx, y0 = cy; move = ValueAnimator.ofFloat(0, 1); move.setDuration(220); move.setInterpolator(new DecelerateInterpolator(2)); move.addUpdateListener(a -> { float t = (float) a.getAnimatedValue(); scale = s0 + (s - s0) * t; cx = x0 + (x - x0) * t; cy = y0 + (y - y0) * t; invalidate(); }); move.start();
    }
    @Override protected void onSizeChanged(int a, int b, int c, int d) { fit(false); }
    private float ax(float x) { return (x - cx) * scale + getWidth() / 2f; } private float ay(float y) { return (y - cy) * scale + getHeight() / 2f; }
    private float bx(float x) { return (x - getWidth() / 2f) / scale + cx; } private float by(float y) { return (y - getHeight() / 2f) / scale + cy; }

    @Override protected void onDraw(Canvas c) {
        c.save(); c.translate(getWidth() / 2f, getHeight() / 2f); c.scale(scale, scale); c.translate(-cx, -cy); p.setStyle(Paint.Style.FILL); p.setColor(Color.WHITE); c.drawRect(f, p);
        if (mode != CROP) c.clipRect(f); e.draw(c, src, w, h, pic); c.restore();
        float l = ax(f.left), t = ay(f.top), r = ax(f.right), b = ay(f.bottom);
        if (mode == CROP) {
            p.setColor(Ui.alpha(ui.surface, touching ? 0.6f : 0.82f)); c.drawRect(0, 0, getWidth(), t, p); c.drawRect(0, b, getWidth(), getHeight(), p); c.drawRect(0, t, l, b, p); c.drawRect(r, t, getWidth(), b, p);
            p.setStyle(Paint.Style.STROKE); p.setColor(ui.accent); p.setStrokeWidth(ui.dp(1.5f)); c.drawRect(l, t, r, b, p);
            if (touching) { p.setColor(Ui.alpha(0xFF00606B, 0.45f)); p.setStrokeWidth(ui.dp(1)); int n = 6; for (int i = 1; i < n; i++) { float x = l + (r - l) * i / n, y = t + (b - t) * i / n; c.drawLine(x, t, x, b, p); c.drawLine(l, y, r, y, p); } }
            p.setColor(ui.accent); p.setStrokeWidth(ui.dp(4)); p.setStrokeCap(Paint.Cap.ROUND); float k = ui.dp(20); c.drawLine(l, t, l + k, t, p); c.drawLine(l, t, l, t + k, p); c.drawLine(r, t, r - k, t, p); c.drawLine(r, t, r, t + k, p); c.drawLine(l, b, l + k, b, p); c.drawLine(l, b, l, b - k, p); c.drawLine(r, b, r - k, b, p); c.drawLine(r, b, r, b - k, p);
            float mx = (l + r) / 2, my = (t + b) / 2, q = ui.dp(10); if (ratio == 0) { c.drawLine(mx - q, t, mx + q, t, p); c.drawLine(mx - q, b, mx + q, b, p); c.drawLine(l, my - q, l, my + q, p); c.drawLine(r, my - q, r, my + q, p); } p.setStyle(Paint.Style.FILL);
        } else if (mode == COVER && touching) { p.setStyle(Paint.Style.FILL); p.setColor(coverColour == 0 ? 0xCC000000 : 0xCCFFFFFF); RectF q = box(); c.drawRect(q, p); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(ui.dp(2)); p.setColor(ui.accent); c.drawRect(q, p); p.setStyle(Paint.Style.FILL); }
    }
    private RectF box() { return new RectF(Math.min(sx, px), Math.min(sy, py), Math.max(sx, px), Math.max(sy, py)); }
    void turning(boolean on) { touching = on; invalidate(); }

    @Override public boolean onTouchEvent(MotionEvent m) {
        if (mode == LOOK) return false; if (mode == CROP) pinch.onTouchEvent(m); float x = m.getX(), y = m.getY();
        switch (m.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: if (move != null) move.end(); pinching = false; sx = px = x; sy = py = y; touching = true; if (mode == CROP) grab = near(x, y); invalidate(); return true;
            case MotionEvent.ACTION_POINTER_UP: { int i = m.getActionIndex() == 0 ? 1 : 0; px = m.getX(i); py = m.getY(i); return true; }
            case MotionEvent.ACTION_MOVE:
                if (mode == CROP && !pinching && m.getPointerCount() == 1) drag((x - px) / scale, (y - py) / scale); px = x; py = y; invalidate(); return true;
            case MotionEvent.ACTION_CANCEL: touching = false; if (mode == CROP) fit(true); invalidate(); return true;
            case MotionEvent.ACTION_UP: touching = false; if (mode == COVER) cover(); else fit(true); invalidate(); return true;
        }
        return true;
    }
    /** 1 left, 2 top, 4 right, 8 bottom; 0 is the middle. */
    private int near(float x, float y) {
        float l = ax(f.left), t = ay(f.top), r = ax(f.right), b = ay(f.bottom), k = ui.dp(28); int g = 0;
        if (y > t - k && y < b + k) { if (Math.abs(x - l) < k) g |= 1; else if (Math.abs(x - r) < k) g |= 4; } if (x > l - k && x < r + k) { if (Math.abs(y - t) < k) g |= 2; else if (Math.abs(y - b) < k) g |= 8; }
        return ratio != 0 && Integer.bitCount(g) == 1 ? 0 : g;
    }
    private void drag(float dx, float dy) {
        RectF l = e.limits(w, h); float min = 120;
        if (grab == 0) { f.offset(-dx, -dy); inside(l); cx = f.centerX(); cy = f.centerY(); keep(); return; }
        if (ratio != 0) {
            float a = f.width() + ((grab & 4) != 0 ? dx : -dx), top = (grab & 8) != 0 ? l.bottom - f.top : f.bottom - l.top, side = (grab & 4) != 0 ? l.right - f.left : f.right - l.left;
            a = Math.max(min * Math.max(1, ratio), Math.min(a, Math.min(side, top * ratio))); float b = a / ratio; if ((grab & 4) != 0) f.right = f.left + a; else f.left = f.right - a; if ((grab & 8) != 0) f.bottom = f.top + b; else f.top = f.bottom - b; keep(); return;
        }
        if ((grab & 1) != 0) f.left = Math.max(l.left, Math.min(f.left + dx, f.right - min)); if ((grab & 4) != 0) f.right = Math.min(l.right, Math.max(f.right + dx, f.left + min));
        if ((grab & 2) != 0) f.top = Math.max(l.top, Math.min(f.top + dy, f.bottom - min)); if ((grab & 8) != 0) f.bottom = Math.min(l.bottom, Math.max(f.bottom + dy, f.top + min)); keep();
    }
    private void cover() {
        RectF b = box(); if (b.width() < ui.dp(6) || b.height() < ui.dp(6)) return;
        float[] q = {bx(b.left), by(b.top), bx(b.right), by(b.top), bx(b.right), by(b.bottom), bx(b.left), by(b.bottom)}; Matrix i = new Matrix(); if (!e.matrix(w, h).invert(i)) return; i.mapPoints(q);
        float[] v = new float[9]; v[0] = coverColour; System.arraycopy(q, 0, v, 1, 8); e.covers.add(v); Ui.tick(this); changed.run();
    }
}