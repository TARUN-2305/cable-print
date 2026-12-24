package home.cableprint;

import android.content.Context;
import android.graphics.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.text.SimpleDateFormat;
import java.util.*;
import org.json.*;

/** The open document: its name and pages, kept on disk so nothing is lost if the app closes. */
final class Store {
    static final class Page { String id; int dpi = 300; Edit edit; long version; }
    private static Store one;
    static synchronized Store get(Context c) { if (one == null) one = new Store(c.getApplicationContext()); return one; }

    /** Safe to read from any thread while the screen changes it. */
    final List<Page> pages = new java.util.concurrent.CopyOnWriteArrayList<>(); String title; private final File dir; private final Context c; private long lastId;

    private Store(Context c) {
        this.c = c; dir = new File(c.getFilesDir(), "pages"); dir.mkdirs(); title = freshTitle(); File f = new File(dir, "pages.json");
        try {
            if (f.exists()) {
                JSONObject o = new JSONObject(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8)); title = o.getString("title"); JSONArray a = o.getJSONArray("pages");
                for (int i = 0; i < a.length(); i++) { JSONObject q = a.getJSONObject(i); Page p = new Page(); p.id = q.getString("id"); p.dpi = q.getInt("dpi"); p.version = q.getLong("version"); if (q.has("edit")) p.edit = Edit.of(q.getJSONObject("edit"));
                    if (orig(p).exists()) { if (p.edit != null && !out(p).exists()) p.edit = null; pages.add(p); } }
                Set<String> keep = new HashSet<>(); keep.add("pages.json"); for (Page p : pages) { keep.add(orig(p).getName()); keep.add(out(p).getName()); }
                File[] all = dir.listFiles(); if (all != null) for (File x : all) if (!keep.contains(x.getName())) x.delete();
            } else { File[] old = dir.listFiles((d, n) -> n.matches("\\d+\\.jpg")); if (old != null) { Arrays.sort(old); for (File x : old) { Page p = new Page(); p.id = x.getName().replace(".jpg", ""); pages.add(p); } } save(); }
        } catch (IOException | JSONException e) { android.util.Log.e("CablePrint", "page list", e); }
    }
    static String freshTitle() { return "Scan " + new SimpleDateFormat("d MMM yyyy", Locale.ENGLISH).format(new Date()); }
    File orig(Page p) { return new File(dir, p.id + ".jpg"); }
    File out(Page p) { return new File(dir, p.id + ".out.jpg"); }
    /** What the page looks like now. */
    File file(Page p) { return p.edit == null ? orig(p) : out(p); }

    synchronized void save() {
        try {
            JSONArray a = new JSONArray(); for (Page p : pages) { JSONObject o = new JSONObject().put("id", p.id).put("dpi", p.dpi).put("version", p.version); if (p.edit != null) o.put("edit", p.edit.json()); a.put(o); }
            write(new File(dir, "pages.json"), new JSONObject().put("title", title).put("pages", a).toString().getBytes(StandardCharsets.UTF_8));
        } catch (IOException | JSONException e) { android.util.Log.e("CablePrint", "save list", e); }
    }
    private static void write(File f, byte[] b) throws IOException { File t = new File(f.getPath() + ".tmp"); Files.write(t.toPath(), b); Files.move(t.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING); }
    /** Writes the picture; the caller adds the page to the list on the screen thread. */
    synchronized Page make(byte[] jpg, int dpi) throws IOException { Page p = new Page(); lastId = Math.max(lastId + 1, System.currentTimeMillis()); p.id = "" + lastId; p.dpi = dpi; write(orig(p), jpg); return p; }
    void forget(Page p) { if (!pages.contains(p)) { orig(p).delete(); out(p).delete(); } }

    static Bitmap open(File f, int sample) throws IOException { BitmapFactory.Options o = new BitmapFactory.Options(); o.inSampleSize = sample; Bitmap b = BitmapFactory.decodeFile(f.getPath(), o); if (b == null) throw new IOException("the page could not be opened"); return b; }
    static byte[] jpeg(Bitmap b, int q) throws IOException { ByteArrayOutputStream o = new ByteArrayOutputStream(1 << 20); if (!b.compress(Bitmap.CompressFormat.JPEG, q, o)) throw new IOException("the page could not be saved"); return o.toByteArray(); }
    /** Applies an edit to a page. Slow, so never on the screen thread. */
    void apply(Page p, Edit e) throws IOException {
        if (e == null || e.nothing()) { p.edit = null; out(p).delete(); }
        else { Bitmap s = open(orig(p), 1), r = e.render(s); s.recycle(); byte[] j = jpeg(r, 93); r.recycle(); write(out(p), j); p.edit = e; }
        p.version++; save();
    }
    /** Small grey copy for finding tilt and edges. */
    static byte[] grey(Bitmap b) { int w = b.getWidth(), h = b.getHeight(); int[] p = new int[w * h]; b.getPixels(p, 0, w, 0, 0, w, h); byte[] g = new byte[p.length]; for (int i = 0; i < p.length; i++) { int c = p[i]; g[i] = (byte) ((77 * (c >> 16 & 255) + 150 * (c >> 8 & 255) + 29 * (c & 255)) >> 8); } return g; }
    float tilt(Page p) throws IOException { Bitmap b = open(orig(p), 4); float t = Auto.tilt(grey(b), b.getWidth(), b.getHeight()); b.recycle(); return t; }

    /** Puts up to four pages on one A4 sheet at real size, shrinking only if they do not fit. */
    Page combine(List<Page> list) throws IOException {
        int W = 2480, H = 3508, m = 118, gap = 90, n = list.size(); List<Bitmap> b = new ArrayList<>(); float k = 1; int ch = (H - 2 * m - gap * (n - 1)) / n;
        for (Page p : list) {
            Bitmap x = open(file(p), 1);
            if (p.edit == null || p.edit.crop == null) {                    // a card scanned on the full glass: keep only the card
                Bitmap s = open(file(p), 4); float[] r = new Auto(grey(s), s.getWidth(), s.getHeight()).box(0); s.recycle();
                if (r != null && (r[2] - r[0]) * (r[3] - r[1]) < 0.45f) { int w = x.getWidth(), h = x.getHeight(), l = Math.max(0, Math.round((r[0] + 0.5f) * w)), t = Math.max(0, Math.round((r[1] + 0.5f) * h)), R = Math.min(w, Math.round((r[2] + 0.5f) * w)), B = Math.min(h, Math.round((r[3] + 0.5f) * h)); if (R - l > 80 && B - t > 80) x = Bitmap.createBitmap(x, l, t, R - l, B - t); }
            }
            float real = 300f / p.dpi; k = Math.min(k, Math.min((W - 2f * m) / (x.getWidth() * real), ch / (x.getHeight() * real))); b.add(x);
        }
        Bitmap o = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888); Canvas q = new Canvas(o); q.drawColor(Color.WHITE); Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
        for (int i = 0; i < n; i++) { Bitmap x = b.get(i); float s = k * 300f / list.get(i).dpi, w = x.getWidth() * s, h = x.getHeight() * s, l = (W - w) / 2, t = m + i * (ch + gap) + (ch - h) / 2; q.drawBitmap(x, null, new RectF(l, t, l + w, t + h), paint); x.recycle(); }
        byte[] j = jpeg(o, 95); o.recycle(); return make(j, 300);
    }

    /** Brings in pictures and PDFs from other apps. */
    List<Page> bring(List<Uri> uris) throws IOException {
        List<Page> r = new ArrayList<>();
        for (Uri u : uris) {
            if (u == null || !"content".equals(u.getScheme())) throw new IOException("that file cannot be opened");
            byte[] head = new byte[4]; try (InputStream i = c.getContentResolver().openInputStream(u)) { if (i == null) throw new IOException("that file cannot be opened"); int k = 0, q; while (k < 4 && (q = i.read(head, k, 4 - k)) > 0) k += q; }
            if (new String(head, StandardCharsets.US_ASCII).equals("%PDF")) {     // the type other apps report is not reliable
                File t = File.createTempFile("incoming", ".pdf", c.getCacheDir());
                try {
                    try (InputStream i = c.getContentResolver().openInputStream(u)) { Files.copy(i, t.toPath(), StandardCopyOption.REPLACE_EXISTING); }
                    try (ParcelFileDescriptor f = ParcelFileDescriptor.open(t, ParcelFileDescriptor.MODE_READ_ONLY); android.graphics.pdf.PdfRenderer d = new android.graphics.pdf.PdfRenderer(f)) {
                        for (int i = 0; i < d.getPageCount(); i++) try (android.graphics.pdf.PdfRenderer.Page g = d.openPage(i)) {
                            float k = Math.min(300f / 72, 4200f / Math.max(g.getWidth(), g.getHeight())); Bitmap b = Bitmap.createBitmap(Math.max(1, Math.round(g.getWidth() * k)), Math.max(1, Math.round(g.getHeight() * k)), Bitmap.Config.ARGB_8888); b.eraseColor(Color.WHITE);
                            g.render(b, null, null, android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_PRINT); r.add(make(jpeg(b, 93), Math.round(72 * k))); b.recycle(); }
                    } catch (SecurityException e) { throw new IOException("that PDF is locked with a password"); }
                } finally { t.delete(); }
            } else {
                Bitmap b = ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.getContentResolver(), u), (d, i, s) -> { d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE); int w = i.getSize().getWidth(), h = i.getSize().getHeight(), big = Math.max(w, h); if (big > 4200) d.setTargetSize(Math.max(1, w * 4200 / big), Math.max(1, h * 4200 / big)); });
                if (b.hasAlpha()) { Bitmap o = Bitmap.createBitmap(b.getWidth(), b.getHeight(), Bitmap.Config.ARGB_8888); Canvas q = new Canvas(o); q.drawColor(Color.WHITE); q.drawBitmap(b, 0, 0, null); b = o; }
                double s = Math.min(b.getWidth(), b.getHeight()) / 8.27, l = Math.max(b.getWidth(), b.getHeight()) / 11.69; r.add(make(jpeg(b, 95), Math.max(20, (int) Math.ceil(Math.max(s, l))))); b.recycle();
            }
        }
        return r;
    }
}