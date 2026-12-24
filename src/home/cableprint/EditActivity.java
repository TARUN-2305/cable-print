package home.cableprint;

import android.app.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.IOException;
import java.util.Locale;

public class EditActivity extends Activity {
    private Ui ui; private Store store; private Store.Page page; private Edit edit; private EditView view; private DialView dial; private TextView degrees; private Button done; private LinearLayout panel; private LinearLayout[] tabs; private Bitmap small; private int w, h, tab; private String before = ""; private boolean saving; private TextView tip; private final Runnable hush = () -> tip.animate().alpha(0).setDuration(200).start();

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); ui = new Ui(this); store = Store.get(this); String id = getIntent().getStringExtra("id"); int n = 0;
        for (int i = 0; i < store.pages.size(); i++) if (store.pages.get(i).id.equals(id)) { page = store.pages.get(i); n = i + 1; }
        if (page == null) { finish(); return; }
        try { BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeFile(store.orig(page).getPath(), o); w = o.outWidth; h = o.outHeight; small = Store.open(store.orig(page), Math.max(w, h) > 2000 ? 2 : 1); }
        catch (IOException e) { Toast.makeText(this, "This page could not be opened", Toast.LENGTH_LONG).show(); finish(); return; }
        edit = page.edit == null ? new Edit() : page.edit.copy(); before = state(); getWindow().setNavigationBarColor(ui.bar);
        LinearLayout all = ui.col(); all.setBackgroundColor(ui.surface); LinearLayout top = ui.row();
        top.addView(ui.iconButton(R.drawable.ic_close, "Close without saving", this::leave)); TextView name = ui.text("Page " + n, 20, ui.ink, true); name.setSingleLine(true); if (getResources().getConfiguration().fontScale > 1.5f && getResources().getConfiguration().screenWidthDp < 480) { name.setText(""); name.setContentDescription("Page " + n); } name.setEllipsize(android.text.TextUtils.TruncateAt.END); top.addView(name, ui.at(0, -2, 1, 8, 0, 8, 0)); top.addView(ui.plain("Reset", this::reset)); done = ui.filled("Done", this::finishEdit); top.addView(done); all.addView(top, ui.at(-1, -2, 0, 4, 6, 12, 6));
        view = new EditView(ui, small, w, h, edit, this::refresh); FrameLayout mid = new FrameLayout(this); mid.addView(view, new FrameLayout.LayoutParams(-1, -1)); tip = ui.text("", 15, ui.onSnack, false); tip.setBackground(ui.shape(ui.snack, 12)); tip.setPadding(ui.dp(16), ui.dp(12), ui.dp(16), ui.dp(12)); tip.setAlpha(0); tip.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        FrameLayout.LayoutParams tp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL); tp.setMargins(ui.dp(16), 0, ui.dp(16), ui.dp(16)); mid.addView(tip, tp); all.addView(mid, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout foot = ui.col(); foot.setBackgroundColor(ui.bar); panel = ui.col(); panel.setMinimumHeight(ui.dp(176)); panel.setGravity(Gravity.CENTER_VERTICAL); foot.addView(panel, ui.at(-1, -2, 0, 0, 8, 0, 4));
        LinearLayout bar = ui.row(); String[] names = {"Crop", "Adjust", "Cover"}; int[] ic = {R.drawable.ic_crop, R.drawable.ic_tune, R.drawable.ic_cover}; tabs = new LinearLayout[3];
        for (int i = 0; i < 3; i++) { int k = i; tabs[i] = ui.tile(ic[i], names[i], () -> open(k)); bar.addView(tabs[i], ui.at(0, -2, 1, 4, 0, 4, 0)); } foot.addView(bar, ui.at(-1, -2, 0, 8, 0, 8, 8)); all.addView(foot); setContentView(all); open(0);
    }
    private String state() { try { return edit.json().toString(); } catch (org.json.JSONException e) { return ""; } }
    private void open(int t) {
        tab = t; for (int i = 0; i < 3; i++) ui.tileOn(tabs[i], i == t); panel.removeAllViews(); view.mode = t; dial = null; degrees = null;
        if (t == 0) {
            LinearLayout r = ui.row(); r.addView(ui.tile(R.drawable.ic_magic, "Auto", this::auto), ui.at(0, -2, 1, 0, 0, 0, 0)); r.addView(ui.tile(R.drawable.ic_rotate, "Turn", () -> { edit.turnRight(); if (view.ratio != 0) view.ratio = 1 / view.ratio; view.sync(true); refresh(); }), ui.at(0, -2, 1, 0, 0, 0, 0)); r.addView(ui.tile(R.drawable.ic_flip, "Flip", () -> { edit.mirror(); view.sync(false); refresh(); }), ui.at(0, -2, 1, 0, 0, 0, 0));
            degrees = ui.text("", 16, ui.ink, true); degrees.setGravity(Gravity.CENTER); degrees.setFontFeatureSettings("tnum"); r.addView(degrees, ui.at(0, -2, 1.2f, 0, 0, 0, 0)); panel.addView(r, ui.at(-1, -2, 0, 12, 0, 12, 0));
            LinearLayout d = ui.row(); dial = new DialView(ui, (v, end) -> { edit.angle = v; view.sync(false); view.turning(!end); refresh(); }); d.addView(ui.iconButton(R.drawable.ic_minus, "Turn left a little", () -> nudge(-0.1f))); d.addView(dial, new LinearLayout.LayoutParams(0, -2, 1)); d.addView(ui.iconButton(R.drawable.ic_add, "Turn right a little", () -> nudge(0.1f))); panel.addView(d, ui.at(-1, -2, 0, 8, 0, 8, 0));
            float[] rs = {0, 210 / 297f, 297 / 210f, 85.6f / 54, 1}; int on = 0; for (int i = 0; i < rs.length; i++) if (Math.abs(rs[i] - view.ratio) < 0.01f) on = i;
            HorizontalScrollView s = ui.slide(ui.choice(new String[]{"Free", "A4", "A4 wide", "ID card", "Square"}, on, i -> view.shape(rs[i]))); s.setPadding(ui.dp(16), 0, ui.dp(16), 0); s.setClipToPadding(false); panel.addView(s);
        } else if (t == 1) {
            HorizontalScrollView s = ui.slide(ui.choice(Edit.LOOKS, edit.look, i -> { edit.look = i; refresh(); })); s.setPadding(ui.dp(16), 0, ui.dp(16), 0); s.setClipToPadding(false); panel.addView(s); panel.addView(slider("Brightness", edit.bright, v -> edit.bright = v)); panel.addView(slider("Contrast", edit.contrast, v -> edit.contrast = v));
        } else {
            TextView n = ui.text("Drag across the page to cover ID numbers or marks. Covered parts are removed from what you save, share and print.", 15, ui.ink, false); panel.addView(n, ui.at(-1, -2, 0, 24, 8, 24, 8));
            LinearLayout r = ui.row(); r.addView(ui.choice(new String[]{"Black", "White"}, view.coverColour, i -> view.coverColour = i), ui.at(0, -2, 1, 0, 0, 0, 0)); Button u = ui.tonal("Undo", () -> { if (!edit.covers.isEmpty()) { edit.covers.remove(edit.covers.size() - 1); refresh(); } }); ui.lead(u, R.drawable.ic_undo); r.addView(u); panel.addView(r, ui.at(-1, -2, 0, 24, 4, 24, 0));
        }
        view.invalidate(); refresh();
    }
    private LinearLayout slider(String name, int v, java.util.function.IntConsumer set) {
        LinearLayout r = ui.row(); r.addView(ui.text(name, 15, ui.ink, false), ui.at(104, -2, 0, 24, 0, 0, 0)); TextView n = ui.text(v + "", 15, ui.ink, true); n.setGravity(Gravity.END); SeekBar s = new SeekBar(this); s.setMax(200); s.setProgress(v + 100); s.setContentDescription(name); s.setMinimumHeight(ui.dp(48));
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() { @Override public void onProgressChanged(SeekBar b, int p, boolean user) { int q = Math.abs(p - 100) < 4 ? 0 : p - 100; n.setText(q + ""); set.accept(q); refresh(); } @Override public void onStartTrackingTouch(SeekBar b) { } @Override public void onStopTrackingTouch(SeekBar b) { if (Math.abs(b.getProgress() - 100) < 4) b.setProgress(100); } });
        r.addView(s, ui.at(0, 48, 1, 0, 0, 0, 0)); r.addView(n, ui.at(48, -2, 0, 0, 0, 24, 0)); return r;
    }
    private void refresh() { if (degrees != null) degrees.setText(String.format(Locale.US, "%.1f\u00B0", edit.angle).replace('-', '\u2212')); if (dial != null) dial.set(edit.angle); view.invalidate(); }
    private void nudge(float d) { edit.angle = Math.max(-45, Math.min(45, Math.round((edit.angle + d) * 10) / 10f)); view.sync(false); refresh(); }
    private void tell(String s) { tip.removeCallbacks(hush); tip.setText(s); tip.animate().alpha(1).setDuration(180).start(); tip.postDelayed(hush, 3000); }
    /** Straightens by the lines on the page. Crops only when something small, like a card, is on the glass, so full pages keep their margins. */
    private void auto() {
        Matrix m = new Matrix(); m.postRotate(edit.quarter * 90); if (edit.flip) m.preScale(-1, 1); Bitmap t = Bitmap.createScaledBitmap(small, Math.max(1, w / 4), Math.max(1, h / 4), true), q = Bitmap.createBitmap(t, 0, 0, t.getWidth(), t.getHeight(), m, true); byte[] g = Store.grey(q); int a = q.getWidth(), b = q.getHeight();
        float d = Auto.tilt(g, a, b); boolean found = !Float.isNaN(d); edit.angle = found ? d : 0; float[] r = new Auto(g, a, b).box(edit.angle); edit.crop = null;
        if (r != null && (r[2] - r[0]) * (r[3] - r[1]) < 0.55f) { RectF full = Edit.full(w, h, edit.quarter), f = new RectF(r[0] * full.width(), r[1] * full.height(), r[2] * full.width(), r[3] * full.height()); RectF l = edit.limits(w, h); if (f.intersect(l) && f.width() > 120 && f.height() > 120) edit.crop = f; }
        view.ratio = 0; view.sync(true); open(0); boolean cut = edit.crop != null; tell(!found ? (cut ? "Cropped. Use the dial to straighten" : "No clear lines found. Use the dial to straighten") : edit.angle == 0 ? (cut ? "Already straight, cropped" : "Already straight") : cut ? "Straightened and cropped" : "Straightened");
    }
    private void reset() { edit = new Edit(); view.e = edit; view.ratio = 0; view.sync(true); open(tab); }
    private void finishEdit() {
        if (saving) return; if (state().equals(before)) { finish(); return; } saving = true; ui.working(done, "Saving"); Edit e = edit.copy();
        MainActivity.io.execute(() -> { String bad = null; try { store.apply(page, e); } catch (IOException | OutOfMemoryError x) { bad = x.getMessage(); } String why = bad; runOnUiThread(() -> { saving = false; if (why == null) { Ui.success(done); setResult(RESULT_OK); finish(); } else { ui.rested(done, "Done"); Toast.makeText(this, "Not saved: " + why, Toast.LENGTH_LONG).show(); } }); });
    }
    private void leave() { if (saving) return; if (state().equals(before)) { finish(); return; } new AlertDialog.Builder(this).setMessage("Discard the changes to this page?").setNegativeButton("Keep editing", null).setPositiveButton("Discard", (d, k) -> finish()).show(); }
    @Override public void onBackPressed() { leave(); }
}