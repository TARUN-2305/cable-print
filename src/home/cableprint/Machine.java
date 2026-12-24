package home.cableprint;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.hardware.usb.*;
import android.os.*;
import java.io.*;
import java.util.List;

/** Slow work with the scanner and printer. Never call from the screen thread. */
final class Machine {
    static final String PERMISSION = "home.cableprint.USB_PERMISSION";
    interface Say { void to(String status); }
    interface Finder { UsbDevice find(UsbManager m); }
    private final Context c; private final UsbManager usb; private final Say show; private final Ledm.Log note;
    Machine(Context c, Say show, Ledm.Log note) { this.c = c; usb = (UsbManager) c.getSystemService(Context.USB_SERVICE); this.show = show; this.note = note; }

    /** Waits for the machine and for permission to use it. */
    private UsbDevice allowed(Finder w, String what, int seconds) throws IOException {
        String asked = null;
        for (long end = SystemClock.elapsedRealtime() + seconds * 1000L; SystemClock.elapsedRealtime() < end; rest(300)) {
            UsbDevice d = w.find(usb); if (d == null) continue; if (usb.hasPermission(d)) return d;
            if (!d.getDeviceName().equals(asked)) { asked = d.getDeviceName(); show.to("Tap OK to allow the " + what); usb.requestPermission(d, PendingIntent.getBroadcast(c, 0, new Intent(PERMISSION).setPackage(c.getPackageName()), Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0)); }
        }
        throw new IOException(asked != null ? "permission was not given" : "the " + what + " is not connected");
    }
    static void rest(int ms) throws IOException { try { Thread.sleep(ms); } catch (InterruptedException e) { throw new IOException("stopped"); } }

    /** Scanning is safe to repeat, so a cable slip restarts the page by itself. */
    byte[] scan(boolean colour) throws IOException {
        for (int go = 1; ; go++) {
            show.to("Getting the scanner ready"); UsbDevice d = allowed(UsbPipe::find, "scanner", go == 1 ? 15 : 40);
            try { return scanOnce(d, colour); }
            catch (IOException e) {
                note.say("Scan try " + go + ": " + e.getMessage()); rest(700); UsbDevice now = UsbPipe.find(usb); boolean slipped = now == null || !now.getDeviceName().equals(d.getDeviceName());
                if (!slipped || go == 3) throw slipped ? new IOException("the cable kept slipping. Push the adapter in fully, rest the phone flat and scan again") : e;
                show.to("The cable slipped. Waiting for it to come back");
            }
        }
    }
    private byte[] scanOnce(UsbDevice d, boolean colour) throws IOException {
        IOException first = null;
        for (int kind = 0; kind < 2; kind++) {
            boolean started = false;
            try (UsbPipe p = new UsbPipe(usb, d, kind)) { Ledm l = new Ledm(new Http(p), note); l.prepare(); started = true; show.to("Scanning. Keep the lid closed"); return l.scan(colour); }
            catch (IOException e) { if (started || kind == 1) throw first != null && !started ? first : e; first = e; note.say("Channel " + kind + ": " + e.getMessage()); }
        }
        throw first;
    }

    private Printer printer() throws IOException { return new Printer(usb, allowed(Printer::find, "printer", 20)); }

    /** The LaserJet forgets its start-up file when switched off, so send it when needed. */
    private void wake() throws IOException {
        show.to("Getting the printer ready"); boolean ready;
        try (Printer p = printer()) { String id = p.deviceId(); ready = id.contains("FWVER"); note.say("Printer " + (ready ? "awake" : "asleep") + ", status " + p.status()); if (!ready) { byte[] f = Startup.load(c); show.to("Waking the printer up"); p.send(f, x -> { }); } }
        for (long end = SystemClock.elapsedRealtime() + 45000; !ready; ) {
            if (SystemClock.elapsedRealtime() > end) throw new IOException("the printer did not wake up. Nothing was printed"); rest(2500); if (Printer.find(usb) == null) continue;
            try (Printer p = printer()) { ready = p.deviceId().contains("FWVER"); } catch (IOException e) { note.say("Waiting: " + e.getMessage()); }
        }
    }
    void printTest() throws IOException { print(java.util.Collections.singletonList(TestPage.make(c)), java.util.Collections.singletonList(300), false, "page"); }
    private void send(byte[] job, String what) throws IOException {
        try (Printer p = printer()) {
            int s = p.status(); if (s >= 0 && (s & 0x20) != 0) throw new IOException("the printer is out of paper. Add A4 paper, then print the pages that are missing");
            show.to(what); try { p.send(job, x -> { }); } catch (IOException e) { throw new IOException("sending was cut off, so this page may be incomplete. Check the paper and cable, switch the printer off and on, then print it again"); }
            note.say(what + ": sent, status " + p.status());
        }
    }
    /** files may contain null for a blank side. Each side is sent once and never repeated. */
    void print(List<File> files, List<Integer> dpi, boolean darker, String side) throws IOException {
        wake(); byte[] tone = Tone.make();
        for (int i = 0; i < files.size(); i++) {
            String what = "Printing " + side + " " + (i + 1) + " of " + files.size(); show.to("Preparing " + side + " " + (i + 1) + " of " + files.size());
            byte[] job;
            try { job = Xqx.job(Xqx.bits(rows(files.get(i), dpi.get(i), darker), tone)); if (i > 0 || files.size() > 1) note.say(side + " " + (i + 1) + " is " + job.length / 1024 + " KB"); send(job, what); }
            catch (IOException e) { throw i == 0 ? e : new IOException(e.getMessage() + ". " + i + " of " + files.size() + " were already sent"); }
        }
    }
    static Xqx.Rows rows(File f, int dpi, boolean darker) throws IOException {
        if (f == null) return (y, n, g) -> java.util.Arrays.fill(g, 0, n * Xqx.W, (byte) 255);
        Bitmap src = Store.open(f, 1), band = Bitmap.createBitmap(Xqx.W, 128, Bitmap.Config.ARGB_8888); Canvas q = new Canvas(band); Paint p = new Paint(Paint.FILTER_BITMAP_FLAG); int[] px = new int[Xqx.W * 128], lut = new int[256];
        for (int i = 0; i < 256; i++) lut[i] = darker ? Math.max(0, Math.min(255, (i - 55) * 255 / 170)) : i;
        boolean turn = src.getWidth() > src.getHeight() && src.getWidth() * 600f / dpi > Xqx.W; float sw = turn ? src.getHeight() : src.getWidth(), sh = turn ? src.getWidth() : src.getHeight(), real = 600f / dpi, k = Math.min(real, Math.min(Xqx.W / sw, Xqx.H / sh));
        if (k < real && sw * real <= 5200 && sh * real <= 7100) { Bitmap s = Store.open(f, 4); float z = s.getWidth() / (float) src.getWidth(), a = Xqx.W / real * z, b = Xqx.H / real * z; if (Auto.clear(Store.grey(s), s.getWidth(), s.getHeight(), turn ? b : a, turn ? a : b)) k = real; s.recycle(); }
        Matrix m = new Matrix(); m.postTranslate(-src.getWidth() / 2f, -src.getHeight() / 2f); if (turn) m.postRotate(90); m.postScale(k, k); m.postTranslate(Xqx.W / 2f, Xqx.H / 2f);
        return (y, n, g) -> {
            band.eraseColor(Color.WHITE); q.save(); q.translate(0, -y); q.drawBitmap(src, m, p); q.restore(); band.getPixels(px, 0, Xqx.W, 0, 0, Xqx.W, n);
            for (int i = 0; i < n * Xqx.W; i++) { int v = px[i]; g[i] = (byte) lut[(77 * (v >> 16 & 255) + 150 * (v >> 8 & 255) + 29 * (v & 255)) >> 8]; }
            if (y + n >= Xqx.H) { src.recycle(); band.recycle(); }
        };
    }
}