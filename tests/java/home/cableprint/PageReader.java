package home.cableprint;
import java.awt.image.BufferedImage; import java.io.*; import java.nio.file.*; import java.util.*;
/** Reads the LaserJet's page language back into dots. Written separately from the app's writer, so the two can check each other. JBIG decoding follows JBIG-KIT (GPL v2 or later). */
public class PageReader {
    byte[] d; int p, end, ct, c, a; boolean start; byte[] st = new byte[4096];
    static class Page { Map<Integer, byte[]> items = new LinkedHashMap<>(); byte[] bih; ByteArrayOutputStream data = new ByteArrayOutputStream(); int w, h; byte[] bits; }
    static int be(byte[] b, int o) { return ((b[o] & 255) << 24) | ((b[o + 1] & 255) << 16) | ((b[o + 2] & 255) << 8) | (b[o + 3] & 255); }
    static List<Page> read(byte[] f) throws Exception {
        int o = -1; for (int i = 0; i < f.length - 4 && o < 0; i++) if (f[i] == ',' && f[i + 1] == 'X' && f[i + 2] == 'Q' && f[i + 3] == 'X') o = i + 4;
        List<Page> r = new ArrayList<>(); Page g = null;
        while (true) { int t = be(f, o), n = be(f, o + 4); o += 8;
            if (t == 7) { g.data.write(f, o, n); o += n; continue; }
            Map<Integer, byte[]> m = new LinkedHashMap<>();
            for (int i = 0; i < n; i++) { int k = be(f, o), l = be(f, o + 4); m.put(k, Arrays.copyOfRange(f, o + 8, o + 8 + l)); o += 8 + l; }
            if (t == 3) { g = new Page(); g.items = m; } if (t == 5 && m.containsKey(0x40000002)) g.bih = m.get(0x40000002);
            if (t == 4) { g.w = be(g.bih, 4); g.h = be(g.bih, 8); g.bits = new PageReader().dec(g); r.add(g); } if (t == 2) return r; if (t < 1 || t > 8) throw new Exception("bad chunk " + t); } }
    byte[] dec(Page g) throws Exception {
        d = g.data.toByteArray(); int bpl = g.w / 8, l0 = be(g.bih, 12); byte[] b = new byte[bpl * g.h]; int tx = 0, ln = 1; Map<Integer, Integer> at = new HashMap<>(); p = 0;
        for (int y = 0; y < g.h; y++) {
            if (y % l0 == 0) { at.clear(); while (p + 1 < d.length && (d[p] & 255) == 255 && d[p + 1] == 6) { at.put(be(d, p + 2), d[p + 6] & 255); p += 8; }
                end = p; while (end + 1 < d.length && !((d[end] & 255) == 255 && d[end + 1] != 0)) end += (d[end] & 255) == 255 ? 2 : 1; c = 0; a = 1; ct = 0; start = true; }
            if (at.containsKey(y % l0)) tx = at.get(y % l0);
            int row = y * bpl, up = row - bpl; int s = bit(0x195); ln = (s ^ ln) == 0 ? 1 : 0;
            if (ln == 0) { if (y > 0) System.arraycopy(b, up, b, row, bpl); }
            else { long h1 = 0; int h2 = y > 0 ? (b[up] & 255) << 8 : 0;
                for (int x = 0; x < g.w; x++) { if ((x & 7) == 0 && y > 0 && x / 8 < bpl - 1) h2 |= b[up + x / 8 + 1] & 255;
                    int cx = tx == 0 ? ((h2 >> 9) & 0x3F0) | (int) (h1 & 15) : ((h2 >> 9) & 0x3E0) | (int) (h1 & 15) | (tx > x ? 0 : (int) ((h1 >> (tx - 1)) & 1) << 4);
                    int q = bit(cx); h1 = (h1 << 1) | q; h2 <<= 1; if ((x & 7) == 7) b[row + x / 8] = (byte) h1; } }
            if (y % l0 == l0 - 1 || y == g.h - 1) p = end + 2;
        }
        return b; }
    int bit(int cx) {
        while (a < 0x8000 || start) { while (ct <= 8 && ct >= 0) { if (p >= end) { ct = -1; } else if ((d[p] & 255) == 255) { c |= 255 << (8 - ct); ct += 8; p += 2; } else { c |= (d[p++] & 255) << (8 - ct); ct += 8; } }
            c <<= 1; a <<= 1; if (ct >= 0) ct--; if (a == 0x10000) start = false; }
        int s = st[cx], ss = s & 127, z = Jbig.LSZ[ss], m = (s >> 7) & 1, r; a -= z;
        if ((c >>> 16) < a) { if ((a & 0xFFFF8000) != 0) return m; if (a < z) { r = 1 - m; st[cx] = (byte) ((s & 128) ^ Jbig.NLPS[ss]); } else { r = m; st[cx] = (byte) ((s & 128) | Jbig.NMPS[ss]); } }
        else { c -= a << 16; if (a < z) { r = m; st[cx] = (byte) ((s & 128) | Jbig.NMPS[ss]); } else { r = 1 - m; st[cx] = (byte) ((s & 128) ^ Jbig.NLPS[ss]); } a = z; }
        return r; }
    static void png(Page g, String to, int div) throws Exception { int W = g.w / 2, H = g.h; BufferedImage i = new BufferedImage(W / div, H / div, BufferedImage.TYPE_BYTE_GRAY);
        for (int y = 0; y < H / div; y++) for (int x = 0; x < W / div; x++) { int t = 0; for (int v = 0; v < div; v++) for (int u = 0; u < div; u++) t += lv(g, x * div + u, y * div + v); i.getRaster().setSample(x, y, 0, 255 - t * 85 / (div * div)); }
        javax.imageio.ImageIO.write(i, "png", new File(to)); }
    static int lv(Page g, int x, int y) { return (g.bits[y * (g.w / 8) + x / 4] >> (6 - 2 * (x & 3))) & 3; }
}
