package home.cableprint;

import android.graphics.*;
import java.util.*;
import org.json.*;

/** Changes to one page. The original scan is never altered; this is replayed on top of it. */
final class Edit {
    static final String[] LOOKS = {"Original", "Clean", "Grey", "Black & white"};
    int quarter; float angle; boolean flip;
    /** Crop frame in original dots, measured from the centre after turning. */
    RectF crop;
    int look, bright, contrast;
    /** colour, then four corners in original dots */
    final List<float[]> covers = new ArrayList<>();

    Edit copy() { Edit e = new Edit(); e.quarter = quarter; e.angle = angle; e.flip = flip; e.crop = crop == null ? null : new RectF(crop); e.look = look; e.bright = bright; e.contrast = contrast; for (float[] c : covers) e.covers.add(c.clone()); return e; }
    boolean nothing() { return quarter == 0 && angle == 0 && !flip && crop == null && look == 0 && bright == 0 && contrast == 0 && covers.isEmpty(); }

    static RectF full(int w, int h, int quarter) { float a = (quarter % 2 == 0 ? w : h) / 2f, b = (quarter % 2 == 0 ? h : w) / 2f; return new RectF(-a, -b, a, b); }
    RectF frame(int w, int h) { return crop == null ? full(w, h, quarter) : new RectF(crop); }
    /** The furthest the crop may reach. */
    RectF limits(int w, int h) {
        double r = Math.toRadians(quarter * 90 + angle), c = Math.abs(Math.cos(r)), s = Math.abs(Math.sin(r));
        RectF f = full(w, h, quarter); float a = (float) Math.max(f.right, (w * c + h * s) / 2), b = (float) Math.max(f.bottom, (w * s + h * c) / 2);
        return new RectF(-a, -b, a, b);
    }
    Matrix matrix(int w, int h) { Matrix m = new Matrix(); m.postTranslate(-w / 2f, -h / 2f); if (flip) m.postScale(-1, 1); m.postRotate(quarter * 90 + angle); return m; }

    void turnRight() { quarter = (quarter + 1) % 4; if (crop != null) crop = new RectF(-crop.bottom, crop.left, -crop.top, crop.right); }
    void mirror() { flip = !flip; quarter = (4 - quarter) % 4; angle = -angle; if (crop != null) crop = new RectF(-crop.right, crop.top, -crop.left, crop.bottom); }

    ColorMatrixColorFilter filter() {
        if (look == 0 && bright == 0 && contrast == 0) return null;
        ColorMatrix m = new ColorMatrix();
        if (look >= 2) m.setSaturation(0);
        if (look == 1 || look == 2) m.postConcat(level(255f / 190, -35 * 255f / 190));
        if (look == 3) m.postConcat(level(5, 128 - 165 * 5));
        float s = contrast >= 0 ? 1 + contrast / 50f : 1 + contrast / 140f;
        m.postConcat(level(s, 128 * (1 - s) + bright));
        return new ColorMatrixColorFilter(m);
    }
    private static ColorMatrix level(float s, float o) { return new ColorMatrix(new float[]{s, 0, 0, 0, o, 0, s, 0, 0, o, 0, 0, s, 0, o, 0, 0, 0, 1, 0}); }

    /** Draws the turned page around the origin. shrink is how much smaller src is than the original. */
    void draw(Canvas c, Bitmap src, int w, int h, Paint p) {
        Matrix m = matrix(w, h); c.save(); c.concat(m); p.setColorFilter(filter());
        c.drawBitmap(src, null, new RectF(0, 0, w, h), p); p.setColorFilter(null);
        Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
        for (float[] v : covers) { Path t = new Path(); t.moveTo(v[1], v[2]); t.lineTo(v[3], v[4]); t.lineTo(v[5], v[6]); t.lineTo(v[7], v[8]); t.close(); q.setColor(v[0] == 0 ? Color.BLACK : Color.WHITE); c.drawPath(t, q); }
        c.restore();
    }
    Bitmap render(Bitmap src) {
        int w = src.getWidth(), h = src.getHeight(); RectF f = frame(w, h);
        Bitmap o = Bitmap.createBitmap(Math.max(1, Math.round(f.width())), Math.max(1, Math.round(f.height())), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(o); c.drawColor(Color.WHITE); c.translate(-f.left, -f.top); draw(c, src, w, h, new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG)); return o;
    }

    JSONObject json() throws JSONException {
        JSONObject o = new JSONObject().put("quarter", quarter).put("angle", angle).put("flip", flip).put("look", look).put("bright", bright).put("contrast", contrast);
        if (crop != null) o.put("crop", new JSONArray().put(crop.left).put(crop.top).put(crop.right).put(crop.bottom));
        JSONArray a = new JSONArray(); for (float[] c : covers) { JSONArray v = new JSONArray(); for (float f : c) v.put(f); a.put(v); } return o.put("covers", a);
    }
    static Edit of(JSONObject o) throws JSONException {
        Edit e = new Edit(); e.quarter = o.getInt("quarter"); e.angle = (float) o.getDouble("angle"); e.flip = o.getBoolean("flip"); e.look = o.getInt("look"); e.bright = o.getInt("bright"); e.contrast = o.getInt("contrast");
        JSONArray c = o.optJSONArray("crop"); if (c != null) e.crop = new RectF((float) c.getDouble(0), (float) c.getDouble(1), (float) c.getDouble(2), (float) c.getDouble(3));
        JSONArray a = o.getJSONArray("covers"); for (int i = 0; i < a.length(); i++) { JSONArray v = a.getJSONArray(i); float[] f = new float[9]; for (int k = 0; k < 9; k++) f[k] = (float) v.getDouble(k); e.covers.add(f); } return e;
    }
}