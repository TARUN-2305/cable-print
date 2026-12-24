package home.cableprint;

import java.util.*;

/**
 * Turns grey into printer dots. A 48 x 48 dot tile holds 96 small clusters at about 120 lines per inch, slightly turned
 * so the pattern is hard to see. Each dot has three sizes. The answer is, for every dot and size, the grey value below
 * which it is switched on.
 */
final class Tone {
    static final int TILE = 48;
    private static final class Dot { int at, size; double when; }
    /** How much of the paper should be covered for a grey value. Lighter than a straight line because toner spreads. */
    static double cover(int grey) { double z = grey / 255.0; return Math.pow(1 - z, 2.77 - 1.52 * z); }

    static byte[] make() {
        Map<Integer, List<int[]>> cells = new TreeMap<>(); final double[] near = new double[TILE * TILE];
        // cluster centres sit at i * (4, 2) + k * (-2, 5), so every cluster has the same 24 dots and the greys stay even
        for (int y = 0; y < TILE; y++) for (int x = 0; x < TILE; x++) {
            double px = x + 0.31, py = y + 0.17, least = 1e9; long bi = Math.round((5 * px + 2 * py) / 24), bk = Math.round((4 * py - 2 * px) / 24); int cell = 0;
            for (long i = bi - 1; i <= bi + 1; i++) for (long k = bk - 1; k <= bk + 1; k++) { double cx = 4 * i - 2 * k, cy = 2 * i + 5 * k, d = (px - cx) * (px - cx) + (py - cy) * (py - cy); if (d < least) { least = d; cell = (int) (Math.floorMod((long) cy, (long) TILE) * TILE + Math.floorMod((long) cx, (long) TILE)); } }
            near[y * TILE + x] = least; cells.computeIfAbsent(cell, q -> new ArrayList<>()).add(new int[]{y * TILE + x});
        }
        // spread the clusters out: each next one goes where it is least crowded
        List<Integer> left = new ArrayList<>(cells.keySet()), order = new ArrayList<>(); order.add(left.remove(0));
        while (!left.isEmpty()) { int best = 0; double least = 1e9; for (int i = 0; i < left.size(); i++) { double crowd = 0; for (int o : order) crowd += Math.pow(apart(left.get(i), o), -1.5); if (crowd < least - 1e-12) { least = crowd; best = i; } } order.add(left.remove(best)); }
        List<Dot> dots = new ArrayList<>(); int n = order.size();
        for (int c = 0; c < n; c++) {
            List<int[]> cell = cells.get(order.get(c)); cell.sort((p, q) -> { int d = Double.compare(near[p[0]], near[q[0]]); return d != 0 ? d : p[0] - q[0]; });
            for (int r = 0; r < cell.size(); r++) for (int k = 0; k < 3; k++) {
                Dot d = new Dot(); d.at = cell.get(r)[0]; d.size = k;
                // the first two dots of a cluster arrive together, because a lone weak dot may not print
                d.when = (r < 2 ? 2.0 * (c + (r * 3 + k) / 6.0) / n : r + (k + c / (double) n) / 3) / cell.size(); dots.add(d);
            }
        }
        dots.sort((p, q) -> { int d = Double.compare(p.when, q.when); return d != 0 ? d : p.at != q.at ? p.at - q.at : p.size - q.size; });
        byte[] t = new byte[TILE * TILE * 3];
        for (int i = 0; i < dots.size(); i++) { double at = (i + 0.5) / dots.size(); int g = 0; while (g < 255 && cover(g) > at) g++; Dot d = dots.get(i); t[d.at * 3 + d.size] = (byte) g; }
        return t;
    }
    private static double apart(int a, int b) { int x = Math.abs(a % TILE - b % TILE), y = Math.abs(a / TILE - b / TILE); x = Math.min(x, TILE - x); y = Math.min(y, TILE - y); return x * x + y * y; }
}
