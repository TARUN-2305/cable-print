package home.cableprint;

import java.io.*;

/** Builds one A4 page in the LaserJet P1007's language, laid out exactly as HP's own driver does. */
final class Xqx {
    /** Printable dots at 600 dpi, and where they start on the sheet. */
    static final int W = 4736, H = 6824, LEFT = 94, TOP = 94, SHEET_W = 4960, SHEET_H = 7016;
    private static final int TILE = Tone.TILE, PLANE = W * 2, ROW = PLANE / 8;
    /** Fills rows with grey values, 0 = black and 255 = white. */
    interface Rows { void fill(int firstRow, int rows, byte[] grey) throws IOException; }

    static byte[] bits(Rows src, byte[] tone) throws IOException {
        byte[] out = new byte[ROW * H], g = new byte[W * 128];
        for (int y0 = 0; y0 < H; y0 += 128) {
            int n = Math.min(128, H - y0); src.fill(y0, n, g);
            for (int y = 0; y < n; y++) {
                int t = ((y0 + y) % TILE) * TILE, o = (y0 + y) * ROW, i = y * W;
                for (int x = 0; x < W; x += 4, o++) {
                    int v = 0;
                    for (int k = 0; k < 4; k++) { int q = g[i + x + k] & 0xFF, c = (t + (x + k) % TILE) * 3;
                        v = v << 2 | (q < (tone[c + 2] & 0xFF) ? 3 : q < (tone[c + 1] & 0xFF) ? 2 : q < (tone[c] & 0xFF) ? 1 : 0); }
                    out[o] = (byte) v;
                }
            }
        }
        return out;
    }
    private static final String ESC = "\u001b%-12345X";
    /** The job header the printer expects. date is only a label. */
    private static String head(String date) {
        return ESC + "@PJL JOB\n@PJL SET JAMRECOVERY=OFF\n@PJL SET DENSITY=3\n@PJL SET ECONOMODE=OFF\n@PJL SET RET=MEDIUM\n"
            + "@PJL USTATUS DEVICE = OFF\n@PJL USTATUS JOB = OFF\n@PJL USTATUS PAGE = OFF\n@PJL SET JOBATTR=\"JobAttr4=" + date + "\"\n" + ESC;
    }
    static byte[] job(byte[] bits) throws IOException { return job(bits, new java.text.SimpleDateFormat("yyyyMMddHHmmss", java.util.Locale.US).format(new java.util.Date())); }
    static byte[] job(byte[] bits, String date) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream(1 << 20); DataOutputStream d = new DataOutputStream(b);
        d.writeBytes(head(date)); d.writeBytes(",XQX");
        items(d, 1, 0x80000000, 72, 0x10000001, 0, 0x10000002, 0, 0x10000005, 1, 0x10000003, 1);
        items(d, 3, 0x80000000, 168, 0x20000005, 1, 0x20000000, 1, 0x20000001, 9, 0x20000007, 1, 0x2000000d, PLANE, 0x2000000e, H, 0x20000008, 600, 0x20000009, 600, 0x20000006, 7, 0x2000000f, W, 0x20000010, H, 0x2000000a, 2);
        byte[] j = Jbig.encode(bits, PLANE, H), bih = Jbig.header(PLANE, H);
        for (int o = 0; o < j.length; o += 65536) {
            int n = Math.min(65536, j.length - o);
            d.writeInt(5); d.writeInt(4); pair(d, 0x80000000, o == 0 ? 64 : 48);
            if (o == 0) { d.writeInt(0x40000002); d.writeInt(20); d.write(bih); pair(d, 0x40000000, 0); }
            else { pair(d, 0x40000000, 0); pair(d, 0x40000003, 1); }
            pair(d, 0x80000001, 0xDEADBEEF);
            d.writeInt(7); d.writeInt(n); d.write(j, o, n);
            d.writeInt(6); d.writeInt(0);
        }
        d.writeInt(4); d.writeInt(0); d.writeInt(2); d.writeInt(0);
        d.writeBytes(ESC + "@PJL EOJ\n" + ESC);
        return b.toByteArray();
    }
    private static void items(DataOutputStream d, int type, int... kv) throws IOException {
        d.writeInt(type); d.writeInt(kv.length / 2 + 1);
        for (int i = 0; i < kv.length; i += 2) pair(d, kv[i], kv[i + 1]);
        pair(d, 0x80000001, 0xDEADBEEF);
    }
    private static void pair(DataOutputStream d, int k, int v) throws IOException { d.writeInt(k); d.writeInt(4); d.writeInt(v); }
}