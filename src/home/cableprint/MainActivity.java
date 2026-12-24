package home.cableprint;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.*;
import android.hardware.usb.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.util.LruCache;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;

public class MainActivity extends Activity {
    static volatile boolean alive;
    static final ExecutorService io = Executors.newSingleThreadExecutor(), machine = Executors.newSingleThreadExecutor(), pics = Executors.newFixedThreadPool(2);
    private static final String FOLDER = "Download/Cable Print";
    private static final String[][] AI = {{"ChatGPT", "com.openai.chatgpt"}, {"Gemini", "com.google.android.apps.bard"}, {"Claude", "com.anthropic.claude"}};
    private static final String KEEP = " Keep every word, number, name, signature, stamp and photo exactly as it is. Do not guess anything you cannot read; tell me about it instead. Return each page as its own full-page image at the highest quality, in the same order.";
    private static final String[][] ASK = {
        {"Clean up", "Clean up these scanned pages: remove stains, shadows, dust, creases and punch holes, and make the paper plain white." + KEEP},
        {"Restore", "Restore these scanned pages where they are faded or damaged, so the writing is dark and easy to read." + KEEP},
        {"Get the text", "Read these scanned pages and give me all the text in its original language, keeping the layout and tables. Mark anything you cannot read as [unclear]. Do not guess."},
        {"Translate", "Translate these scanned pages into English, keeping the layout. Leave names, numbers and dates exactly as they are. Mark anything you cannot read as [unclear]. Do not guess."},
        {"My own", ""}};
    private final Handler main = new Handler(Looper.getMainLooper()); private final LruCache<String, Bitmap> thumbs = new LruCache<String, Bitmap>(24 << 20) { @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); } };
    private final Map<String, Uri> saved = new HashMap<>(); private final Set<String> picked = new LinkedHashSet<>(); private final Deque<Long> drops = new ArrayDeque<>();
    private Ui ui; private Store store; private UsbManager usb; private Machine work; private FrameLayout root; private LinearLayout top, bottom, warn, grid; private ScrollView scroll; private TextView status, colour; private ImageView plug; private ProgressBar bar; private Button fab; private View snack; private Runnable snackGone;
    private boolean busy, printerOn, scannerOn, grey, choosing, paused; private int fabMode = -1; private long loggedAt;

    private final BroadcastReceiver events = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (UsbManager.ACTION_USB_DEVICE_DETACHED.equals(i.getAction())) { long now = SystemClock.elapsedRealtime(); drops.add(now); while (!drops.isEmpty() && now - drops.peek() > 60000) drops.poll(); if (now - loggedAt > 5000) { loggedAt = now; note("Cable dropped, " + drops.size() + " times in the last minute"); } }
            main.removeCallbacks(plugs); main.postDelayed(plugs, UsbManager.ACTION_USB_DEVICE_DETACHED.equals(i.getAction()) ? 1800 : 150);
        }
    };
    private final Runnable plugs = this::readPlugs;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); alive = true; usb = (UsbManager) getSystemService(USB_SERVICE); store = Store.get(this); grey = prefs().getBoolean("grey", false); work = new Machine(getApplicationContext(), s -> main.post(() -> { if (busy) status.setText(s); }), this::note); build();
        IntentFilter f = new IntentFilter(Machine.PERMISSION); f.addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED); f.addAction(UsbManager.ACTION_USB_DEVICE_DETACHED); if (Build.VERSION.SDK_INT >= 33) registerReceiver(events, f, RECEIVER_NOT_EXPORTED); else registerReceiver(events, f);
        note("App " + version() + " opened on " + Build.MANUFACTURER + " " + Build.MODEL + ", Android " + Build.VERSION.RELEASE); io.execute(this::sweep); if (b == null) incoming(getIntent());
    }
    private String version() { try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (PackageManager.NameNotFoundException e) { return "?"; } }
    private boolean canHost() { return getPackageManager().hasSystemFeature(PackageManager.FEATURE_USB_HOST); }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); incoming(i); }
    @Override protected void onResume() { super.onResume(); paused = false; readPlugs(); draw(); }
    @Override protected void onPause() { paused = true; super.onPause(); }
    @Override protected void onDestroy() { alive = false; unregisterReceiver(events); main.removeCallbacksAndMessages(null); super.onDestroy(); }
    @Override public void onConfigurationChanged(Configuration n) { super.onConfigurationChanged(n); if (!busy) recreate(); }
    @Override public void onBackPressed() { if (choosing) stopChoosing(); else super.onBackPressed(); }
    private SharedPreferences prefs() { return getSharedPreferences("settings", MODE_PRIVATE); }

    // ---- layout
    private void build() {
        ui = new Ui(this); getWindow().setNavigationBarColor(ui.bar); root = new FrameLayout(this); root.setBackgroundColor(ui.surface); LinearLayout all = ui.col(); root.addView(all, new FrameLayout.LayoutParams(-1, -1));
        top = ui.row(); all.addView(top, ui.at(-1, 64, 0, 4, 0, 4, 0));
        LinearLayout line = ui.row(); plug = new ImageView(this); plug.setImageDrawable(ui.icon(R.drawable.ic_usb, ui.soft)); line.addView(plug, ui.at(22, 22, 0, 16, 0, 10, 0)); status = ui.text("", 15, ui.ink, false); status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE); line.addView(status, ui.at(0, -2, 1, 0, 4, 8, 4));
        colour = ui.chip("", () -> { grey = !grey; prefs().edit().putBoolean("grey", grey).apply(); colour.setText(grey ? "Grey" : "Colour"); colour.setContentDescription("Scan in " + (grey ? "grey" : "colour") + ", tap to change"); }); colour.setText(grey ? "Grey" : "Colour"); line.addView(colour, ui.at(-2, -2, 0, 0, 0, 16, 0)); all.addView(line);
        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal); bar.setIndeterminate(true); bar.setVisibility(View.INVISIBLE); all.addView(bar, ui.at(-1, 6, 0, 16, 2, 16, 2));
        warn = ui.row(); warn.setBackground(ui.shape(ui.badBack, 12)); warn.setPadding(ui.dp(16), ui.dp(10), ui.dp(16), ui.dp(10)); warn.addView(ui.text("The cable keeps slipping. Push the adapter in fully and rest the phone flat.", 15, ui.bad, false)); warn.setVisibility(View.GONE); all.addView(warn, ui.at(-1, -2, 0, 16, 4, 16, 4));
        scroll = new ScrollView(this); scroll.setClipToPadding(false); scroll.setPadding(ui.dp(16), ui.dp(8), ui.dp(16), ui.dp(96)); scroll.setFillViewport(true); grid = ui.col(); scroll.addView(grid); all.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        bottom = ui.row(); bottom.setBackgroundColor(ui.bar); bottom.setPadding(ui.dp(8), ui.dp(6), ui.dp(8), ui.dp(8)); Object[][] t = {{R.drawable.ic_save, "Save", (Runnable) () -> fileSheet(false)}, {R.drawable.ic_share, "Share", (Runnable) () -> fileSheet(true)}, {R.drawable.ic_magic, "AI edit", (Runnable) this::aiSheet}, {R.drawable.ic_print, "Print", (Runnable) this::printSheet}};
        for (Object[] o : t) bottom.addView(ui.tile((int) o[0], (String) o[1], (Runnable) o[2]), ui.at(0, -2, 1, 2, 0, 2, 0)); all.addView(bottom);
        fab = ui.filled("Scan", this::scan); fab.setElevation(ui.dp(3)); FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-2, ui.dp(56), Gravity.BOTTOM | Gravity.END); p.setMargins(0, 0, ui.dp(16), ui.dp(92)); root.addView(fab, p); setContentView(root); fabMode = -1;
    }
    private void readPlugs() {
        printerOn = Printer.find(usb) != null; scannerOn = UsbPipe.find(usb) != null; long now = SystemClock.elapsedRealtime(); while (!drops.isEmpty() && now - drops.peek() > 60000) drops.poll(); warn.setVisibility(drops.size() >= 3 ? View.VISIBLE : View.GONE); if (drops.size() >= 3) { main.removeCallbacks(plugs); main.postDelayed(plugs, 15000); } idle();
    }
    private void idle() {
        if (!busy) { status.setText(printerOn && scannerOn ? "Scanner and printer connected" : scannerOn ? "DeskJet connected, ready to scan" : printerOn ? "LaserJet connected, ready to print" : canHost() ? "No printer or scanner connected" : "USB printers do not work on this device"); plug.getDrawable().setTint(printerOn || scannerOn ? ui.good : ui.soft); }
        bar.setVisibility(busy ? View.VISIBLE : View.INVISIBLE);
    }
    private void fab(boolean scanning) { int m = scanning ? 1 : 0; if (m == fabMode) return; fabMode = m; if (scanning) ui.working(fab, "Scanning"); else { ui.rested(fab, "Scan"); ui.lead(fab, R.drawable.ic_scan); } }
    private List<Store.Page> chosen() { List<Store.Page> r = new ArrayList<>(); for (Store.Page p : store.pages) if (picked.isEmpty() || picked.contains(p.id)) r.add(p); return r; }
    private static String count(int n) { return n == 1 ? "1 page" : n + " pages"; }

    private void draw() {
        picked.removeIf(id -> store.pages.stream().noneMatch(p -> p.id.equals(id))); if (store.pages.isEmpty()) choosing = false; top.removeAllViews(); boolean any = !store.pages.isEmpty();
        if (choosing) {
            top.addView(ui.iconButton(R.drawable.ic_close, "Stop choosing", this::stopChoosing)); top.addView(ui.text(picked.size() + " chosen", 20, ui.ink, true), ui.at(0, -2, 1, 8, 0, 0, 0)); top.addView(ui.iconButton(R.drawable.ic_all, "Choose all", () -> { for (Store.Page p : store.pages) picked.add(p.id); draw(); }));
            if (picked.size() >= 2 && picked.size() <= 4) top.addView(ui.iconButton(R.drawable.ic_combine, "Put on one page", this::combine)); if (!picked.isEmpty()) top.addView(ui.iconButton(R.drawable.ic_delete, "Delete chosen pages", () -> remove(chosen())));
        } else {
            TextView t = ui.text(store.title, 20, ui.ink, true); t.setSingleLine(true); t.setEllipsize(android.text.TextUtils.TruncateAt.END); t.setGravity(Gravity.CENTER_VERTICAL); t.setPadding(ui.dp(12), 0, ui.dp(12), 0); t.setBackground(ui.touch(null, 12, ui.ink)); t.setContentDescription("Document name, " + store.title + ", tap to rename"); t.setOnClickListener(Ui.tap(this::rename)); top.addView(t, ui.at(0, 48, 1, 0, 0, 0, 0));
            top.addView(ui.iconButton(R.drawable.ic_add, "Add photos or a PDF", this::pick)); ImageView[] m = new ImageView[1]; m[0] = ui.iconButton(R.drawable.ic_more, "More", () -> menu(m[0])); top.addView(m[0]);
        }
        bottom.setVisibility(any ? View.VISIBLE : View.GONE); ((FrameLayout.LayoutParams) fab.getLayoutParams()).bottomMargin = ui.dp(any ? 92 : 24); fab.requestLayout(); fab(busy && fabMode == 1); fab.setVisibility(choosing ? View.GONE : View.VISIBLE); idle(); grid.removeAllViews(); if (!any) { empty(); return; }
        int cols = getResources().getConfiguration().screenWidthDp >= 600 ? 4 : 2, wide = (getResources().getDisplayMetrics().widthPixels - ui.dp(32) - ui.dp(12) * (cols - 1)) / cols; LinearLayout r = null;
        for (int i = 0; i < store.pages.size(); i++) { if (i % cols == 0) { r = new LinearLayout(this); grid.addView(r, ui.at(-1, -2, 0, 0, 0, 0, 12)); } LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(wide, -2); if (i % cols > 0) q.leftMargin = ui.dp(12); r.addView(card(store.pages.get(i), i, wide), q); }
    }
    private void empty() {
        LinearLayout e = ui.col(); e.setGravity(Gravity.CENTER); e.addView(ui.text("No pages yet", 20, ui.ink, true), ui.at(-2, -2, 0, 0, 0, 0, 8)); TextView t = ui.text("Plug the adapter into the phone and the cable into the DeskJet, put a page on the glass, then tap Scan.", 16, ui.soft, false); t.setGravity(Gravity.CENTER); t.setMaxWidth(ui.dp(300)); e.addView(t); e.addView(ui.tonal("Add photos or a PDF", this::pick), ui.at(-2, -2, 0, 0, 24, 0, 0)); grid.addView(e, new LinearLayout.LayoutParams(-1, 0, 1));
    }
    private View card(Store.Page p, int i, int wide) {
        boolean on = picked.contains(p.id); LinearLayout c = ui.col(); FrameLayout f = new FrameLayout(this); GradientDrawable g = ui.shape(ui.card, 16); g.setStroke(ui.dp(on ? 3 : 1), on ? ui.accent : Ui.alpha(ui.line, 0.35f)); f.setBackground(g); f.setForeground(ui.touch(null, 16, ui.ink)); f.setFocusable(true); ui.springy(f);
        ImageView v = new ImageView(this); v.setScaleType(ImageView.ScaleType.FIT_CENTER); FrameLayout.LayoutParams vp = new FrameLayout.LayoutParams(-1, -1); vp.setMargins(ui.dp(8), ui.dp(8), ui.dp(8), ui.dp(8)); f.addView(v, vp); thumb(p, v);
        f.setContentDescription("Page " + (i + 1) + (on ? ", chosen" : "")); f.setOnClickListener(Ui.tap(() -> { if (choosing) toggle(p); else startActivity(new Intent(this, EditActivity.class).putExtra("id", p.id)); })); f.setOnLongClickListener(x -> { choosing = true; toggle(p); return true; });
        if (choosing) { ImageView k = new ImageView(this); k.setScaleType(ImageView.ScaleType.CENTER); GradientDrawable o = new GradientDrawable(); o.setShape(GradientDrawable.OVAL); o.setColor(on ? ui.accent : Ui.alpha(ui.card, 0.9f)); o.setStroke(ui.dp(2), on ? ui.accent : ui.line); k.setBackground(o); if (on) { Drawable d = ui.icon(R.drawable.ic_check, ui.onAccent); k.setImageDrawable(d); } FrameLayout.LayoutParams kp = new FrameLayout.LayoutParams(ui.dp(30), ui.dp(30)); kp.setMargins(ui.dp(12), ui.dp(12), 0, 0); f.addView(k, kp); }
        c.addView(f, new LinearLayout.LayoutParams(-1, Math.round((wide - ui.dp(16)) * 1.414f) + ui.dp(16))); LinearLayout r = ui.row(); r.addView(ui.text("Page " + (i + 1), 15, ui.ink, true), ui.at(0, -2, 1, 8, 0, 0, 0)); ImageView[] m = new ImageView[1]; m[0] = ui.iconButton(R.drawable.ic_more, "Options for page " + (i + 1), () -> pageMenu(p, m[0])); r.addView(m[0]); c.addView(r); return c;
    }
    private void thumb(Store.Page p, ImageView v) {
        String k = p.id + "/" + p.version; Bitmap b = thumbs.get(k); if (b != null) { v.setImageBitmap(b); return; } File f = store.file(p);
        pics.execute(() -> { try { BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeFile(f.getPath(), o); Bitmap x = Store.open(f, Math.max(1, Integer.highestOneBit(Math.max(1, Math.max(o.outWidth, o.outHeight) / 700)))); main.post(() -> { thumbs.put(k, x); v.setImageBitmap(x); }); } catch (IOException e) { note("Thumbnail: " + e.getMessage()); } });
    }
    private void toggle(Store.Page p) { if (!picked.remove(p.id)) picked.add(p.id); if (picked.isEmpty()) choosing = false; draw(); }
    private void stopChoosing() { choosing = false; picked.clear(); draw(); }

    // ---- menus and small actions
    private void popup(View at, Object... kv) { PopupMenu m = new PopupMenu(this, at, Gravity.END); for (int i = 0; i < kv.length; i += 2) if (kv[i] != null) m.getMenu().add(0, i, i, (String) kv[i]); m.setOnMenuItemClickListener(x -> { ((Runnable) kv[x.getItemId() + 1]).run(); return true; }); m.show(); }
    private void menu(View v) { boolean any = !store.pages.isEmpty(); popup(v, any ? "Choose pages" : null, (Runnable) () -> { choosing = true; draw(); }, "Rename", (Runnable) this::rename, any ? "New document" : null, (Runnable) this::fresh, "How to connect", (Runnable) this::help, "Print a test page", (Runnable) () -> machine("printer", printerOn, () -> { work.printTest(); return null; }, x -> say("Test page sent to the printer", null, null)), "Printer start-up file", (Runnable) this::startupHelp, "Show log", (Runnable) this::showLog); }
    private void pageMenu(Store.Page p, View v) {
        int i = store.pages.indexOf(p); if (i < 0) return;
        popup(v, "Edit", (Runnable) () -> startActivity(new Intent(this, EditActivity.class).putExtra("id", p.id)), i > 0 ? "Move earlier" : null, (Runnable) () -> swap(i, i - 1), i < store.pages.size() - 1 ? "Move later" : null, (Runnable) () -> swap(i, i + 1), p.edit != null ? "Back to original scan" : null, (Runnable) () -> { Edit old = p.edit; edit(p, null, "Back to the original scan", () -> edit(p, old, "Edits restored", null)); }, "Delete", (Runnable) () -> remove(Collections.singletonList(p)));
    }
    private void swap(int a, int b) { Collections.swap(store.pages, a, b); keep(); draw(); }
    private void keep() { io.execute(store::save); }
    private void edit(Store.Page p, Edit e, String done, Runnable undo) { io.execute(() -> { try { store.apply(p, e); main.post(() -> { draw(); say(done, undo == null ? null : "Undo", undo); }); } catch (IOException | OutOfMemoryError x) { main.post(() -> say("Not changed: " + x.getMessage(), null, null)); } }); }
    private void remove(List<Store.Page> gone) {
        List<Store.Page> before = new ArrayList<>(store.pages), list = new ArrayList<>(gone); store.pages.removeAll(list); choosing = false; picked.clear(); keep(); draw();
        say(count(list.size()) + " deleted", "Undo", () -> { List<Store.Page> back = new ArrayList<>(before); for (Store.Page p : store.pages) if (!back.contains(p)) back.add(p); store.pages.clear(); store.pages.addAll(back); keep(); draw(); }); main.postDelayed(() -> io.execute(() -> { for (Store.Page p : list) store.forget(p); }), 12000);
    }
    private void fresh() { List<Store.Page> old = new ArrayList<>(store.pages); String t = store.title; store.pages.clear(); store.title = Store.freshTitle(); keep(); draw(); say("New document started", "Undo", () -> { old.addAll(store.pages); store.pages.clear(); store.pages.addAll(old); store.title = t; keep(); draw(); }); main.postDelayed(() -> io.execute(() -> { for (Store.Page p : old) store.forget(p); }), 12000); }
    private static String clean(String s) { String n = s.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", " ").trim(); return n.isEmpty() ? "Scan" : n.length() > 80 ? n.substring(0, 80).trim() : n; }
    private void rename() { Ui.Sheet s = ui.new Sheet("Document name"); EditText e = ui.field(store.title, true); e.setSelectAllOnFocus(true); s.add(e, 12); s.action(ui.filled("Rename", () -> { store.title = clean(e.getText().toString()); keep(); s.d.dismiss(); draw(); })); s.show(); e.requestFocus(); }
    private void combine() { List<Store.Page> l = chosen(); say("Putting " + count(l.size()) + " on one sheet", null, null); io.execute(() -> { try { Store.Page p = store.combine(l); main.post(() -> { store.pages.add(p); keep(); stopChoosing(); down(); say("Added as page " + store.pages.size(), "Undo", () -> { store.pages.remove(p); keep(); draw(); }); }); } catch (IOException | OutOfMemoryError e) { main.post(() -> say("Not combined: " + e.getMessage(), null, null)); } }); }
    private void down() { scroll.post(() -> scroll.smoothScrollTo(0, grid.getHeight())); }

    // ---- adding pictures and PDFs, including results from AI apps
    private void pick() { startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/*", "application/pdf"}).putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true), 1); }
    @Override protected void onActivityResult(int q, int r, Intent i) { super.onActivityResult(q, r, i); if ((q != 1 && q != 2) || r != RESULT_OK || i == null) return; List<Uri> u = new ArrayList<>(); if (i.getClipData() != null) for (int k = 0; k < i.getClipData().getItemCount(); k++) u.add(i.getClipData().getItemAt(k).getUri()); else if (i.getData() != null) u.add(i.getData()); bring(u); }
    private void incoming(Intent i) {
        if (i == null || (i.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return; List<Uri> u = new ArrayList<>(); if (Intent.ACTION_SEND.equals(i.getAction())) { Uri x = i.getParcelableExtra(Intent.EXTRA_STREAM); if (x != null) u.add(x); } else if (Intent.ACTION_SEND_MULTIPLE.equals(i.getAction())) { ArrayList<Uri> x = i.getParcelableArrayListExtra(Intent.EXTRA_STREAM); if (x != null) u.addAll(x); } else return; setIntent(new Intent()); if (u.isEmpty()) say("There was no picture or PDF to add", null, null); else bring(u);
    }
    private void bring(List<Uri> u) { if (u.isEmpty()) return; say("Adding", null, null); io.execute(() -> { try { List<Uri> rest = new ArrayList<>(); for (Uri x : u) if (x == null || !Startup.take(this, x)) rest.add(x); if (rest.size() < u.size()) { note("Start-up file added"); main.post(() -> say("Printer start-up file added. You can print now", null, null)); } if (rest.isEmpty()) return; List<Store.Page> p = store.bring(rest); main.post(() -> { store.pages.addAll(p); keep(); draw(); down(); say(count(p.size()) + " added", "Undo", () -> { store.pages.removeAll(p); keep(); draw(); }); }); } catch (IOException | RuntimeException | OutOfMemoryError e) { note("Import: " + e); main.post(() -> say("Not added: " + (e.getMessage() == null ? "the file could not be read" : e.getMessage()), null, null)); } }); }

    // ---- scanner and printer
    private interface Result<T> { void got(T t); }
    private <T> void machine(String what, boolean on, Callable<T> job, Result<T> ok) {
        if (busy) { say("Please wait, the last job is still running", null, null); return; }
        if (!on) { say(what.equals("scanner") ? "Connect the DeskJet first: adapter in the phone, cable in the adapter" : "Connect the LaserJet first: adapter in the phone, cable in the adapter", null, null); return; }
        busy = true; getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); idle();
        machine.execute(() -> { T t = null; String bad = null; boolean[] file = {false}; try { t = job.call(); } catch (Exception | OutOfMemoryError e) { note("STOPPED: " + e); file[0] = e instanceof Startup.Missing; bad = e.getMessage() == null ? "something went wrong" : e.getMessage(); } T r = t; String why = bad;
            main.post(() -> { busy = false; getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); fab(false); readPlugs(); if (why == null) { Ui.success(root); ok.got(r); } else if (file[0]) startupHelp(); else new AlertDialog.Builder(this).setTitle(what.equals("scanner") ? "Scan stopped" : "Printing stopped").setMessage(Character.toUpperCase(why.charAt(0)) + why.substring(1) + ".").setPositiveButton("OK", null).show(); }); });
    }
    private void scan() {
        boolean g = grey; if (!busy && scannerOn) fab(true);
        machine("scanner", scannerOn, () -> store.make(work.scan(!g), 300), p -> { store.pages.add(p); keep(); draw(); down(); int n = store.pages.size(); say("Page " + n + " scanned", "Edit", () -> startActivity(new Intent(this, EditActivity.class).putExtra("id", p.id)));
            io.execute(() -> { try { float t = store.tilt(p); if (!Float.isNaN(t) && Math.abs(t) >= 0.4f && p.edit == null) { Edit e = new Edit(); e.angle = t; main.post(() -> say(String.format(Locale.US, "Page %d is tilted by %.1f\u00B0", n, Math.abs(t)), "Straighten", () -> edit(p, e, "Page " + n + " straightened", () -> edit(p, null, "Back to the original scan", null)))); } } catch (IOException | OutOfMemoryError e) { note("Tilt check: " + e.getMessage()); } }); });
    }
    private Switch option(String s, boolean on) { Switch w = new Switch(this); w.setText(s); w.setTextSize(16); w.setTextColor(ui.ink); w.setMinHeight(ui.dp(52)); w.setChecked(on); return w; }
    private void printSheet() {
        List<Store.Page> l = chosen(); int n = l.size(); Ui.Sheet s = ui.new Sheet("Print " + count(n)); s.add(ui.text("A4 paper, black and white. Nothing is cut off: a page that reaches the paper edge is made slightly smaller.", 15, ui.soft, false), 0); int[] copies = {1}; LinearLayout r = ui.row(); r.addView(ui.text("Copies", 16, ui.ink, false), ui.at(0, -2, 1, 0, 0, 0, 0)); TextView c = ui.text("1", 18, ui.ink, true); c.setGravity(Gravity.CENTER);
        r.addView(ui.iconButton(R.drawable.ic_minus, "Fewer copies", () -> { copies[0] = Math.max(1, copies[0] - 1); c.setText("" + copies[0]); })); r.addView(c, ui.at(44, -2, 0, 0, 0, 0, 0)); r.addView(ui.iconButton(R.drawable.ic_add, "More copies", () -> { copies[0] = Math.min(20, copies[0] + 1); c.setText("" + copies[0]); })); s.add(r, 8);
        Switch both = option("Front and back", n > 1 && prefs().getBoolean("both", false)), dark = option("Darker text, whiter paper", prefs().getBoolean("darker", true)); if (n > 1) s.add(both, 0); s.add(dark, 0);
        s.action(ui.filled("Print", () -> { if (busy || !printerOn) { s.d.dismiss(); machine("printer", printerOn, () -> null, x -> { }); return; } prefs().edit().putBoolean("darker", dark.isChecked()).apply(); if (n > 1) prefs().edit().putBoolean("both", both.isChecked()).apply(); s.d.dismiss(); print(l, copies[0], both.isChecked() && n > 1, dark.isChecked()); })); s.show();
    }
    private void print(List<Store.Page> l, int copies, boolean both, boolean dark) {
        List<File> front = new ArrayList<>(), back = new ArrayList<>(); List<Integer> fd = new ArrayList<>(), bd = new ArrayList<>();
        for (int c = 0; c < copies; c++) for (int i = 0; i < l.size(); i += both ? 2 : 1) { front.add(store.file(l.get(i))); fd.add(l.get(i).dpi); if (both) { boolean has = i + 1 < l.size(); back.add(has ? store.file(l.get(i + 1)) : null); bd.add(has ? l.get(i + 1).dpi : 300); } }
        Collections.reverse(back); Collections.reverse(bd);     // the last sheet lies on top of the stack
        machine("printer", printerOn, () -> { work.print(front, fd, dark, both ? "front" : "page"); return null; }, x -> { if (!both) { say(front.size() == 1 ? "Sent to the printer" : front.size() + " pages sent to the printer", null, null); return; } turnOver(back, bd, dark); });
    }
    private void turnOver(List<File> back, List<Integer> bd, boolean dark) {
        new AlertDialog.Builder(this).setTitle("Now turn the paper over").setCancelable(false).setMessage("Wait until " + (back.size() == 1 ? "the sheet has" : "all " + back.size() + " sheets have") + " come out.\n\nTake any other paper out of the tray. Put the printed " + (back.size() == 1 ? "sheet" : "stack") + " back with the printed side facing down and the top edge going in first. Keep the sheets in the same order.").setNegativeButton("Skip the backs", null)
            .setPositiveButton("Print the backs", (d, k) -> { if (!printerOn || busy) { say("Connect the LaserJet, then try again", "Try again", () -> turnOver(back, bd, dark)); return; } machine("printer", true, () -> { work.print(back, bd, dark, "back"); return null; }, y -> say("Backs sent to the printer", null, null)); }).show();
    }

    // ---- saving and sharing
    private String key(List<Store.Page> l, String x) { StringBuilder b = new StringBuilder(x); for (Store.Page p : l) b.append('|').append(p.id).append('/').append(p.version); return b.toString(); }
    private void pdf(List<Store.Page> l, boolean a4, OutputStream o) throws IOException { List<byte[]> b = new ArrayList<>(); int[] d = new int[l.size()]; for (int i = 0; i < d.length; i++) { b.add(Files.readAllBytes(store.file(l.get(i)).toPath())); d[i] = l.get(i).dpi; } Jpeg.pdf(b, d, a4, o); }
    private void fileSheet(boolean share) {
        List<Store.Page> l = chosen(); Ui.Sheet s = ui.new Sheet((share ? "Share " : "Save ") + count(l.size())); s.add(ui.text("File name", 13, ui.soft, true), 8); EditText e = ui.field(store.title, true); s.add(e, 6); boolean[] o = {prefs().getBoolean("jpg", false), prefs().getBoolean("exact", false)}; LinearLayout size = ui.col(); size.addView(ui.text("Page size", 13, ui.soft, true), ui.wide(12)); size.addView(ui.choice(new String[]{"A4", "Same as page"}, o[1] ? 1 : 0, i -> o[1] = i == 1), ui.wide(2));
        s.add(ui.text("File type", 13, ui.soft, true), 16); s.add(ui.choice(new String[]{l.size() > 1 ? "One PDF" : "PDF", l.size() > 1 ? "JPG pictures" : "JPG picture"}, o[0] ? 1 : 0, i -> { o[0] = i == 1; size.setVisibility(o[0] ? View.GONE : View.VISIBLE); }), 2); size.setVisibility(o[0] ? View.GONE : View.VISIBLE); s.add(size, 0); Button[] go = new Button[1]; String label = share ? "Share" : "Save to phone";
        go[0] = ui.filled(label, () -> { String n = clean(e.getText().toString()); store.title = n; keep(); prefs().edit().putBoolean("jpg", o[0]).putBoolean("exact", o[1]).apply(); ui.working(go[0], share ? "Preparing" : "Saving"); io.execute(() -> { try { if (share) { ArrayList<Uri> u = o[0] ? pictures(l, n) : new ArrayList<>(Collections.singletonList(shareFile(n + ".pdf", w -> pdf(l, !o[1], w)))); main.post(() -> { s.d.dismiss(); draw(); if (!paused) startActivity(Intent.createChooser(send(u, o[0] ? "image/jpeg" : "application/pdf", null), "Share " + n)); }); } else save(l, n, o[0], !o[1], s); } catch (IOException | RuntimeException | OutOfMemoryError x) { note("Save: " + x); main.post(() -> { ui.rested(go[0], label); Toast.makeText(this, (share ? "Not shared: " : "Not saved: ") + x.getMessage(), Toast.LENGTH_LONG).show(); }); } }); }); s.action(go[0]); s.show();
    }
    private interface Writer { void to(OutputStream o) throws IOException; }
    private void save(List<Store.Page> l, String n, boolean jpg, boolean a4, Ui.Sheet s) throws IOException {
        String k = key(l, n + jpg + a4); Uri old = saved.get(k); if (old != null) { try (InputStream i = getContentResolver().openInputStream(old)) { } catch (IOException | RuntimeException e) { old = null; } } boolean again = old != null; Uri u = old;
        if (!again) { if (jpg) for (int i = 0; i < l.size(); i++) { File f = store.file(l.get(i)); u = put(l.size() == 1 ? n + ".jpg" : n + " page " + (i + 1) + ".jpg", "image/jpeg", o -> Files.copy(f.toPath(), o)); } else u = put(n + ".pdf", "application/pdf", o -> pdf(l, a4, o)); saved.put(k, u); }
        Uri at = u; String mime = jpg ? "image/jpeg" : "application/pdf"; main.post(() -> { s.d.dismiss(); draw(); Ui.success(root); say((again ? "Already saved" : jpg && l.size() > 1 ? l.size() + " pictures saved" : "Saved") + " in Downloads, Cable Print", "Open", () -> { try { startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(at, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)); } catch (ActivityNotFoundException e) { say("No app on this phone can open it", null, null); } }); });
    }
    private Uri put(String file, String mime, Writer w) throws IOException {
        ContentValues v = new ContentValues(); v.put(MediaStore.MediaColumns.DISPLAY_NAME, file); v.put(MediaStore.MediaColumns.MIME_TYPE, mime); v.put(MediaStore.MediaColumns.RELATIVE_PATH, FOLDER); v.put(MediaStore.MediaColumns.IS_PENDING, 1); Uri u = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v); if (u == null) throw new IOException("the phone would not create the file");
        try (OutputStream o = getContentResolver().openOutputStream(u)) { w.to(o); } catch (IOException | RuntimeException e) { getContentResolver().delete(u, null, null); throw e; } v.clear(); v.put(MediaStore.MediaColumns.IS_PENDING, 0); getContentResolver().update(u, v, null, null); return u;
    }
    private Uri shareFile(String name, Writer w) throws IOException { File d = new File(ShareProvider.dir(this), "" + System.nanoTime()); if (!d.mkdirs()) throw new IOException("no space on the phone"); File f = new File(d, name); try (OutputStream o = new FileOutputStream(f)) { w.to(o); } return ShareProvider.uri(f); }
    private ArrayList<Uri> pictures(List<Store.Page> l, String n) throws IOException { ArrayList<Uri> u = new ArrayList<>(); for (int i = 0; i < l.size(); i++) { File f = store.file(l.get(i)); u.add(shareFile(l.size() == 1 ? n + ".jpg" : n + " page " + (i + 1) + ".jpg", o -> Files.copy(f.toPath(), o))); } return u; }
    /** Removes shared copies older than a day. */
    private void sweep() { File[] a = ShareProvider.dir(this).listFiles(); if (a != null) for (File d : a) if (System.currentTimeMillis() - d.lastModified() > 86400000L) { File[] in = d.listFiles(); if (in != null) for (File f : in) f.delete(); d.delete(); } }
    private Intent send(ArrayList<Uri> u, String mime, String words) {
        Intent i = new Intent(u.size() == 1 ? Intent.ACTION_SEND : Intent.ACTION_SEND_MULTIPLE).setType(mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION); if (u.size() == 1) i.putExtra(Intent.EXTRA_STREAM, u.get(0)); else i.putParcelableArrayListExtra(Intent.EXTRA_STREAM, u); if (words != null && !words.isEmpty()) i.putExtra(Intent.EXTRA_TEXT, words); ClipData c = ClipData.newRawUri("Pages", u.get(0)); for (int k = 1; k < u.size(); k++) c.addItem(new ClipData.Item(u.get(k))); i.setClipData(c); return i;
    }

    // ---- AI
    private void aiSheet() {
        List<Store.Page> l = chosen(); Ui.Sheet s = ui.new Sheet("Edit " + count(l.size()) + " with AI"); int[] at = {Math.min(ASK.length - 1, prefs().getInt("ask", 0))}; EditText e = ui.field("", false); e.setMinLines(4); e.setMaxLines(9); e.setGravity(Gravity.TOP); e.setHint("Tell the AI what to do with these pages"); Runnable load = () -> e.setText(prefs().getString("ask" + at[0], ASK[at[0]][1])); load.run(); Runnable hold = () -> prefs().edit().putInt("ask", at[0]).putString("ask" + at[0], e.getText().toString()).apply(); String[] names = new String[ASK.length]; for (int i = 0; i < names.length; i++) names[i] = ASK[i][0];
        s.add(ui.slide(ui.choice(names, at[0], i -> { hold.run(); at[0] = i; load.run(); })), 4); s.add(e, 8); s.add(ui.plain("Use the standard wording", () -> e.setText(ASK[at[0]][1])), 0); s.add(ui.text("These pages will leave your phone and go to the app you pick. Cover ID numbers first if they are not needed.", 15, ui.ink, false), 4); PackageManager pm = getPackageManager();
        for (String[] a : AI) { Drawable ic = null; try { ic = pm.getApplicationIcon(a[1]); } catch (PackageManager.NameNotFoundException x) { } boolean has = ic != null; Button[] b = new Button[1]; b[0] = ui.tonal(has ? "Send to " + a[0] : a[0] + " is not installed", () -> { if (has) toAi(l, e, a[1], b[0], s, hold); else Toast.makeText(this, "Install the " + a[0] + " app first", Toast.LENGTH_SHORT).show(); }); if (has) { ic.setBounds(0, 0, ui.dp(26), ui.dp(26)); b[0].setCompoundDrawablesRelative(ic, null, null, null); b[0].setCompoundDrawablePadding(ui.dp(12)); } else b[0].setAlpha(0.6f); s.add(b[0], 10); }
        Button[] o = new Button[1]; o[0] = ui.plain("Another app", () -> toAi(l, e, null, o[0], s, hold)); s.add(o[0], 4); s.add(ui.text("To bring a result back, open the picture in the AI app, tap Share and choose Cable Print. Check it against your scan: AI can change words, stamps and faces, so use the original for official work.", 15, ui.soft, false), 8); s.show();
    }
    private void toAi(List<Store.Page> l, EditText e, String app, Button b, Ui.Sheet s, Runnable hold) {
        hold.run(); String words = e.getText().toString().trim(), label = b.getText().toString(); ui.working(b, "Preparing");
        io.execute(() -> { try { ArrayList<Uri> u = pictures(l, clean(store.title)); main.post(() -> { s.d.dismiss(); if (paused) return; if (!words.isEmpty()) { ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Request", words)); Toast.makeText(this, "Request copied. Paste it if the message box is empty.", Toast.LENGTH_LONG).show(); } Intent i = send(u, "image/jpeg", words); try { startActivity(app == null ? Intent.createChooser(i, "Send pages") : i.setPackage(app)); } catch (ActivityNotFoundException x) { say("That app does not accept pictures. Try Another app", null, null); } }); }
            catch (IOException | RuntimeException | OutOfMemoryError x) { note("AI: " + x); main.post(() -> { ui.rested(b, label); Toast.makeText(this, "Not sent: " + x.getMessage(), Toast.LENGTH_LONG).show(); }); } });
    }

    // ---- help
    private void help() {
        Ui.Sheet s = ui.new Sheet("How to connect"); String[] t = {"1. Push a USB OTG adapter into the phone's charging port.", "2. Put the flat end of the printer cable into the adapter. The square end stays in the printer or scanner.", "3. Switch the machine on. It needs its own power.", "4. If the phone asks, tap OK to let Cable Print use it."}; for (String x : t) s.add(ui.text(x, 16, ui.ink, false), 12);
        s.add(ui.text("If nothing happens", 16, ui.ink, true), 24); String[] m = {"Look for an OTG switch in the phone's settings. OPPO, realme, OnePlus and vivo phones often have one, and it turns itself off.", "Plug a USB mouse into the adapter. If a pointer appears, the adapter works.", "Rest the phone flat. A loose adapter drops the connection."}; for (String x : m) s.add(ui.text(x, 16, ui.ink, false), 8);
        s.add(ui.text("Works with the HP DeskJet 2130 (scanning) and the HP LaserJet P1007 (printing).", 15, ui.soft, false), 20); s.show();
    }
    private void startupHelp() {
        boolean have = Startup.have(this); Ui.Sheet s = ui.new Sheet("Printer start-up file");
        s.add(ui.text(have ? "The file is on this phone, so the LaserJet can print." : "The LaserJet P1007 forgets its own software when it is switched off. It needs a file from HP to wake up. You add it once.", 16, ui.ink, false), 8);
        s.add(ui.text("Where to find it", 16, ui.ink, true), 20); s.add(ui.text("On a Windows computer where this printer has been used, open this folder and search it for P1005.IMG:", 16, ui.ink, false), 6); TextView path = ui.text("C:\\\u200BWindows\\\u200BSystem32\\\u200BDriverStore", 15, ui.ink, false); path.setTypeface(Typeface.MONOSPACE); s.add(path, 8); s.add(ui.text("Copy that file to this phone, then choose it here. The file belongs to HP, so it does not come with the app.", 16, ui.ink, false), 8);
        s.action(ui.filled(have ? "Replace the file" : "Choose the file", () -> { s.d.dismiss(); startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 2); })); s.show();
    }

    // ---- messages and log
    private void say(String s, String act, Runnable r) {
        if (snack != null) { root.removeView(snack); main.removeCallbacks(snackGone); } LinearLayout b = ui.row(); b.setBackground(ui.shape(ui.snack, 12)); b.setElevation(ui.dp(6)); b.setPadding(ui.dp(16), ui.dp(4), ui.dp(8), ui.dp(4)); b.setMinimumHeight(ui.dp(52)); TextView t = ui.text(s, 15, ui.onSnack, false); t.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE); b.addView(t, ui.at(0, -2, 1, 0, 8, 8, 8)); View me = b; Runnable gone = () -> { if (snack == me) { snack = null; fab.animate().translationY(0).setDuration(180).start(); me.animate().alpha(0).setDuration(150).withEndAction(() -> root.removeView(me)).start(); } };
        if (act != null) { TextView a = ui.text(act, 15, ui.snackAct, true); a.setGravity(Gravity.CENTER); a.setPadding(ui.dp(14), 0, ui.dp(14), 0); a.setBackground(ui.touch(null, 20, ui.snackAct)); a.setFocusable(true); a.setOnClickListener(Ui.tap(() -> { gone.run(); r.run(); })); b.addView(a, ui.at(-2, 48, 0, 0, 0, 0, 0)); }
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM); p.setMargins(ui.dp(12), 0, ui.dp(12), ui.dp(store.pages.isEmpty() ? 20 : 88)); root.addView(b, p); snack = b; snackGone = gone; b.setAlpha(0); b.setTranslationY(ui.dp(16)); b.animate().alpha(1).translationY(0).setDuration(200).start(); b.post(() -> { if (snack == me) fab.animate().translationY(-me.getHeight() - ui.dp(8)).setDuration(200).start(); }); main.postDelayed(gone, act == null ? 5000 : 9000);
    }
    private void showLog() { String t; try { byte[] b = Files.readAllBytes(new File(getExternalFilesDir(null), "log.txt").toPath()); t = new String(b, Math.max(0, b.length - 6000), Math.min(6000, b.length)); } catch (IOException e) { t = "Nothing yet"; } Ui.Sheet s = ui.new Sheet("Log"); TextView v = ui.text(t, 13, ui.ink, false); v.setTextIsSelectable(true); s.add(v, 4); s.show(); }
    private synchronized void note(String s) { android.util.Log.i("CablePrint", s); try (FileWriter w = new FileWriter(new File(getExternalFilesDir(null), "log.txt"), true)) { w.write(new SimpleDateFormat("d MMM HH:mm:ss", Locale.US).format(new Date()) + "  " + s + "\n"); } catch (IOException ignored) { } }
}