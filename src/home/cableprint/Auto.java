package home.cableprint;

/** Finds the tilt and the edges of what is on the glass, from a small grey copy of the scan. */
final class Auto {
    private final float[] px, py; private final int n; final int w, h;

    /** grey: one byte per pixel. Points are places where the picture changes sharply. */
    Auto(byte[] grey, int w, int h) { this(grey, w, h, 38, 256); }
    /** Tries all edges first, then only strong dark ink, which ignores patterned stamp paper. */
    static float tilt(byte[] grey, int w, int h) {
        float t = new Auto(grey, w, h).tilt();
        for (int[] q : new int[][]{{70, 120}, {90, 90}}) if (Float.isNaN(t)) t = new Auto(grey, w, h, q[0], q[1]).tilt();
        return t;
    }
    private Auto(byte[] grey, int w, int h, int step, int dark) {
        this.w = w; this.h = h; int mx = Math.max(3, w / 50), my = Math.max(3, h / 50), c = 0;
        float[] x = new float[w * h], y = new float[w * h];
        for (int v = my; v < h - my; v++) for (int u = mx; u < w - mx; u++) {
            int i = v * w + u, a = grey[i] & 255, z = grey[i + w] & 255;
            if (Math.abs(a - z) > step && Math.min(a, z) < dark) { x[c] = u - w / 2f; y[c++] = v + 0.5f - h / 2f; }
        }
        px = x; py = y; n = c;
    }
    private double score(double deg, int[] bin) {
        java.util.Arrays.fill(bin, 0); double r = Math.toRadians(deg), s = Math.sin(r), k = Math.cos(r); int off = bin.length / 2, step = Math.max(1, n / 60000);
        for (int i = 0; i < n; i += step) bin[(int) Math.floor(px[i] * s + py[i] * k) + off]++;
        double t = 0; for (int b : bin) t += (double) b * b; return t;
    }
    /** Degrees to turn clockwise so that lines become level, or NaN when nothing reliable is found. */
    float tilt() {
        if (n < 300) return Float.NaN;
        int[] bin = new int[2 * (w + h)]; double best = -1, at = 0, sum = 0; int c = 0;
        for (double d = -20; d <= 20.01; d += 0.5) { double q = score(d, bin); sum += q; c++; if (q > best) { best = q; at = d; } }
        if (best < 1.25 * sum / c || Math.abs(at) > 19.6) return Float.NaN;
        double mid = at; for (double d = mid - 0.6; d <= mid + 0.601; d += 0.05) { double q = score(d, bin); if (q > best) { best = q; at = d; } }
        return Math.round(at * 10) / 10f;
    }
    /** Left, top, right, bottom of the content after turning by deg, as fractions of w and h measured from the centre, or null. */
    float[] box(float deg) {
        if (n < 60) return null;
        double r = Math.toRadians(deg), s = Math.sin(r), k = Math.cos(r); int ox = w + h, oy = w + h; int[] cx = new int[2 * ox], cy = new int[2 * oy];
        for (int i = 0; i < n; i++) { cx[(int) Math.floor(px[i] * k - py[i] * s) + ox]++; cy[(int) Math.floor(px[i] * s + py[i] * k) + oy]++; }
        int cut = Math.max(2, n / 700); float p = w * 0.012f;
        return new float[]{(edge(cx, cut, 1) - ox - p) / w, (edge(cy, cut, 1) - oy - p) / h, (edge(cx, cut, -1) - ox + 1 + p) / w, (edge(cy, cut, -1) - oy + 1 + p) / h};
    }
    /** True when the strips a printer cannot reach are blank, so a page can print at real size without losing anything.
     *  The outermost 1.5% is ignored because scans have a shadow line there. */
    static boolean clear(byte[] g, int w, int h, float keepW, float keepH) {
        int l = Math.round((w - keepW) / 2), t = Math.round((h - keepH) / 2), ex = Math.max(1, w * 3 / 200), ey = Math.max(1, h * 3 / 200), dark = 0;
        for (int y = ey; y < h - ey; y++) for (int x = ex; x < w - ex; x++) if ((x < l || x >= w - l || y < t || y >= h - t) && (g[y * w + x] & 255) < 170) dark++;
        return dark <= w * h / 20000;
    }
    private static int edge(int[] b, int cut, int dir) { int i = dir > 0 ? 0 : b.length - 1, t = 0; while (i >= 0 && i < b.length && (t += b[i]) < cut) i += dir; return i; }
}