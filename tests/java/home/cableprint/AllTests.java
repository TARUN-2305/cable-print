package home.cableprint;

import java.awt.*; import java.awt.image.*; import java.io.*; import java.nio.charset.StandardCharsets; import java.nio.file.*; import java.util.*; import java.util.zip.GZIPOutputStream;

/** Checks that need no phone, printer or scanner. */
public class AllTests {
    static int bad;
    static void is(String what, boolean ok) { System.out.println((ok ? "ok     " : "WRONG  ") + what); if (!ok) bad++; }
    static int find(byte[] b, String s) { return new String(b, StandardCharsets.ISO_8859_1).indexOf(s); }
    static byte[] grey(BufferedImage i) { return ((DataBufferByte) i.getRaster().getDataBuffer()).getData(); }

    static void printer(String data, String out) throws Exception {
        byte[] hp = Files.readAllBytes(Paths.get(data, "hp_driver_a4.prn")); PageReader.Page p = PageReader.read(hp).get(0); byte[] ours = Xqx.job(p.bits, "20260101000000"); int a = find(hp, ",XQX"), b = find(ours, ",XQX"), n = hp.length - a;
        is("our page is the same as HP's driver, all " + n + " bytes", ours.length > b + n && Arrays.equals(Arrays.copyOfRange(hp, a, a + n), Arrays.copyOfRange(ours, b, b + n)));
        is("the job starts and ends as the printer expects", find(ours, "\u001b%-12345X@PJL JOB\n") == 0 && new String(ours, StandardCharsets.ISO_8859_1).endsWith("\u001b%-12345X@PJL EOJ\n\u001b%-12345X"));

        byte[] tone = Tone.make(); int upside = 0; for (int i = 0; i < tone.length; i += 3) if ((tone[i] & 255) < (tone[i + 1] & 255) || (tone[i + 1] & 255) < (tone[i + 2] & 255)) upside++; is("each dot grows small, medium, large", upside == 0);
        double worst = 0, last = 2; boolean steady = true; for (int g = 0; g < 256; g++) { int on = 0; for (byte v : tone) if (g < (v & 255)) on++; double c = on / (double) tone.length; worst = Math.max(worst, Math.abs(c - Tone.cover(g))); steady &= c <= last; last = c; }
        is(String.format("greys get steadily lighter and are within %.2f%% of the plan", worst * 100), steady && worst < 0.005);

        BufferedImage page = new BufferedImage(Xqx.W, Xqx.H, BufferedImage.TYPE_BYTE_GRAY); Graphics2D q = page.createGraphics(); q.setColor(Color.WHITE); q.fillRect(0, 0, Xqx.W, Xqx.H); q.setPaint(new GradientPaint(0, 0, Color.BLACK, Xqx.W, 0, Color.WHITE)); q.fillRect(200, 200, 4300, 1500); q.setColor(Color.BLACK); q.setFont(new Font("SansSerif", Font.PLAIN, 100)); for (int i = 0; i < 20; i++) q.drawString("Cable Print 0123456789", 300, 2200 + i * 180);
        byte[] px = grey(page), bits = Xqx.bits((y, k, g) -> System.arraycopy(px, y * Xqx.W, g, 0, k * Xqx.W), tone); long t = System.nanoTime(); byte[] job = Xqx.job(bits); PageReader.Page r = PageReader.read(job).get(0); is("a page of text and greys reads back dot for dot (" + job.length / 1024 + " KB)", Arrays.equals(r.bits, bits)); PageReader.png(r, out + "/print_preview.png", 4);
        byte[] blank = Xqx.job(new byte[bits.length]); is("a blank side has no dots", blank.length < 2000 && !dots(PageReader.read(blank).get(0).bits));
    }
    static boolean dots(byte[] b) { for (byte x : b) if (x != 0) return true; return false; }

    static BufferedImage tilted(BufferedImage src, double deg, double scale) { int w = 638, h = 877; BufferedImage o = new BufferedImage(w, h, BufferedImage.TYPE_BYTE_GRAY); Graphics2D g = o.createGraphics(); g.setColor(Color.WHITE); g.fillRect(0, 0, w, h); g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR); g.translate(w / 2.0, h / 2.0); g.rotate(Math.toRadians(deg)); double k = w / (double) src.getWidth() * scale; g.scale(k, k); g.drawImage(src, -src.getWidth() / 2, -src.getHeight() / 2, null); return o; }
    static void straighten() {
        BufferedImage s = new BufferedImage(1276, 1754, BufferedImage.TYPE_BYTE_GRAY); Graphics2D g = s.createGraphics(); g.setColor(Color.WHITE); g.fillRect(0, 0, 1276, 1754); g.setColor(Color.BLACK); g.setFont(new Font("SansSerif", Font.PLAIN, 26)); for (int i = 0; i < 34; i++) g.drawString("The quick brown fox jumps over the lazy dog, line " + i + (i % 5 == 0 ? "" : " and some more words"), 130, 160 + i * 44);
        double worst = 0; for (double d : new double[]{-14, -4.3, -1.6, -0.5, 0, 0.7, 2.7, 9}) worst = Math.max(worst, Math.abs(Auto.tilt(grey(tilted(s, d, 0.85)), 638, 877) + d)); is(String.format("tilt is found to within %.2f degrees", worst), worst <= 0.25);
        float[] b = new Auto(grey(tilted(s, 0, 0.4)), 638, 877).box(0); is("a small item is cropped, a full page is not", (b[2] - b[0]) * (b[3] - b[1]) < 0.2); is("an empty glass gives no answer", Float.isNaN(Auto.tilt(grey(tilted(new BufferedImage(10, 10, BufferedImage.TYPE_BYTE_GRAY), 0, 0.0001)), 638, 877)));
    }
    static void pdf() throws Exception {
        java.util.List<byte[]> l = new ArrayList<>(); for (int[] z : new int[][]{{2480, 3508}, {1011, 638}}) { ByteArrayOutputStream o = new ByteArrayOutputStream(); javax.imageio.ImageIO.write(new BufferedImage(z[0], z[1], BufferedImage.TYPE_INT_RGB), "jpg", o); l.add(o.toByteArray()); }
        for (boolean a4 : new boolean[]{true, false}) { ByteArrayOutputStream o = new ByteArrayOutputStream(); Jpeg.pdf(l, new int[]{300, 300}, a4, o); String t = o.toString("ISO-8859-1"); is("PDF " + (a4 ? "on A4 keeps an ID card at real size" : "with exact pages"), t.startsWith("%PDF") && t.trim().endsWith("%%EOF") && t.split("595.28 841.89", -1).length - 1 == (a4 ? 2 : 0) && t.contains(a4 ? "242.640 0 0 153.120" : "242.64 153.12")); }
    }
    static boolean refused(byte[] b) { try { Startup.ready(b); return false; } catch (IOException e) { return true; } }
    static void startup() throws Exception {
        byte[] img = new byte[5000]; System.arraycopy("20260101\u007fELF".getBytes(StandardCharsets.ISO_8859_1), 0, img, 0, 12); byte[] other = img.clone(); System.arraycopy("LaserJet P1005".getBytes(), 0, img, 400, 14); System.arraycopy("LaserJet P1006".getBytes(), 0, other, 400, 14);
        byte[] r = Startup.ready(img); ByteArrayOutputStream z = new ByteArrayOutputStream(); try (OutputStream o = new GZIPOutputStream(z)) { o.write(r); }
        is("start-up file is packed for the printer", r.length == img.length + 34 + 8 + 9 && (r[34 + 1] & 255) == 0xAC && ((r[34 + 6] & 255) << 8 | r[34 + 7] & 255) == img.length - 8); is("packed and compressed copies are accepted too", Arrays.equals(Startup.ready(r), r) && Arrays.equals(Startup.ready(z.toByteArray()), r)); is("a file for another printer, or any other file, is refused", refused(other) && refused(new byte[2000]) && !Startup.looks("%PDF-1.4 and more".getBytes(), 16));
    }
    public static void main(String[] a) throws Exception { printer(a[0], a[1]); ScannerTest.run(); straighten(); pdf(); startup(); System.out.println(bad == 0 ? "ALL AS EXPECTED" : bad + " WRONG"); System.exit(bad == 0 ? 0 : 1); }
}