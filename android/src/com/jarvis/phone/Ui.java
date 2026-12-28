package com.jarvis.phone;
import android.app.*;
import android.content.*;
import android.content.res.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.text.InputType;
import android.view.*;
import android.view.animation.*;
import android.view.inputmethod.*;
import android.widget.*;
import java.util.function.Consumer;

/** The look of the app: its colours, text sizes, and the parts every page is made of. A dark and a light design. */
final class Ui {
  static final int BIG = 0, STATE = 1, TITLE = 2, ROW = 3, BODY = 4, SMALL = 5; // sizes of text
  private static final int[] SIZE = {28, 24, 20, 16, 14, 12};
  static final int FULL = 0, TONAL = 1, PLAIN = 2; // kinds of buttons
  final Activity a; final float d; final boolean dark;
  final int back, card, high, text, soft, line, edge, accent, onAccent, pill, onPill, error, hear, speak, think, need;
  static final int PINK = 0xFFFF4FA8, VIOLET = 0xFF8A5BFF;

  Ui(Activity a) {
    this.a = a; d = a.getResources().getDisplayMetrics().density; dark = dark(a);
    if (dark) { back = 0xFF0E0D14; card = 0xFF1A1823; high = 0xFF262332; text = 0xFFEDEAF6; soft = 0xFFABA7BF; line = 0xFF2A2738; edge = 0xFF454158; accent = 0xFFC0AEFF; onAccent = 0xFF23123F; pill = 0xFF352C5C; onPill = 0xFFE6DDFF; error = 0xFFFFB4AB; hear = 0xFF7CC4FF; speak = 0xFF6CDBAC; think = 0xFFC79BFF; need = 0xFFFFB870; }
    else { back = 0xFFF7F6FB; card = 0xFFFFFFFF; high = 0xFFECE9F5; text = 0xFF1B1A23; soft = 0xFF5C5970; line = 0xFFE7E4F0; edge = 0xFFC9C5D8; accent = 0xFF5B45C9; onAccent = 0xFFFFFFFF; pill = 0xFFE6DFFF; onPill = 0xFF2B1B6B; error = 0xFFB3261E; hear = 0xFF0061A4; speak = 0xFF006C4C; think = 0xFF7A3FD4; need = 0xFF8B5000; }
  }
  /** What you chose in Settings, or what the whole phone does. */
  static boolean dark(Context c) { int t = Brain.prefs(c).getInt("theme", 0); return t == 2 || t == 0 && (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) != Configuration.UI_MODE_NIGHT_NO; }
  static int fade(int c, float k) { return c & 0xFFFFFF | Math.round((c >>> 24) * k) << 24; }
  int dp(float v) { return Math.round(v * d); }
  /** The colour of what Nikhil does: off, waiting, hearing, thinking, speaking. */
  int mood(int m) { return m == 2 ? hear : m == 3 ? think : m == 4 ? speak : m == 1 ? accent : soft; }

  LinearLayout column() { LinearLayout l = new LinearLayout(a); l.setOrientation(LinearLayout.VERTICAL); return l; }
  LinearLayout line() { LinearLayout l = new LinearLayout(a); l.setGravity(Gravity.CENTER_VERTICAL); return l; }
  static LinearLayout.LayoutParams wide() { return new LinearLayout.LayoutParams(-1, -2); }
  LinearLayout.LayoutParams below(int top) { LinearLayout.LayoutParams p = wide(); p.topMargin = dp(top); return p; }
  static LinearLayout.LayoutParams rest() { return new LinearLayout.LayoutParams(0, -2, 1); }
  LinearLayout.LayoutParams box(int w, int h) { return new LinearLayout.LayoutParams(dp(w), dp(h)); }
  LinearLayout.LayoutParams box(int w, int h, int left) { LinearLayout.LayoutParams p = box(w, h); p.leftMargin = dp(left); return p; }

  TextView text(String t, int size) { return text(t, size, text); }
  TextView text(String t, int size, int color) {
    TextView v = new TextView(a); v.setText(t); v.setTextSize(SIZE[size]); v.setTextColor(color); v.setIncludeFontPadding(false); v.setLineSpacing(dp(size <= TITLE ? 4 : 3), 1);
    if (size <= TITLE) v.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL)); if (size == BIG) v.setLetterSpacing(-.01f); return v;
  }
  TextView bold(TextView v) { v.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL)); return v; }
  Drawable icon(String n, int color) { int id = a.getResources().getIdentifier("i_" + n, "drawable", a.getPackageName()); Drawable x = a.getDrawable(id == 0 ? a.getResources().getIdentifier("i_info", "drawable", a.getPackageName()) : id).mutate(); x.setTint(color); return x; }
  ImageView picture(String n, int color) { ImageView v = new ImageView(a); v.setImageDrawable(icon(n, color)); v.setScaleType(ImageView.ScaleType.CENTER_INSIDE); return v; }
  GradientDrawable round(int color, float r) { GradientDrawable g = new GradientDrawable(); g.setColor(color); g.setCornerRadius(dp(r)); return g; }
  GradientDrawable round(int color, float r, int stroke) { GradientDrawable g = round(color, r); if (stroke != 0) g.setStroke(Math.max(1, dp(1)), stroke); return g; }
  /** The same surface, but it answers your finger. */
  Drawable touch(Drawable g, float r) { return new RippleDrawable(ColorStateList.valueOf(fade(dark ? 0xFFFFFFFF : accent, .16f)), g, round(-1, r)); }
  /** A small tinted disc with a picture on it. */
  ImageView disc(String n, int color, int size) { ImageView v = picture(n, color); v.setBackground(round(fade(color, dark ? .16f : .12f), size / 2f)); int p = dp(size * .25f); v.setPadding(p, p, p, p); return v; }
  /** A picture you can press. what: read aloud by screen readers. */
  ImageView press(String n, int color, String what, Runnable go) { ImageView v = picture(n, color); v.setContentDescription(what); v.setBackground(touch(null, 24)); v.setPadding(dp(12), dp(12), dp(12), dp(12)); v.setOnClickListener(x -> { buzz(x); go.run(); }); return v; }

  LinearLayout card() { LinearLayout c = column(); c.setBackground(round(card, 20, dark ? 0 : line)); c.setPadding(dp(16), dp(16), dp(16), dp(16)); return c; }
  /** Rows that belong together, on one surface with thin lines between them. */
  LinearLayout group(View... rows) {
    LinearLayout c = column(); c.setBackground(round(card, 20, dark ? 0 : line)); c.setClipToOutline(true); boolean first = true; for (View r : rows) { if (r == null) continue; if (!first) c.addView(rule()); first = false; c.addView(r); } return c;
  }
  View rule() { View v = new View(a); v.setBackgroundColor(line); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, Math.max(1, dp(.7f))); p.leftMargin = dp(68); v.setLayoutParams(p); return v; }
  TextView head(String t) { TextView v = bold(text(t, BODY, accent)); v.setPadding(dp(4), dp(24), dp(4), dp(10)); v.setAccessibilityHeading(true); return v; }

  /** One row: a picture, a name, a value under it, and something at its end. go may be null. */
  LinearLayout row(String pic, int tint, String name, String value, View end, Runnable go) {
    LinearLayout r = line(); r.setMinimumHeight(dp(64)); r.setPadding(dp(14), dp(10), dp(end == null ? 16 : 8), dp(10)); r.addView(disc(pic, tint, 40), box(40, 40));
    LinearLayout w = column(); w.setPadding(dp(14), 0, dp(8), 0); w.addView(text(name, ROW)); if (value != null && !value.isEmpty()) { TextView v = text(value, BODY, soft); v.setPadding(0, dp(2), 0, 0); w.addView(v); } r.addView(w, rest());
    if (end != null) r.addView(end); if (go != null) { r.setBackground(touch(null, 0)); r.setOnClickListener(v -> { buzz(v); go.run(); }); } return r;
  }
  LinearLayout row(String pic, String name, String value, Runnable go) { ImageView e = picture("right", soft); e.setPadding(dp(4), dp(4), dp(4), dp(4)); LinearLayout r = row(pic, accent, name, value, null, go); r.addView(e, box(32, 32)); return r; }
  /** A row with a switch. The whole row can be pressed. */
  LinearLayout toggle(String pic, String name, String value, boolean on, Consumer<Boolean> set) {
    Knob s = new Knob(on); LinearLayout r = row(pic, accent, name, value, null, null); LinearLayout.LayoutParams p = box(48, 28); p.leftMargin = dp(4); r.addView(s, p); r.setBackground(touch(null, 0)); r.setOnClickListener(v -> { buzz(v); s.turn(!s.on); r.setStateDescription(s.on ? "On" : "Off"); set.accept(s.on); }); r.setStateDescription(on ? "On" : "Off"); r.setTag(s); return r;
  }
  /** A switch. The phone's own one draws its knob outside the rail. */
  final class Knob extends View {
    boolean on; private float at; private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); Knob(boolean on) { super(a); this.on = on; at = on ? 1 : 0; setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); }
    void turn(boolean on) { this.on = on; android.animation.ValueAnimator v = android.animation.ValueAnimator.ofFloat(at, on ? 1 : 0); v.setDuration(160); v.addUpdateListener(x -> { at = (Float) x.getAnimatedValue(); invalidate(); }); v.start(); }
    @Override protected void onDraw(Canvas c) { float w = getWidth(), h = getHeight(), r = h / 2; p.setColor(mix(high, accent, at)); c.drawRoundRect(0, 0, w, h, r, r, p); if (at < 1) { p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(dp(1.5f)); p.setColor(fade(edge, 1 - at)); c.drawRoundRect(dp(.75f), dp(.75f), w - dp(.75f), h - dp(.75f), r, r, p); p.setStyle(Paint.Style.FILL); } p.setColor(mix(soft, onAccent, at)); c.drawCircle(r + (w - h) * at, r, r * (.52f + .2f * at), p); }
  }
  static int mix(int x, int y, float k) { return Color.argb(Math.round(Color.alpha(x) + (Color.alpha(y) - Color.alpha(x)) * k), Math.round(Color.red(x) + (Color.red(y) - Color.red(x)) * k), Math.round(Color.green(x) + (Color.green(y) - Color.green(x)) * k), Math.round(Color.blue(x) + (Color.blue(y) - Color.blue(x)) * k)); }

  TextView button(String t, String pic, int kind, Runnable go) {
    int in = kind == FULL ? onAccent : kind == TONAL ? onPill : accent; TextView b = bold(text(t, BODY, in)); b.setGravity(Gravity.CENTER); b.setMinHeight(dp(44)); b.setMaxLines(2); b.setPadding(dp(pic == null ? 20 : 14), dp(8), dp(20), dp(8));
    if (pic != null) { Drawable i = icon(pic, in); i.setBounds(0, 0, dp(18), dp(18)); b.setCompoundDrawablesRelative(i, null, null, null); b.setCompoundDrawablePadding(dp(8)); }
    b.setBackground(touch(kind == PLAIN ? null : round(kind == FULL ? accent : pill, 22), 22)); b.setOnClickListener(v -> { buzz(v); go.run(); }); return b;
  }
  /** A wide button with its picture next to the words. */
  LinearLayout act(String t, String pic, Runnable go) { LinearLayout l = line(); l.setGravity(Gravity.CENTER); l.setMinimumHeight(dp(48)); l.setPadding(dp(10), 0, dp(14), 0); l.addView(picture(pic, onPill), box(18, 18)); TextView b = bold(text(t, BODY, onPill)); b.setSingleLine(); b.setPadding(dp(8), 0, 0, 0); l.addView(b); l.setBackground(touch(round(pill, 24), 24)); l.setContentDescription(t); l.setOnClickListener(v -> { buzz(v); go.run(); }); return l; }
  TextView chip(String t, String pic, boolean on, Runnable go) {
    int in = on ? onPill : text; TextView b = bold(text(t, BODY, in)); b.setGravity(Gravity.CENTER); b.setSingleLine(); b.setMinHeight(dp(40)); b.setPadding(dp(pic == null ? 16 : 12), 0, dp(16), 0);
    if (pic != null) { Drawable i = icon(pic, on ? onPill : accent); i.setBounds(0, 0, dp(18), dp(18)); b.setCompoundDrawablesRelative(i, null, null, null); b.setCompoundDrawablePadding(dp(8)); }
    b.setBackground(touch(on ? round(pill, 20) : round(card, 20, dark ? line : edge), 20)); b.setSelected(on); b.setOnClickListener(v -> { buzz(v); go.run(); }); return b;
  }
  /** Chips in one line that can be pushed sideways. */
  HorizontalScrollView strip(View... all) { HorizontalScrollView h = new HorizontalScrollView(a); h.setHorizontalScrollBarEnabled(false); h.setClipToPadding(false); h.setPadding(dp(16), 0, dp(16), 0); LinearLayout l = line(); for (View v : all) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2); if (l.getChildCount() > 0) p.leftMargin = dp(8); l.addView(v, p); } h.addView(l); return h; }
  EditText field(String hint, String now, boolean many) {
    EditText e = new EditText(a); e.setHint(hint); e.setText(now); e.setTextSize(16); e.setTextColor(text); e.setHintTextColor(fade(soft, .85f)); e.setBackground(round(high, 16)); e.setPadding(dp(16), dp(13), dp(16), dp(13)); if (!many) { e.setSingleLine(); e.setImeOptions(EditorInfo.IME_ACTION_DONE); } else { e.setMinLines(4); e.setMaxLines(9); e.setGravity(Gravity.TOP | Gravity.START); e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES); } e.setSelection(e.length()); return e;
  }
  void keys(EditText e, boolean show) { InputMethodManager m = a.getSystemService(InputMethodManager.class); if (show) { e.requestFocus(); e.postDelayed(() -> m.showSoftInput(e, 0), 80); } else { m.hideSoftInputFromWindow(e.getWindowToken(), 0); e.clearFocus(); } }
  /** Nothing here yet, and what to do about it. */
  LinearLayout empty(String pic, String t, String why) { LinearLayout c = column(); c.setGravity(Gravity.CENTER_HORIZONTAL); c.setPadding(dp(32), dp(40), dp(32), dp(32)); c.addView(disc(pic, soft, 72), box(72, 72)); TextView h = text(t, ROW); h.setGravity(Gravity.CENTER); h.setPadding(0, dp(16), 0, dp(4)); c.addView(bold(h)); TextView w = text(why, BODY, soft); w.setGravity(Gravity.CENTER); c.addView(w); return c; }

  private Sheet open; void closeSheet() { if (open != null && open.box.isShowing()) open.box.dismiss(); open = null; }
  static void buzz(View v) { v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); }
  void say(String t) { Toast.makeText(a, t, Toast.LENGTH_SHORT).show(); }

  /** A sheet that comes up from the bottom, with a title, what you put in it, and buttons. */
  final class Sheet {
    final Dialog box = new Dialog(a, android.R.style.Theme_Translucent_NoTitleBar); final LinearLayout in = column(), foot = line(); boolean stay; private final LinearLayout all = column(); // stay: a button sets it when something is still missing
    Sheet(String title, String why) {
      View grip = new View(a); grip.setBackground(round(edge, 2)); LinearLayout.LayoutParams g = box(36, 4); g.gravity = Gravity.CENTER_HORIZONTAL; g.bottomMargin = dp(16); all.addView(grip, g); TextView t = text(title, TITLE); t.setAccessibilityHeading(true); all.addView(t); if (why != null) { TextView w = text(why, BODY, soft); w.setPadding(0, dp(6), 0, 0); all.addView(w); }
      ScrollView s = new ScrollView(a) { @Override protected void onMeasure(int w, int h) { super.onMeasure(w, View.MeasureSpec.makeMeasureSpec(Math.round(a.getResources().getDisplayMetrics().heightPixels * .56f), View.MeasureSpec.AT_MOST)); } }; s.setVerticalScrollBarEnabled(false); in.setPadding(0, dp(16), 0, dp(8)); s.addView(in); all.addView(s); foot.setGravity(Gravity.END | Gravity.CENTER_VERTICAL); foot.setPadding(0, dp(8), 0, 0); all.addView(foot);
      GradientDrawable b = new GradientDrawable(); b.setColor(dark ? 0xFF1F1D29 : 0xFFFFFFFF); b.setCornerRadii(new float[]{dp(28), dp(28), dp(28), dp(28), 0, 0, 0, 0}); all.setBackground(b); all.setClickable(true);
      FrameLayout f = new FrameLayout(a); f.setBackgroundColor(0x99000000); f.setOnClickListener(v -> close()); f.addView(all, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM)); box.setContentView(f); Window w = box.getWindow(); w.setLayout(-1, -1); WindowManager.LayoutParams p = w.getAttributes(); p.setFitInsetsTypes(0); p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS; w.setAttributes(p); w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS); w.setDecorFitsSystemWindows(false); w.setStatusBarColor(0); w.setNavigationBarColor(0); w.setNavigationBarContrastEnforced(false); w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING);
      f.setOnApplyWindowInsetsListener((v, i) -> { int k = Math.max(i.getInsets(WindowInsets.Type.navigationBars()).bottom, i.getInsets(WindowInsets.Type.ime()).bottom); all.setPadding(dp(24), dp(12), dp(24), k + dp(16)); return i; });
    }
    Sheet button(String t, int kind, Runnable go) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2); p.leftMargin = dp(8); foot.addView(Ui.this.button(t, null, kind, () -> { if (go != null) go.run(); if (stay) stay = false; else close(); }), p); return this; }
    Sheet show() { if (a.isFinishing()) return this; open = this; box.show(); all.setTranslationY(dp(420)); all.animate().translationY(0).setDuration(280).setInterpolator(new DecelerateInterpolator(1.8f)); return this; }
    void close() { all.animate().translationY(all.getHeight()).setDuration(180).setInterpolator(new AccelerateInterpolator()).withEndAction(() -> { try { box.dismiss(); } catch (RuntimeException e) { /* the page is gone already */ } }); }
  }
}
