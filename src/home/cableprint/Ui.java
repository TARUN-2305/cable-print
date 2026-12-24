package home.cableprint;

import android.animation.*;
import android.app.*;
import android.content.Context;
import android.content.res.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.Build;
import android.view.*;
import android.widget.*;

/** Colours and controls shared by every screen, for light and dark. */
final class Ui {
    final Context c; final boolean dark;
    final int accent, onAccent, tonal, onTonal, surface, card, bar, ink, soft, line, bad, badBack, good, snack, onSnack, snackAct;
    Ui(Context c) {
        this.c = c; dark = (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        accent = dark ? 0xFF82D3DF : 0xFF00606B; onAccent = dark ? 0xFF00363D : 0xFFFFFFFF; tonal = dark ? 0xFF1F4D55 : 0xFFCDE7EC; onTonal = dark ? 0xFFD3EEF3 : 0xFF06363D;
        surface = dark ? 0xFF101415 : 0xFFF7F9F9; card = dark ? 0xFF1C2223 : 0xFFFFFFFF; bar = dark ? 0xFF1F2627 : 0xFFE9EEEF; ink = dark ? 0xFFE0E4E4 : 0xFF171D1E; soft = dark ? 0xFFB4BEC0 : 0xFF475254; line = dark ? 0xFF879294 : 0xFF737E80;
        bad = dark ? 0xFFFFB4AB : 0xFFB3261E; badBack = dark ? 0xFF4A1F1B : 0xFFFBE3E0; good = dark ? 0xFF8AD8A2 : 0xFF1E6B3C; snack = dark ? 0xFFE0E4E4 : 0xFF2C3233; onSnack = dark ? 0xFF2C3233 : 0xFFEDF1F1; snackAct = dark ? 0xFF00606B : 0xFF82D3DF;
    }
    int dp(float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }
    static int alpha(int col, float a) { return (col & 0xFFFFFF) | Math.round(a * 255) << 24; }
    GradientDrawable shape(int col, float r) { GradientDrawable g = new GradientDrawable(); g.setColor(col); g.setCornerRadius(dp(r)); return g; }
    /** Background whose touch ripple is clipped to exactly this shape. */
    Drawable touch(Drawable base, float r, int on) { return new RippleDrawable(ColorStateList.valueOf(alpha(on, 0.18f)), base, shape(0xFFFFFFFF, r)); }
    void springy(View v) {
        StateListAnimator s = new StateListAnimator(); AnimatorSet d = new AnimatorSet(), u = new AnimatorSet();
        d.playTogether(ObjectAnimator.ofFloat(v, "scaleX", 0.96f), ObjectAnimator.ofFloat(v, "scaleY", 0.96f)); d.setDuration(90); u.playTogether(ObjectAnimator.ofFloat(v, "scaleX", 1f), ObjectAnimator.ofFloat(v, "scaleY", 1f)); u.setDuration(180);
        s.addState(new int[]{android.R.attr.state_pressed}, d); s.addState(new int[0], u); v.setStateListAnimator(s);
    }
    static void tick(View v) { v.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK); }
    static void success(View v) { v.performHapticFeedback(Build.VERSION.SDK_INT >= 30 ? HapticFeedbackConstants.CONFIRM : HapticFeedbackConstants.CONTEXT_CLICK); }
    static View.OnClickListener tap(Runnable r) { return v -> { tick(v); r.run(); }; }

    LinearLayout col() { LinearLayout l = new LinearLayout(c); l.setOrientation(LinearLayout.VERTICAL); return l; }
    LinearLayout row() { LinearLayout l = new LinearLayout(c); l.setGravity(Gravity.CENTER_VERTICAL); return l; }
    LinearLayout.LayoutParams at(int w, int h, float weight, int l, int t, int r, int b) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w < 0 ? w : dp(w), h < 0 ? h : dp(h), weight); p.setMargins(dp(l), dp(t), dp(r), dp(b)); return p; }
    LinearLayout.LayoutParams wide(int top) { return at(-1, -2, 0, 0, top, 0, 0); }
    TextView text(CharSequence s, int sp, int col, boolean strong) { TextView t = new TextView(c); t.setText(s); t.setTextSize(sp); t.setTextColor(col); if (strong) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL)); return t; }
    private Button base(String s, int back, int fore, Runnable r) {
        Button b = new Button(c); b.setText(s); b.setAllCaps(false); b.setTextSize(15); b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL)); b.setTextColor(fore); b.setMinHeight(dp(52)); b.setMinimumHeight(dp(52)); b.setMinWidth(0); b.setMinimumWidth(dp(48)); b.setPadding(dp(22), dp(6), dp(22), dp(6));
        b.setBackground(touch(back == 0 ? null : shape(back, 26), 26, fore)); springy(b); b.setOnClickListener(tap(r)); return b;
    }
    Button filled(String s, Runnable r) { return base(s, accent, onAccent, r); }
    Button tonal(String s, Runnable r) { return base(s, tonal, onTonal, r); }
    Button plain(String s, Runnable r) { return base(s, 0, accent, r); }
    Drawable icon(int res, int col) { Drawable d = c.getDrawable(res).mutate(); d.setTint(col); return d; }
    void lead(Button b, int res) { Drawable d = icon(res, b.getCurrentTextColor()); d.setBounds(0, 0, dp(22), dp(22)); b.setCompoundDrawablesRelative(d, null, null, null); b.setCompoundDrawablePadding(dp(10)); }
    ImageView iconButton(int res, String label, Runnable r) { ImageView v = new ImageView(c); v.setImageDrawable(icon(res, ink)); v.setScaleType(ImageView.ScaleType.CENTER); v.setContentDescription(label); v.setTooltipText(label); v.setMinimumWidth(dp(48)); v.setMinimumHeight(dp(48)); v.setBackground(touch(null, 24, ink)); v.setFocusable(true); springy(v); v.setOnClickListener(tap(r)); return v; }
    /** Icon over a label, for bars. */
    LinearLayout tile(int res, String label, Runnable r) {
        LinearLayout l = col(); l.setGravity(Gravity.CENTER); l.setPadding(dp(4), dp(8), dp(4), dp(8)); l.setMinimumHeight(dp(60)); ImageView i = new ImageView(c); i.setImageDrawable(icon(res, ink)); l.addView(i, at(24, 24, 0, 0, 0, 0, 4)); TextView t = text(label, 13, ink, true); t.setGravity(Gravity.CENTER); t.setMaxLines(1); t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Math.min(t.getTextSize(), dp(17))); l.addView(t);
        l.setBackground(touch(null, 16, ink)); l.setFocusable(true); l.setContentDescription(label); springy(l); l.setOnClickListener(tap(r)); return l;
    }
    void tileOn(LinearLayout l, boolean on) { int col = on ? onTonal : ink; ((ImageView) l.getChildAt(0)).getDrawable().setTint(col); ((TextView) l.getChildAt(1)).setTextColor(col); l.setBackground(touch(on ? shape(tonal, 16) : null, 16, col)); l.setSelected(on); }
    TextView chip(String s, Runnable r) { TextView t = text(s, 14, ink, true); t.setGravity(Gravity.CENTER); t.setPadding(dp(16), 0, dp(16), 0); t.setMinHeight(dp(48)); t.setFocusable(true); springy(t); t.setOnClickListener(tap(r)); chipOn(t, false); return t; }
    void chipOn(TextView t, boolean on) { GradientDrawable g = shape(on ? tonal : 0, 20); if (!on) g.setStroke(dp(1), line); t.setTextColor(on ? onTonal : ink); t.setSelected(on); t.setBackground(new InsetDrawable(touch(g, 20, on ? onTonal : ink), 0, dp(4), 0, dp(4))); t.setPadding(dp(16), 0, dp(16), 0); }
    EditText field(String s, boolean one) { EditText e = new EditText(c); e.setText(s); e.setTextSize(16); e.setTextColor(ink); e.setHintTextColor(soft); GradientDrawable g = shape(0, 12); g.setStroke(dp(1), line); e.setBackground(g); e.setPadding(dp(14), dp(12), dp(14), dp(12)); if (one) e.setSingleLine(true); e.setMinimumHeight(dp(52)); return e; }
    /** The pressed button alone shows that work is going on. */
    void working(Button b, String s) { b.setText(s); b.setClickable(false); Drawable d = new ProgressBar(c).getIndeterminateDrawable().mutate(); d.setTint(b.getCurrentTextColor()); d.setBounds(0, 0, dp(20), dp(20)); b.setCompoundDrawablesRelative(d, null, null, null); b.setCompoundDrawablePadding(dp(10)); if (d instanceof Animatable) ((Animatable) d).start(); }
    void rested(Button b, String s) { b.setText(s); b.setClickable(true); b.setCompoundDrawablesRelative(null, null, null, null); }

    /** Bottom sheet. */
    final class Sheet {
        final Dialog d; final LinearLayout body = col(), foot = col();
        Sheet(String title) {
            d = new Dialog(c, R.style.Sheet); LinearLayout all = col(); GradientDrawable g = shape(card, 0); float r = dp(28); g.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0}); all.setBackground(g);
            LinearLayout head = row(); head.addView(text(title, 20, ink, true), at(0, -2, 1, 0, 0, 0, 0)); head.addView(iconButton(R.drawable.ic_close, "Close", d::dismiss)); all.addView(head, at(-1, -2, 0, 24, 16, 12, 0));
            body.setPadding(dp(24), dp(4), dp(24), dp(24)); ScrollView s = new ScrollView(c); s.addView(body); all.addView(s, at(-1, -2, 1, 0, 0, 0, 0)); foot.setPadding(dp(24), 0, dp(24), dp(24)); foot.setVisibility(View.GONE); all.addView(foot, wide(0)); d.setContentView(all);
        }
        void add(View v, int top) { body.addView(v, wide(top)); }
        /** The main button stays in sight below the scrolling part, however large the text is. */
        void action(Button b) { foot.addView(b, wide(0)); foot.setVisibility(View.VISIBLE); }
        void show() { d.show(); Window w = d.getWindow(); int most = dp(600); w.setLayout(c.getResources().getDisplayMetrics().widthPixels > most ? most : -1, -2); w.setGravity(Gravity.BOTTOM); w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE); w.setNavigationBarColor(card); }
    }
    /** A row of choices where exactly one is on. */
    LinearLayout choice(String[] names, int start, java.util.function.IntConsumer pick) {
        LinearLayout l = row(); TextView[] t = new TextView[names.length];
        for (int i = 0; i < names.length; i++) { int k = i; t[i] = chip(names[i], () -> { for (int q = 0; q < t.length; q++) chipOn(t[q], q == k); pick.accept(k); }); chipOn(t[i], i == start); l.addView(t[i], at(-2, -2, 0, 0, 0, 8, 0)); }
        return l;
    }
    HorizontalScrollView slide(View v) { HorizontalScrollView h = new HorizontalScrollView(c); h.setHorizontalScrollBarEnabled(false); h.addView(v); return h; }
}