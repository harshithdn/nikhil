package com.jarvis.phone;
import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.view.animation.*;
import android.view.inputmethod.*;
import android.widget.*;

/** The app: a 3D stage behind glass buttons. */
public class MainActivity extends Activity {
  private static final int NIGHT = 0xFF05030C, TEXT = 0xFFF6F3FF, SOFT = 0xFFC9C3E4, PINK = 0xFFFF4FA8, VIOLET = 0xFF8A5BFF;
  /** Picture, name, what it says to Nikhil (a trailing space means you finish the sentence), colours. */
  private static final Object[][] TILES = {
    {"music", "Play music", "Play music", 0xFFFF5FB4, 0xFF8A3DFF}, {"chat", "WhatsApp", "Open WhatsApp", 0xFF4BEB8C, 0xFF0A9E6B}, {"video", "YouTube", "Open YouTube", 0xFFFF6B5E, 0xFFE0103C}, {"eye", "My screen", "What's on my screen?", 0xFF5AD8FF, 0xFF2B5BFF},
    {"cloud", "Weather", "Weather", 0xFF7FC4FF, 0xFF3E6BFF}, {"call", "Call", "Call ", 0xFF62F0B0, 0xFF0C8F8F}, {"alarm", "Alarm", "Set an alarm for ", 0xFFFFC45A, 0xFFFF6A2B}, {"place", "Maps", "Navigate to ", 0xFF6BE58A, 0xFF1C9BE0},
    {"torch", "Torch", "Torch on", 0xFFFFE070, 0xFFFF9A1F}, {"next", "Next song", "Next song", 0xFFD07BFF, 0xFF5B3DFF}, {"search", "Search", "Search for ", 0xFF8FA0FF, 0xFF6A3DFF}, {"shot", "Screenshot", "Take a screenshot", 0xFFFF8FB4, 0xFFB03DFF}};
  private Scene scene; private FrameLayout root, bar; private ScrollView page; private HorizontalScrollView row; private LinearLayout tiles, setup, chat, list; private View hero; private EditText in; private TextView state, hint, power, brain; private ImageView go;
  private int shown = -1, mood = -1; private boolean wantStart, torch; private String setupKey = ""; private float d;
  private final Handler ui = new Handler(Looper.getMainLooper());
  private final Runnable tick = new Runnable() { public void run() { refresh(); ui.postDelayed(this, 120); } };
  private final Choreographer.FrameCallback lean = new Choreographer.FrameCallback() { public void doFrame(long t) { tilt(); Choreographer.getInstance().postFrameCallback(this); } };

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b); d = getResources().getDisplayMetrics().density; getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); getWindow().setDecorFitsSystemWindows(false); getWindow().setStatusBarColor(0); getWindow().setNavigationBarColor(0); getWindow().setNavigationBarContrastEnforced(false);
    root = new FrameLayout(this); root.setBackgroundColor(NIGHT); scene = new Scene(this); root.addView(scene, new FrameLayout.LayoutParams(-1, -1));
    LinearLayout l = column(); hero = new View(this); hero.setContentDescription("Nikhil. Tap to talk or to stop."); hero.setOnClickListener(v -> { buzz(v); tapped(); }); l.addView(hero, new LinearLayout.LayoutParams(-1, dp(460)));
    state = text("", 31, TEXT, true); state.setGravity(Gravity.CENTER); state.setTypeface(Typeface.create("sans-serif-black", Typeface.NORMAL)); state.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE); l.addView(state);
    hint = text("", 16, SOFT, false); hint.setGravity(Gravity.CENTER); hint.setMinLines(2); hint.setMaxLines(4); hint.setPadding(dp(28), dp(4), dp(28), dp(4)); hint.setShadowLayer(dp(6), 0, 0, 0xE6000010); l.addView(hint);
    setup = column(); setup.setPadding(dp(18), 0, dp(18), 0); l.addView(setup);
    row = new HorizontalScrollView(this); row.setHorizontalScrollBarEnabled(false); row.setClipChildren(false); row.setClipToPadding(false); tiles = new LinearLayout(this); tiles.setPadding(dp(18), dp(10), dp(18), dp(18)); tiles.setClipChildren(false); tiles.setClipToPadding(false); row.addView(tiles); for (Object[] t : TILES) tiles.addView(tile(t), new LinearLayout.LayoutParams(dp(104), dp(124))); row.setOnScrollChangeListener((v, x, y, ox, oy) -> wheel()); l.addView(row);
    list = column(); list.setPadding(dp(18), dp(6), dp(18), 0); list.setClipChildren(false); list.setClipToPadding(false); l.addView(list); l.setClipChildren(false); l.setClipToPadding(false);
    chat = column(); chat.setClipChildren(false); list.addView(chat); list.addView(head("Make it yours"), gap(18));
    list.addView(link("voice", "Teach Nikhil my voice", "So it wakes up better when you call it", () -> { if (JarvisService.running) { JarvisService.teach = 1; page.smoothScrollTo(0, 0); } else say("Switch Nikhil on first."); }), gap(10));
    list.addView(link("music", "Nikhil's voice", "Five soft ones and more. Tap one to hear it", this::voices), gap(10));
    list.addView(link("chat", "My languages", "Speak English, Telugu, Kannada or Hindi", this::languages), gap(10));
    list.addView(link("rules", "My rules for Nikhil", "How it should talk and work for you", () -> ask("My rules", "For example: answer in short sentences. Always use ViTune for songs.", Brain.prefs(this).getString("rules", ""), v -> Brain.prefs(this).edit().putString("rules", v.trim()).apply())), gap(10));
    list.addView(link("memory", "What Nikhil remembers", "Look at it, change it or clear it", () -> ask("Memory", "Edit or clear what Nikhil remembers.", Brain.prefs(this).getString("memory", ""), v -> Brain.prefs(this).edit().putString("memory", v.trim()).apply())), gap(10));
    brain = text("", 14, SOFT, true); brain.setGravity(Gravity.CENTER); list.addView(brain, gap(24)); TextView foot = text("Only this phone listens for the name Nikhil. After you call it, what you say goes to Google's speech service, because that is what understands Telugu, Kannada and Hindi. Choose only English under My languages and your voice stays on this phone. For free speech and multi-step tasks, the text, and the words or a picture of your screen when needed, go to Claude through your own subscription. Payment and banking apps are never opened, read or pictured. While awake, Nikhil hears anyone nearby, so say stop when you're done.", 13, SOFT, false); list.addView(foot, gap(10));
    page = new ScrollView(this); page.setVerticalScrollBarEnabled(false); page.setClipChildren(false); page.setClipToPadding(false); page.addView(l); page.setOnScrollChangeListener((v, x, y, ox, oy) -> cards()); root.addView(page, new FrameLayout.LayoutParams(-1, -1));
    power = text("", 13, TEXT, true); power.setGravity(Gravity.CENTER); power.setPadding(dp(14), 0, dp(14), 0); power.setOnClickListener(v -> { buzz(v); toggle(); }); FrameLayout.LayoutParams q = new FrameLayout.LayoutParams(-2, dp(38), Gravity.TOP | Gravity.END); root.addView(power, q);
    bar = new FrameLayout(this); bar.setClipChildren(false); View shade = new View(this); shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0, 0xCC05030C, 0xF005030C})); FrameLayout.LayoutParams sh = new FrameLayout.LayoutParams(-1, dp(120), Gravity.BOTTOM); root.addView(shade, sh);
    LinearLayout pill = new LinearLayout(this); pill.setGravity(Gravity.CENTER_VERTICAL); GradientDrawable deep = new GradientDrawable(); deep.setColor(0xE6120A28); deep.setCornerRadius(dp(32)); pill.setBackground(new LayerDrawable(new Drawable[]{deep, new Glass(d, 32, VIOLET)})); pill.setPadding(dp(22), 0, dp(4), 0); in = new EditText(this); in.setHint("Ask or tell Nikhil anything"); in.setHintTextColor(0xFFB4ADD2); in.setTextColor(TEXT); in.setTextSize(16); in.setBackground(null); in.setPadding(0, 0, 0, 0); in.setSingleLine(); in.setImeOptions(EditorInfo.IME_ACTION_SEND); in.setOnEditorActionListener((v, a, e) -> { send(); return true; }); pill.addView(in, new LinearLayout.LayoutParams(0, dp(60), 1));
    go = new ImageView(this); go.setOnClickListener(v -> { buzz(v); if (in.getText().toString().trim().isEmpty()) tapped(); else send(); }); press(go); pill.addView(go, new LinearLayout.LayoutParams(dp(58), dp(58))); FrameLayout.LayoutParams z = new FrameLayout.LayoutParams(-1, dp(62), Gravity.BOTTOM); z.setMargins(dp(14), dp(26), dp(14), dp(12)); bar.addView(pill, z); root.addView(bar, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
    in.addTextChangedListener(new android.text.TextWatcher() { public void beforeTextChanged(CharSequence s, int a, int c, int e) {} public void onTextChanged(CharSequence s, int a, int c, int e) {} public void afterTextChanged(android.text.Editable s) { button(); } });
    root.setOnApplyWindowInsetsListener((v, w) -> { android.graphics.Insets s = w.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout()), k = w.getInsets(WindowInsets.Type.ime()); int bottom = Math.max(s.bottom, k.bottom); q.setMargins(0, s.top + dp(2), dp(10), 0); power.setLayoutParams(q); bar.setPadding(0, 0, 0, bottom); sh.height = bottom + dp(110); shade.setLayoutParams(sh); page.setPadding(0, 0, 0, bottom + dp(96)); return WindowInsets.CONSUMED; });
    root.addOnLayoutChangeListener((v, a, t, r, m, oa, ot, or, om) -> { int h = Math.round((m - t) * .555f); if (h > 0 && hero.getLayoutParams().height != h) { hero.getLayoutParams().height = h; hero.post(hero::requestLayout); } });
    setContentView(root); wantStart = getIntent().getBooleanExtra("start", false); button(); row.post(this::wheel); enter();
  }
  /** Everything flies in after the portal opens. */
  private void enter() { View[] a = {state, hint, row, bar, power}; for (int i = 0; i < a.length; i++) { a[i].setAlpha(0); a[i].setTranslationY(dp(i == 4 ? -40 : 70)); a[i].animate().alpha(1).translationY(0).setStartDelay(900 + i * 110).setDuration(700).setInterpolator(new OvershootInterpolator(1.1f)); } }
  /** Opening the app starts listening. Stop lasts until the app is opened again. */
  @Override protected void onStart() { super.onStart(); wantStart = true; }
  @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); wantStart |= i.getBooleanExtra("start", false); }
  @Override protected void onResume() { super.onResume(); scene.onResume(); ui.post(tick); Choreographer.getInstance().postFrameCallback(lean); if (wantStart) { wantStart = false; if (!JarvisService.running) begin(); } }
  @Override protected void onPause() { super.onPause(); scene.onPause(); ui.removeCallbacks(tick); Choreographer.getInstance().removeFrameCallback(lean); }

  private int dp(float v) { return Math.round(v * d); }
  private LinearLayout column() { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); return l; }
  private LinearLayout.LayoutParams gap(int top) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.topMargin = dp(top); return p; }
  private TextView text(String t, int sp, int color, boolean bold) { TextView v = new TextView(this); v.setText(t); v.setTextSize(sp); v.setTextColor(color); if (bold) v.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL)); return v; }
  private Drawable icon(String n) { return getDrawable(getResources().getIdentifier("i_" + n, "drawable", getPackageName())).mutate(); }
  private Drawable touch(Drawable g, int r) { GradientDrawable m = new GradientDrawable(); m.setColor(-1); m.setCornerRadius(dp(r)); return new RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), g, m); }
  private void buzz(View v) { v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); }
  private void say(String t) { Toast.makeText(this, t, Toast.LENGTH_SHORT).show(); }
  /** Pressed things sink in towards your finger. */
  private void press(View v) { v.setOnTouchListener((x, e) -> { int a = e.getActionMasked(); if (a == MotionEvent.ACTION_DOWN) { x.setTag(1); x.animate().scaleX(.9f).scaleY(.9f).rotationX((x.getHeight() / 2f - e.getY()) / x.getHeight() * 26).setStartDelay(0).setDuration(90).setInterpolator(new DecelerateInterpolator()); } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) x.animate().scaleX(1).scaleY(1).rotationX(0).setStartDelay(0).setDuration(380).setInterpolator(new OvershootInterpolator(2.6f)).withEndAction(() -> { x.setTag(null); wheel(); }); return false; }); }
  private View tile(Object[] t) {
    LinearLayout c = column(); c.setGravity(Gravity.CENTER); c.setBackground(touch(new Glass(d, 26, (int) t[4]), 26)); c.setPadding(dp(4), dp(8), dp(4), dp(8)); c.setCameraDistance(2600 * d); View i = new View(this); i.setBackground(new Glass(d, 19, (int) t[3], (int) t[4], true, icon((String) t[0]))); c.addView(i, new LinearLayout.LayoutParams(dp(66), dp(66)));
    TextView n = text((String) t[1], 13, TEXT, true); n.setGravity(Gravity.CENTER); n.setMaxLines(1); n.setPadding(0, dp(5), 0, 0); c.addView(n); c.setContentDescription((String) t[1]); press(c);
    c.setOnClickListener(v -> { buzz(v); String s = (String) t[2]; if (t[0].equals("torch")) { torch = !torch; s = torch ? "Torch on" : "Torch off"; } if (!s.endsWith(" ")) { run(s); return; } in.setText(s); in.setSelection(s.length()); in.requestFocus(); getSystemService(InputMethodManager.class).showSoftInput(in, 0); }); return c;
  }
  private TextView head(String t) { TextView v = text(t, 20, TEXT, true); v.setTypeface(Typeface.create("sans-serif-black", Typeface.NORMAL)); return v; }
  private View link(String pic, String t, String why, Runnable go) {
    LinearLayout c = new LinearLayout(this); c.setGravity(Gravity.CENTER_VERTICAL); c.setBackground(touch(new Glass(d, 24, VIOLET), 24)); c.setPadding(dp(10), dp(8), dp(16), dp(8)); View i = new View(this); i.setBackground(new Glass(d, 16, PINK, VIOLET, true, icon(pic))); c.addView(i, new LinearLayout.LayoutParams(dp(56), dp(56)));
    LinearLayout w = column(); w.setPadding(dp(10), 0, 0, 0); w.addView(text(t, 16, TEXT, true)); w.addView(text(why, 13, SOFT, false)); c.addView(w, new LinearLayout.LayoutParams(0, -2, 1)); c.setCameraDistance(3000 * d); press(c); c.setOnClickListener(v -> { buzz(v); go.run(); }); return c;
  }
  /** Tap a voice to hear it, in any of your languages. */
  private void voices() {
    JarvisService s = JarvisService.me; if (s == null) { say("Switch Nikhil on first."); return; } int was = JarvisService.who; java.util.List<String> l = s.langs(); String[] at = {l.get(0)}; int[] now = {was};
    AlertDialog box = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle("Tap a voice to hear it").setSingleChoiceItems(JarvisService.WHO, was, (x, i) -> s.speaker(now[0] = i, at[0])).setPositiveButton("Use this voice", null).setNegativeButton("Cancel", (x, w) -> s.speaker(was, null)).setNeutralButton("In " + Tongue.name(at[0]), null).show();
    Button b = box.getButton(AlertDialog.BUTTON_NEUTRAL); if (l.size() < 2) b.setVisibility(View.GONE); b.setOnClickListener(v -> { at[0] = l.get((l.indexOf(at[0]) + 1) % l.size()); b.setText("In " + Tongue.name(at[0])); s.speaker(now[0], at[0]); });
  }
  private void languages() {
    String[] l = {"\u0C24\u0C46\u0C32\u0C41\u0C17\u0C41  Telugu", "\u0C95\u0CA8\u0CCD\u0CA8\u0CA1  Kannada", "\u0939\u093F\u0902\u0926\u0940  Hindi"}, k = {"te", "kn", "hi"}; String now = Brain.prefs(this).getString("langs", "en,te,kn,hi"); boolean[] on = new boolean[3]; for (int i = 0; i < 3; i++) on[i] = now.contains(k[i]);
    new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle("Languages besides English").setMultiChoiceItems(l, on, (x, i, b) -> on[i] = b).setNegativeButton("Cancel", null)
        .setPositiveButton("Save", (x, w) -> { StringBuilder s = new StringBuilder("en"); for (int i = 0; i < 3; i++) if (on[i]) s.append(',').append(k[i]); Brain.prefs(this).edit().putString("langs", s.toString()).apply(); }).show();
  }
  private void ask(String title, String why, String now, java.util.function.Consumer<String> save) {
    EditText e = new EditText(this); e.setText(now);
    new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle(title).setMessage(why).setView(e).setPositiveButton("Save", (x, w) -> save.accept(e.getText().toString())).setNegativeButton("Cancel", null).show();
  }

  /** The buttons turn like a wheel around the middle of the screen. */
  private void wheel() { float w = row.getWidth(), x = row.getScrollX(); if (w == 0) return; for (int i = 0; i < tiles.getChildCount(); i++) { View v = tiles.getChildAt(i); float k = Math.max(-1, Math.min(1, (v.getLeft() + v.getWidth() / 2f - x - w / 2) / (w * .58f))), a = Math.abs(k); v.setRotationY(-k * 46); v.setTranslationX(-k * a * dp(20)); v.setTranslationY(a * a * dp(7)); if (v.getTag() == null) { v.setScaleX(1.06f - a * .16f); v.setScaleY(1.06f - a * .16f); } v.setAlpha(1 - a * a * .35f); } }
  /** Cards lean back while they come up from the bottom, and the camera moves with you. */
  private void cards() {
    float h = root.getHeight(), y = page.getScrollY(); if (h == 0) return; scene.scroll = Math.max(0, Math.min(1, y / (h * .5f))); state.setAlpha(Math.max(0, 1 - y / (h * .55f)));
    for (ViewGroup g : new ViewGroup[]{list, chat}) for (int i = 0; i < g.getChildCount(); i++) { View v = g.getChildAt(i); if (v == chat || v.getTag() != null) continue; float top = list.getTop() + (g == chat ? chat.getTop() : 0) + v.getTop() - y, k = Math.max(0, Math.min(1, (top - h * .60f) / (h * .32f))); v.setPivotY(0); v.setRotationX(-k * 40); v.setAlpha(1 - k * .55f); v.setScaleX(1 - k * .10f); }
  }
  private float tx, ty;
  private void tilt() { float x = Scene.tiltX, y = Scene.tiltY; if (Math.abs(x - tx) + Math.abs(y - ty) < .004f) return; tx = x; ty = y; row.setTranslationX(-x * dp(9)); tiles.setRotationX(y * 7); state.setTranslationX(-x * dp(14)); state.setRotationY(x * 9); hint.setTranslationX(-x * dp(7)); bar.setTranslationX(x * dp(3)); }

  private boolean run(String t) { if (t.trim().isEmpty()) return false; if (!JarvisService.running) { say("Switch Nikhil on first."); return false; } JarvisService.typed.offer(t); page.smoothScrollTo(0, 0); return true; }
  private void send() { if (run(in.getText().toString())) { in.setText(""); in.clearFocus(); getSystemService(InputMethodManager.class).hideSoftInputFromWindow(in.getWindowToken(), 0); } }
  private void button() { boolean t = in.getText().toString().trim().isEmpty(); go.setImageDrawable(new Glass(d, 30, PINK, VIOLET, true, icon(t ? "mic" : "send"))); go.setContentDescription(t ? "Talk to Nikhil" : "Send"); }
  private void tapped() { JarvisService s = JarvisService.me; if (s != null) s.tapped(); else if (!JarvisService.running) begin(); }
  private void toggle() { if (!JarvisService.running) begin(); else stopService(new Intent(this, JarvisService.class)); }

  private void refresh() {
    boolean on = JarvisService.running; int m = on ? JarvisService.mode : 0; String s = on ? JarvisService.status : "Nikhil is off", h = !on ? "Tap me to switch on." : m > 1 && !JarvisService.heard.isEmpty() ? JarvisService.heard : JarvisService.awake ? "Keep going. Say \"stop\" when you're done." : (Buds.on ? "I hear you through your earbuds.\n" : "") + "It beeps, then listens until you say \"stop\".\nYou can leave this app.";
    if (!s.contentEquals(state.getText())) { state.setText(s); if (state.getAlpha() == 1) { state.setScaleX(.86f); state.setScaleY(.86f); state.animate().scaleX(1).scaleY(1).setStartDelay(0).setDuration(420).setInterpolator(new OvershootInterpolator(2.2f)); } } if (!h.contentEquals(hint.getText())) hint.setText(h);
    if (m != mood) { mood = m; state.setShadowLayer(dp(16), 0, 0, Orb.COLORS[m]); hint.setTextColor(m > 1 ? TEXT : SOFT); power.setText(on ? "\u25CF  On" : "\u25CB  Off"); power.setTextColor(on ? 0xFF7DF5B5 : TEXT); power.setContentDescription(on ? "Nikhil is on. Tap to switch off." : "Nikhil is off. Tap to switch on."); power.setBackground(touch(new Glass(d, 24, on ? 0xFF2BD98A : 0xFF8C93B8), 24)); }
    brain.setText(Brain.via.isEmpty() ? "Brain: Claude on this phone" : "Brain: connected to " + Brain.via);
    boolean hands = Hands.me != null, bat = getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName()); String k = hands + "" + bat;
    if (!k.equals(setupKey)) {
      setupKey = k; setup.removeAllViews();
      if (!hands) step("Allow screen control", "Lets Nikhil open apps and press buttons. Your phone pauses this in Settings, the Play Store and Termux.", new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
      if (!bat) step("Keep running in the background", "Stops Android from closing Nikhil when the screen is off.", new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + getPackageName())));
    }
    if (shown != JarvisService.turns) {
      boolean first = shown < 0; shown = JarvisService.turns; chat.removeAllViews(); synchronized (JarvisService.history) { if (!JarvisService.history.isEmpty()) chat.addView(head("What we did"), gap(4)); for (String[] x : JarvisService.history) {
        LinearLayout c = column(); c.setBackground(new Glass(d, 22, PINK)); c.setPadding(dp(18), dp(13), dp(18), dp(15)); c.setCameraDistance(3000 * d); c.addView(text(x[0], 14, SOFT, false)); TextView r = text(x[1], 17, TEXT, true); r.setPadding(0, dp(3), 0, 0); c.addView(r); chat.addView(c, gap(10));
      } } if (!first && chat.getChildCount() > 1) { View v = chat.getChildAt(1); v.setTag(1); v.setTranslationY(dp(60)); v.setRotationX(-50); v.setAlpha(0); v.animate().translationY(0).rotationX(0).alpha(1).setDuration(620).setInterpolator(new OvershootInterpolator(1.2f)).withEndAction(() -> { v.setTag(null); cards(); }); } chat.post(this::cards);
    }
  }
  private void step(String t, String why, Intent i) { View v = link("shield", t, why, () -> startActivity(i)); setup.addView(v, gap(8)); }
  private void begin() {
    if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
      requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS, Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE}, 1);
    else startForegroundService(new Intent(this, JarvisService.class));
  }
  @Override public void onRequestPermissionsResult(int r, String[] p, int[] g) {
    if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) begin(); else Toast.makeText(this, "Nikhil needs the microphone to hear you.", Toast.LENGTH_LONG).show();
  }
}
