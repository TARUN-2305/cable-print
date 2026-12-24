package home.cableprint;

import android.content.Context;
import android.net.Uri;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.zip.GZIPInputStream;

/**
 * HP's start-up file for the LaserJet P1005 and P1007. The printer forgets it when switched off, so it is sent again when needed.
 * The file belongs to HP and is not part of this project. The owner of the printer adds it once.
 */
final class Startup {
    static final class Missing extends IOException { Missing() { super("the printer needs HP's start-up file first"); } }
    private static final int MOST = 4 << 20;

    private static File kept(Context c) { return new File(c.getFilesDir(), "startup.bin"); }
    /** For testers: adb push P1005.IMG /sdcard/Android/data/home.cableprint/files/ */
    private static void pushed(Context c) { File f = new File(c.getExternalFilesDir(null), "P1005.IMG"); if (f.isFile()) try { add(c, Files.readAllBytes(f.toPath())); f.delete(); } catch (IOException e) { android.util.Log.w("CablePrint", "start-up file", e); } }
    static boolean have(Context c) { if (!kept(c).isFile()) pushed(c); return kept(c).isFile(); }
    /** Ready to send as it is. */
    static byte[] load(Context c) throws IOException { if (!have(c)) throw new Missing(); return Files.readAllBytes(kept(c).toPath()); }
    private static void add(Context c, byte[] raw) throws IOException { byte[] b = ready(raw); File t = new File(c.getFilesDir(), "startup.tmp"); Files.write(t.toPath(), b); Files.move(t.toPath(), kept(c).toPath(), StandardCopyOption.REPLACE_EXISTING); }

    /** Keeps the file if it is a start-up file. False means it is something else, such as a picture. */
    static boolean take(Context c, Uri u) throws IOException {
        byte[] b = new byte[MOST + 1]; int n = 0, k;
        try (InputStream i = c.getContentResolver().openInputStream(u)) { if (i == null) return false; while (n < 16 && (k = i.read(b, n, 16 - n)) > 0) n += k; if (!looks(b, n)) return false; while (n < b.length && (k = i.read(b, n, b.length - n)) > 0) n += k; }
        if (n > MOST) throw new IOException("that file is too big to be the start-up file"); add(c, java.util.Arrays.copyOf(b, n)); return true;
    }
    private static boolean image(byte[] b, int n) { if (n < 16 || b[8] != 0x7F || b[9] != 'E' || b[10] != 'L' || b[11] != 'F') return false; for (int i = 0; i < 8; i++) if (b[i] < '0' || b[i] > '9') return false; return true; }
    static boolean looks(byte[] b, int n) { return n >= 16 && (image(b, n) || (b[0] == 0x1F && b[1] == (byte) 0x8B) || (b[0] == 0x1B && b[1] == '%')); }

    /** Accepts HP's P1005.IMG, the packed .dl file used on Linux, and either of them compressed with gzip. */
    static byte[] ready(byte[] raw) throws IOException {
        byte[] b = raw;
        if (b.length > 2 && b[0] == 0x1F && b[1] == (byte) 0x8B) { ByteArrayOutputStream o = new ByteArrayOutputStream(); try (InputStream i = new GZIPInputStream(new ByteArrayInputStream(b))) { byte[] q = new byte[16384]; int n; while ((n = i.read(q)) > 0) { o.write(q, 0, n); if (o.size() > MOST) throw new IOException("that is not the start-up file"); } } b = o.toByteArray(); }
        boolean image = image(b, b.length), packed = b.length > 64 && new String(b, 0, 64, StandardCharsets.ISO_8859_1).startsWith("\u001b%-12345X@PJL ENTER LANGUAGE=ACL");
        if (!image && !packed) throw new IOException("that is not HP's start-up file");
        if (!new String(b, StandardCharsets.ISO_8859_1).contains("P1005")) throw new IOException("that file is for a different printer. The P1007 needs the one named P1005");
        return image ? wrap(b) : b;
    }
    private static byte[] wrap(byte[] img) throws IOException {
        int size = img.length - 8; ByteArrayOutputStream o = new ByteArrayOutputStream(img.length + 64);
        o.write("\u001b%-12345X@PJL ENTER LANGUAGE=ACL\r\n".getBytes(StandardCharsets.ISO_8859_1));
        o.write(new byte[]{0, (byte) 0xAC, (byte) 0xC0, (byte) 0xDE, (byte) (size >> 24), (byte) (size >> 16), (byte) (size >> 8), (byte) size}); o.write(img);
        o.write("\u001b%-12345X".getBytes(StandardCharsets.ISO_8859_1)); return o.toByteArray();
    }
}