package home.cableprint;

import java.io.ByteArrayOutputStream;

/**
 * JBIG1 (ITU-T T.82) compressor for one bit plane, with the settings the LaserJet P1007 uses:
 * one layer, 128-line stripes, two-line template, typical prediction.
 * Adapted from JBIG-KIT by Markus Kuhn, as shipped in foo2zjs. Licence: GNU GPL v2 or later.
 */
final class Jbig {
    static final int STRIPE = 128;
    private static final int TPB2CX = 0x195;
    static final int[] LSZ = {0x5a1d, 0x2586, 0x1114, 0x080b, 0x03d8, 0x01da, 0x00e5, 0x006f, 0x0036, 0x001a, 0x000d, 0x0006, 0x0003, 0x0001, 0x5a7f, 0x3f25, 0x2cf2, 0x207c, 0x17b9, 0x1182, 0x0cef, 0x09a1, 0x072f, 0x055c, 0x0406, 0x0303, 0x0240, 0x01b1, 0x0144, 0x00f5, 0x00b7, 0x008a, 0x0068, 0x004e, 0x003b, 0x002c, 0x5ae1, 0x484c, 0x3a0d, 0x2ef1, 0x261f, 0x1f33, 0x19a8, 0x1518, 0x1177, 0x0e74, 0x0bfb, 0x09f8, 0x0861, 0x0706, 0x05cd, 0x04de, 0x040f, 0x0363, 0x02d4, 0x025c, 0x01f8, 0x01a4, 0x0160, 0x0125, 0x00f6, 0x00cb, 0x00ab, 0x008f, 0x5b12, 0x4d04, 0x412c, 0x37d8, 0x2fe8, 0x293c, 0x2379, 0x1edf, 0x1aa9, 0x174e, 0x1424, 0x119c, 0x0f6b, 0x0d51, 0x0bb6, 0x0a40, 0x5832, 0x4d1c, 0x438e, 0x3bdd, 0x34ee, 0x2eae, 0x299a, 0x2516, 0x5570, 0x4ca9, 0x44d9, 0x3e22, 0x3824, 0x32b4, 0x2e17, 0x56a8, 0x4f46, 0x47e5, 0x41cf, 0x3c3d, 0x375e, 0x5231, 0x4c0f, 0x4639, 0x415e, 0x5627, 0x50e7, 0x4b85, 0x5597, 0x504f, 0x5a10, 0x5522, 0x59eb};
    static final int[] NMPS = {1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 13, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 25, 26, 27, 28, 29, 30, 31, 32, 33, 34, 35, 9, 37, 38, 39, 40, 41, 42, 43, 44, 45, 46, 47, 48, 49, 50, 51, 52, 53, 54, 55, 56, 57, 58, 59, 60, 61, 62, 63, 32, 65, 66, 67, 68, 69, 70, 71, 72, 73, 74, 75, 76, 77, 78, 79, 48, 81, 82, 83, 84, 85, 86, 87, 71, 89, 90, 91, 92, 93, 94, 86, 96, 97, 98, 99, 100, 93, 102, 103, 104, 99, 106, 107, 103, 109, 107, 111, 109, 111};
    static final int[] NLPS = {129, 14, 16, 18, 20, 23, 25, 28, 30, 33, 35, 9, 10, 12, 143, 36, 38, 39, 40, 42, 43, 45, 46, 48, 49, 51, 52, 54, 56, 57, 59, 60, 62, 63, 32, 33, 165, 64, 65, 67, 68, 69, 70, 72, 73, 74, 75, 77, 78, 79, 48, 50, 50, 51, 52, 53, 54, 55, 56, 57, 58, 59, 61, 61, 193, 80, 81, 82, 83, 84, 86, 87, 87, 72, 72, 74, 74, 75, 77, 77, 208, 88, 89, 90, 91, 92, 93, 86, 216, 95, 96, 97, 99, 99, 93, 223, 101, 102, 103, 104, 99, 105, 106, 107, 103, 233, 108, 109, 110, 111, 238, 112, 240};

    private final byte[] st = new byte[4096];
    private final ByteArrayOutputStream out = new ByteArrayOutputStream(1 << 20);
    private int c, a, ct, sc, buffer;

    static byte[] header(int w, int h) {
        return new byte[]{0, 0, 1, 0, (byte) (w >> 24), (byte) (w >> 16), (byte) (w >> 8), (byte) w, (byte) (h >> 24), (byte) (h >> 16), (byte) (h >> 8), (byte) h, 0, 0, 0, (byte) STRIPE, 16, 0, 3, 0x5C};
    }

    /** bits: 1 = black, rows of w/8 bytes. w must be a multiple of 8. */
    static byte[] encode(byte[] bits, int w, int h) { return new Jbig().run(bits, w, h); }

    private byte[] run(byte[] b, int w, int h) {
        int bpl = w / 8, last = 1;                       // "last line was typical" starts as true, see below
        for (int y = 0; y < h; y++) {
            if (y % STRIPE == 0) { c = 0; a = 0x10000; sc = 0; ct = 11; buffer = -1; if (y == 0) last = 0; }
            int row = y * bpl, up = row - bpl, same = 1;
            for (int i = 0; i < bpl && same == 1; i++) if (b[row + i] != (y > 0 ? b[up + i] : 0)) same = 0;
            put(TPB2CX, same == last ? 1 : 0);
            last = same;
            if (same == 0) {
                int h1 = 0, h2 = y > 0 ? (b[up] & 0xFF) << 8 : 0;
                for (int i = 0; i < bpl; i++) {
                    h1 |= b[row + i] & 0xFF;
                    if (y > 0 && i < bpl - 1) h2 |= b[up + i + 1] & 0xFF;
                    for (int k = 0; k < 8; k++) { h1 <<= 1; h2 <<= 1; put(((h2 >> 10) & 0x3F0) | ((h1 >> 9) & 0x00F), (h1 >> 8) & 1); }
                }
            }
            if (y % STRIPE == STRIPE - 1 || y == h - 1) { flush(); out.write(0xFF); out.write(0x02); }
        }
        return out.toByteArray();
    }

    private void put(int cx, int pix) {
        int s = st[cx], ss = s & 0x7F, lsz = LSZ[ss];
        if ((((pix << 7) ^ s) & 0x80) != 0) {
            a -= lsz;
            if (a >= lsz) { c += a; a = lsz; }
            st[cx] = (byte) ((s & 0x80) ^ NLPS[ss]);
        } else {
            a -= lsz;
            if ((a & 0xFFFF8000) != 0) return;
            if (a < lsz) { c += a; a = lsz; }
            st[cx] = (byte) ((s & 0x80) | NMPS[ss]);
        }
        do {
            a <<= 1; c <<= 1;
            if (--ct == 0) {
                int t = c >>> 19;
                if ((t & 0xFFFFFF00) != 0) {
                    if (buffer >= 0) { buffer++; out.write(buffer); if (buffer == 0xFF) out.write(0); }
                    for (; sc > 0; sc--) out.write(0);
                    buffer = t & 0xFF;
                } else if (t == 0xFF) sc++;
                else {
                    if (buffer >= 0) out.write(buffer);
                    for (; sc > 0; sc--) { out.write(0xFF); out.write(0); }
                    buffer = t;
                }
                c &= 0x7FFFF; ct = 8;
            }
        } while (a < 0x8000);
    }

    private void flush() {
        long lc = c & 0xFFFFFFFFL, t = (a - 1 + lc) & 0xFFFF0000L;
        lc = t < lc ? t + 0x8000 : t;
        lc <<= ct;
        if ((lc & 0xF8000000L) != 0) {
            if (buffer >= 0) { out.write(buffer + 1); if (buffer + 1 == 0xFF) out.write(0); }
            if ((lc & 0x7FFF800L) != 0) for (; sc > 0; sc--) out.write(0);
        } else {
            if (buffer >= 0) out.write(buffer);
            for (; sc > 0; sc--) { out.write(0xFF); out.write(0); }
        }
        if ((lc & 0x7FFF800L) != 0) {
            int x = (int) (lc >> 19) & 0xFF; out.write(x); if (x == 0xFF) out.write(0);
            if ((lc & 0x7F800L) != 0) { x = (int) (lc >> 11) & 0xFF; out.write(x); if (x == 0xFF) out.write(0); }
        }
    }
}