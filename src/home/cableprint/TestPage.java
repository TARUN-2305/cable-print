package home.cableprint;

import android.content.Context;
import android.graphics.*;
import java.io.*;
import java.nio.file.Files;

/** A page that shows whether the printer is healthy: sharp text, even greys, straight lines and true size. */
final class TestPage {
    static File make(Context c) throws IOException {
        Bitmap b = draw(); File f = new File(c.getCacheDir(), "testpage.jpg"); Files.write(f.toPath(), Store.jpeg(b, 95)); b.recycle(); return f;
    }
    static Bitmap draw() {
        Bitmap b = Bitmap.createBitmap(2480, 3508, Bitmap.Config.ARGB_8888); Canvas q = new Canvas(b); q.drawColor(Color.WHITE); Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), t = new Paint(Paint.ANTI_ALIAS_FLAG); t.setColor(Color.BLACK);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(5); q.drawRect(150, 150, 2330, 3358, p); p.setStyle(Paint.Style.FILL);
        t.setTextAlign(Paint.Align.CENTER); t.setTypeface(Typeface.DEFAULT_BOLD); t.setTextSize(120); q.drawText("Cable Print test page", 1240, 340, t); t.setTypeface(Typeface.DEFAULT); t.setTextSize(48); q.drawText("Printed from a phone, without a computer", 1240, 430, t); t.setTextAlign(Paint.Align.LEFT);
        int y = head(q, t, 560, "1. Text should be sharp, even the smallest line"); for (int s : new int[]{26, 34, 46, 60}) { t.setTextSize(s); y += s + 24; q.drawText("The quick brown fox jumps over the lazy dog 0123456789", 240, y, t); }
        y = head(q, t, y + 150, "2. Each grey box should be darker than the one before") + 40; for (int i = 0; i <= 10; i++) { p.setColor(Color.rgb(255 - i * 255 / 10, 255 - i * 255 / 10, 255 - i * 255 / 10)); q.drawRect(240 + i * 180, y, 420 + i * 180, y + 220, p); }
        p.setColor(Color.BLACK); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(3); q.drawRect(240, y, 2220, y + 220, p); p.setStyle(Paint.Style.FILL);
        y = head(q, t, y + 370, "3. This block should be even, with no white streaks") + 40; p.setColor(Color.rgb(150, 150, 150)); q.drawRect(240, y, 2220, y + 320, p); p.setColor(Color.BLACK);
        y = head(q, t, y + 470, "4. Lines should be complete") + 40; for (int i = 0; i < 60; i++) { p.setStrokeWidth(1 + i / 12); q.drawLine(240 + i * 33, y, 240 + i * 33, y + 180, p); }
        y = head(q, t, y + 330, "5. This bar should measure 10 cm") + 40; p.setStrokeWidth(5); float cm = 300 / 2.54f; q.drawLine(240, y + 30, 240 + 10 * cm, y + 30, p); for (int i = 0; i <= 10; i++) q.drawLine(240 + i * cm, y, 240 + i * cm, y + 60, p);
        return b;
    }
    private static int head(Canvas q, Paint t, int y, String s) { t.setTypeface(Typeface.DEFAULT_BOLD); t.setTextSize(54); q.drawText(s, 240, y, t); t.setTypeface(Typeface.DEFAULT); return y; }
}