package home.cableprint;
import java.io.*; import java.nio.file.*; import java.util.*;
/** Pretends to be the DeskJet 2130, including its bad moods. */
public class ScannerTest implements Http.Pipe {
    final ArrayDeque<byte[]> q = new ArrayDeque<>(); final byte[] jpg; final String mode; int polls, busy; String posted = ""; boolean cancelled;
    ScannerTest(byte[] j, String m) { jpg = j; mode = m; busy = m.equals("busy") ? 2 : 0; if (m.equals("junk")) q.add("left over rubbish\r\n".getBytes()); }
    public int read(byte[] b, int ms) { byte[] x = q.poll(); if (x == null) return -1; System.arraycopy(x, 0, b, 0, x.length); return x.length; }
    void send(byte[] all, int pkt) { for (int i = 0; i < all.length; i += pkt) q.add(Arrays.copyOfRange(all, i, Math.min(all.length, i + pkt))); if (mode.equals("zlp")) q.add(new byte[0]); }
    void xml(String code, String extra, String body, boolean chunk) {
        String h = "HTTP/1.1 " + code + "\r\nServer: HP\r\n" + extra;
        if (chunk) { StringBuilder s = new StringBuilder(h + "Transfer-Encoding: chunked\r\n\r\n"); for (int i = 0; i < body.length(); i += 100) { String p = body.substring(i, Math.min(body.length(), i + 100)); s.append(Integer.toHexString(p.length())).append("\r\n").append(p).append("\r\n"); } send((s + "0\r\n\r\n").getBytes(), 7); }
        else send((h + "Content-Length: " + body.length() + "\r\n\r\n" + body).getBytes(), 512);
    }
    public void write(byte[] w) throws IOException {
        String r = new String(w, "ISO-8859-1"), l = r.substring(0, r.indexOf("\r\n"));
        if (l.startsWith("GET /Scan/ScanCaps")) xml("200 OK", "", "<ScanCaps xmlns=\"x\"><DeviceCaps/><Platen><InputSourceCaps><MinWidth>8</MinWidth><MaxWidth>2550</MaxWidth><MaxHeight>3507</MaxHeight></InputSourceCaps></Platen></ScanCaps>", true);
        else if (l.startsWith("GET /Scan/Status")) xml("200 OK", "", "<ScanStatus><ScannerState>" + (busy-- > 0 ? "BusyWithScanJob" : "Idle") + "</ScannerState></ScanStatus>", false);
        else if (l.startsWith("POST /Scan/Jobs")) { posted = r; if (mode.equals("refuse")) xml("409 Conflict", "", "no", false); else xml("201 Created", "Location: http://localhost/Jobs/JobList/2\r\n", "", false); }
        else if (l.startsWith("PUT /Jobs/JobList/2")) { cancelled = true; xml("200 OK", "", "", false); }
        else if (l.startsWith("GET /Jobs/JobList/2")) { boolean ready = ++polls > 2; String pg = mode.equals("cancel") && ready ? "CanceledByDevice" : ready ? "ReadyToUpload" : "PreparingScan";
            xml("200 OK", "", "<j:Job xmlns:j=\"y\"><j:JobState>Processing</j:JobState><ScanJob><PreScanPage><PageState>" + pg + "</PageState><BufferInfo><ImageWidth>2550</ImageWidth><ImageHeight>3507</ImageHeight></BufferInfo><BinaryURL>/Scan/Jobs/2/Pages/1</BinaryURL></PreScanPage></ScanJob></j:Job>", true); }
        else if (l.startsWith("GET /Scan/Jobs/2/Pages/1")) { ByteArrayOutputStream o = new ByteArrayOutputStream(); o.write("HTTP/1.1 200 OK\r\nContent-Type: image/jpeg\r\nTransfer-Encoding: chunked\r\n\r\n".getBytes());
            int stop = mode.equals("cut") ? jpg.length / 2 : jpg.length;
            for (int i = 0; i < stop; i += 5000) { int n = Math.min(5000, jpg.length - i); o.write((Integer.toHexString(n) + "\r\n").getBytes()); o.write(jpg, i, n); o.write("\r\n".getBytes()); }
            if (stop == jpg.length) o.write("0\r\n\r\n".getBytes()); send(o.toByteArray(), 512); }
        else xml("404 Not Found", "", "", false);
    }
    static void run() throws Exception {
        java.awt.image.BufferedImage p = new java.awt.image.BufferedImage(2550, 3507, java.awt.image.BufferedImage.TYPE_INT_RGB); java.awt.Graphics2D g = p.createGraphics(); g.setColor(java.awt.Color.WHITE); g.fillRect(0, 0, 2550, 3507); g.setColor(java.awt.Color.DARK_GRAY); for (int y = 200; y < 3300; y += 60) g.fillRect(200, y, 900 + y * 7 % 1100, 14); ByteArrayOutputStream o = new ByteArrayOutputStream(); javax.imageio.ImageIO.write(p, "jpg", o); byte[] real = o.toByteArray();
        for (String m : new String[]{"normal", "junk", "zlp", "busy", "noheight", "refuse", "cancel", "cut"}) {
            byte[] j = real.clone(); int sof = 2; while (!((j[sof] & 255) == 0xFF && (j[sof + 1] & 255) == 0xC0)) sof++; if (m.equals("noheight")) j[sof + 5] = j[sof + 6] = 0;
            ScannerTest s = new ScannerTest(j, m); boolean good = !(m.equals("refuse") || m.equals("cancel") || m.equals("cut"));
            try { Ledm l = new Ledm(new Http(s), x -> { }); l.prepare(); byte[] got = l.scan(true); AllTests.is("scanner, " + m + ": picture arrives whole", good && Arrays.equals(got, real) && l.height == 3507); }
            catch (IOException e) { AllTests.is("scanner, " + m + ": stops with \"" + e.getMessage() + "\"", !good && (m.equals("refuse") || s.cancelled)); }
        }
    }
}