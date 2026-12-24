package home.cableprint;

import android.app.*;
import android.os.*;
import java.io.*;
import java.nio.file.Files;

/** Runs inside Cable Print on a virtual phone: draws the test page and turns it into print data, without a printer. */
public class OnPhone extends Instrumentation {
    private final StringBuilder out = new StringBuilder();
    private void is(String what, boolean good) { out.append(good ? "ok " : "WRONG ").append(what).append('\n'); }

    @Override public void onCreate(Bundle b) { super.onCreate(b); start(); }
    @Override public void onStart() {
        try {
            File dir = getTargetContext().getCacheDir(); long t = SystemClock.elapsedRealtime(); File page = TestPage.make(getTargetContext()); byte[] tone = Tone.make(), bits = Xqx.bits(Machine.rows(page, 300, false), tone), job = Xqx.job(bits); t = SystemClock.elapsedRealtime() - t;
            Files.write(new File(dir, "testpage.prn").toPath(), job); is("the test page becomes " + job.length / 1024 + " KB of print data in " + t + " ms", job.length > 20000);
            double last = -1; boolean steady = true; StringBuilder s = new StringBuilder(); for (int i = 0; i <= 10; i++) { double k = ink(bits, 260 + i * 180, 1040, 140, 160); steady &= k > last; last = k; s.append(Math.round(k * 100)).append(' '); }
            is("each grey box is darker than the one before: " + s + "% ink", steady && last > 0.97); is("the frame is printed on all four sides", ink(bits, 149, 1500, 3, 100) > 0.9 && ink(bits, 2329, 1500, 3, 100) > 0.9 && ink(bits, 1000, 149, 100, 3) > 0.9 && ink(bits, 1000, 3357, 100, 3) > 0.9);
            is("a start-up file copied in by cable is picked up", Startup.have(getTargetContext()) && Startup.load(getTargetContext()).length > 1000);
            is("a blank side has no ink", ink(Xqx.bits(Machine.rows(null, 300, false), tone), 100, 100, 2200, 3300) == 0);
        } catch (Throwable e) { is(e.toString(), false); }
        Bundle b = new Bundle(); b.putString("report", out.toString()); finish(Activity.RESULT_OK, b);
    }
    /** Share of ink in a box given in the test page's own 300 dpi dots. */
    private static double ink(byte[] bits, int x, int y, int w, int h) {
        long n = 0, all = 0; int X = x * 2 - (4960 - Xqx.W) / 2, Y = y * 2 - (7016 - Xqx.H) / 2, line = Xqx.W / 4;
        for (int r = Math.max(0, Y); r < Math.min(Xqx.H, Y + h * 2); r++) for (int c = Math.max(0, X); c < Math.min(Xqx.W, X + w * 2); c++) { n += bits[r * line + c / 4] >> (6 - 2 * (c & 3)) & 3; all += 3; }
        return n / (double) all;
    }
}
