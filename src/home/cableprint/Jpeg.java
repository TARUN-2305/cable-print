package home.cableprint;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

/** JPEG header helpers and a PDF writer that stores the scans without recompressing them. */
final class Jpeg {
    /** Offset of the frame header, or -1. */
    private static int frame(byte[] b) {
        if (b.length < 4 || (b[0] & 0xFF) != 0xFF || (b[1] & 0xFF) != 0xD8) return -1;
        for (int i = 2; i + 9 < b.length; ) {
            if ((b[i] & 0xFF) != 0xFF) return -1;
            int m = b[i + 1] & 0xFF;
            if (m == 0xFF) { i++; continue; }
            if (m >= 0xC0 && m <= 0xCF && m != 0xC4 && m != 0xC8 && m != 0xCC) return i;
            if (m == 0xDA || m == 0xD9) return -1;
            i += 2 + (((b[i + 2] & 0xFF) << 8) | (b[i + 3] & 0xFF));
        }
        return -1;
    }
    /** width, height, colour components */
    static int[] size(byte[] b) throws IOException {
        int f = frame(b); if (f < 0) throw new IOException("the picture from the scanner is damaged");
        return new int[]{((b[f + 7] & 0xFF) << 8) | (b[f + 8] & 0xFF), ((b[f + 5] & 0xFF) << 8) | (b[f + 6] & 0xFF), b[f + 9] & 0xFF};
    }
    /** Some HP scanners leave the height as zero because it is not known when the picture starts. */
    static byte[] repair(byte[] b, int lines) throws IOException {
        int[] s = size(b); int f = frame(b);
        if (s[1] == 0) { if (lines <= 0 || lines > 65535) throw new IOException("the picture has no height"); b[f + 5] = (byte) (lines >> 8); b[f + 6] = (byte) lines; }
        return b;
    }
    /** a4: put each page on an A4 sheet at real size, shrunk only if it is too big. */
    static void pdf(List<byte[]> pages, int[] dpi, boolean a4, OutputStream to) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream(); int n = pages.size(); int[] at = new int[3 + n * 3];
        put(o, "%PDF-1.4\n%\u00e2\u00e3\u00cf\u00d3\n");
        at[1] = o.size(); put(o, "1 0 obj\n<</Type/Catalog/Pages 2 0 R>>\nendobj\n");
        StringBuilder kids = new StringBuilder(); for (int i = 0; i < n; i++) kids.append(3 + i * 3).append(" 0 R ");
        at[2] = o.size(); put(o, "2 0 obj\n<</Type/Pages/Count " + n + "/Kids[" + kids + "]>>\nendobj\n");
        for (int i = 0; i < n; i++) {
            byte[] j = pages.get(i); int[] s = size(j); int k = 3 + i * 3;
            double iw = s[0] * 72.0 / dpi[i], ih = s[1] * 72.0 / dpi[i], pw = iw, ph = ih, z = 1;
            if (a4) { boolean wide = iw > ih && iw > 595.28; pw = wide ? 841.89 : 595.28; ph = wide ? 595.28 : 841.89; z = Math.min(1, Math.min(pw / iw, ph / ih)); }
            String w = String.format(Locale.US, "%.2f", pw), h = String.format(Locale.US, "%.2f", ph), c = String.format(Locale.US, "q %.3f 0 0 %.3f %.3f %.3f cm /I Do Q", iw * z, ih * z, (pw - iw * z) / 2, (ph - ih * z) / 2);
            at[k] = o.size(); put(o, k + " 0 obj\n<</Type/Page/Parent 2 0 R/MediaBox[0 0 " + w + " " + h + "]/Resources<</XObject<</I " + (k + 2) + " 0 R>>>>/Contents " + (k + 1) + " 0 R>>\nendobj\n");
            at[k + 1] = o.size(); put(o, (k + 1) + " 0 obj\n<</Length " + c.length() + ">>\nstream\n" + c + "\nendstream\nendobj\n");
            at[k + 2] = o.size(); put(o, (k + 2) + " 0 obj\n<</Type/XObject/Subtype/Image/Width " + s[0] + "/Height " + s[1] + "/ColorSpace/" + (s[2] == 1 ? "DeviceGray" : "DeviceRGB") + "/BitsPerComponent 8/Filter/DCTDecode/Length " + j.length + ">>\nstream\n");
            o.write(j); put(o, "\nendstream\nendobj\n");
        }
        int x = o.size(); put(o, "xref\n0 " + at.length + "\n0000000000 65535 f \n");
        for (int i = 1; i < at.length; i++) put(o, String.format(Locale.US, "%010d 00000 n \n", at[i]));
        put(o, "trailer\n<</Size " + at.length + "/Root 1 0 R>>\nstartxref\n" + x + "\n%%EOF\n");
        o.writeTo(to);
    }
    private static void put(ByteArrayOutputStream o, String s) throws IOException { o.write(s.getBytes(StandardCharsets.ISO_8859_1)); }
}