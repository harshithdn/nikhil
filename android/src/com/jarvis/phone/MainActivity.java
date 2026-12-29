package com.jarvis.phone;
import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.os.*;
import android.view.*;
import android.view.animation.DecelerateInterpolator;
import android.widget.*;
import java.util.*;

/** The app: Home, Plans, Explore and Activity, with Settings behind the gear. */
public class MainActivity extends Activity {
  private static final String[][] TABS = {{"home", "Home"}, {"plans", "Plans"}, {"explore", "Explore"}, {"history", "Activity"}};
  Ui u; private FrameLayout root, stage; private LinearLayout nav; private View veil; private Home home; private final Page[] tabs = new Page[4]; private final ArrayDeque<Page> over = new ArrayDeque<>(); private int tab, top, bottom, keys; private boolean wantStart; private String later = ""; static volatile boolean shown; // shown: this app is in front, so the floating button is not needed
  private final Handler ui = new Handler(Looper.getMainLooper()); private final Runnable tick = new Runnable() { public void run() { now().tick(); if (!later.isEmpty() && JarvisService.me != null) { String x = later; later = ""; MainActivity.this.run(x); } ui.postDelayed(this, 120); } };

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b); u = new Ui(this); Window w = getWindow(); w.setDecorFitsSystemWindows(false); w.setStatusBarColor(0); w.setNavigationBarColor(0); w.setNavigationBarContrastEnforced(false); root = new FrameLayout(this); root.setBackgroundColor(u.back); stage = new FrameLayout(this); root.addView(stage, new FrameLayout.LayoutParams(-1, -1));
    home = new Home(this); tabs[0] = home; tabs[1] = new Plans(this); tabs[2] = new Explore(this); tabs[3] = new Diary(this); veil = new View(this); veil.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, new int[]{u.back & 0xFFFFFF, Ui.fade(u.back, .94f), u.back})); root.addView(veil, new FrameLayout.LayoutParams(-1, u.dp(96), Gravity.BOTTOM)); FrameLayout.LayoutParams d = new FrameLayout.LayoutParams(-1, u.dp(60), Gravity.BOTTOM); d.leftMargin = d.rightMargin = u.dp(16); root.addView(home.dock, d);
    nav = u.line(); nav.setBackgroundColor(u.card); nav.setGravity(Gravity.TOP); nav.setElevation(u.dp(6)); for (int i = 0; i < 4; i++) { int k = i; LinearLayout c = u.column(); c.setGravity(Gravity.CENTER_HORIZONTAL); c.setPadding(0, u.dp(10), 0, u.dp(8)); c.addView(u.picture(TABS[i][0], u.soft), u.box(60, 30)); TextView t = u.text(TABS[i][1], Ui.SMALL, u.soft); t.setPadding(0, u.dp(4), 0, 0); t.setGravity(Gravity.CENTER); c.addView(t); c.setContentDescription(TABS[i][1]); c.setOnClickListener(v -> { Ui.buzz(v); open(k); }); nav.addView(c, Ui.rest()); } root.addView(nav, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
    root.setOnApplyWindowInsetsListener((v, i) -> { android.graphics.Insets s = i.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout()); top = s.top; bottom = s.bottom; keys = i.getInsets(WindowInsets.Type.ime()).bottom; place(); return i; }); setContentView(root);
    WindowInsetsController c = w.getInsetsController(); int light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS; if (c != null) c.setSystemBarsAppearance(u.dark ? 0 : light, light); wantStart = getIntent().getBooleanExtra("start", false); show(b == null ? where(getIntent()) : b.getInt("tab", 0)); if (b != null && b.getBoolean("setup")) push(new Setup(this)); take(getIntent());
  }
  private static int where(Intent i) { String t = i.getStringExtra("tab"); return "plans".equals(t) ? 1 : "explore".equals(t) ? 2 : "activity".equals(t) ? 3 : 0; }
  /** Opens one of the pages behind Settings, for a shortcut or a message. */
  private void deeper(Intent i) { String t = i.getStringExtra("page"); Page p = t == null ? null : t.equals("settings") ? new Setup(this) : t.equals("voice") ? new Setup.Speaker(this) : t.equals("hearing") ? new Setup.Hearing(this) : t.equals("permissions") ? new Setup.Allow(this) : t.equals("privacy") ? new Setup.Privacy(this) : t.equals("unlock") ? new Setup.Unlock(this) : t.equals("about") ? new Setup.About(this) : null; i.removeExtra("page"); if (p != null) { over.clear(); push(p); } }
  private void take(Intent i) { deeper(i); String x = i.getStringExtra("run"); if (x != null) { later = x; i.removeExtra("run"); } }
  @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putInt("tab", tab); b.putBoolean("setup", !over.isEmpty()); }
  /** Opening the app starts listening. Stop lasts until the app is opened again. */
  @Override protected void onStart() { super.onStart(); wantStart = true; }
  @Override protected void onDestroy() { u.closeSheet(); super.onDestroy(); }
  @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); if (i.getStringExtra("tab") != null || i.getStringExtra("page") != null) u.closeSheet(); wantStart |= i.getBooleanExtra("start", false); take(i); if (i.getStringExtra("tab") != null) open(where(i)); }
  @Override protected void onResume() { super.onResume(); shown = true; if (wantStart) { wantStart = false; if (!JarvisService.running) begin(); } now().build(); ui.removeCallbacks(tick); ui.post(tick); }
  @Override protected void onPause() { super.onPause(); shown = false; ui.removeCallbacks(tick); }
  @Override public void onConfigurationChanged(Configuration c) { super.onConfigurationChanged(c); if (Ui.dark(this) != u.dark) recreate(); }
  void restyle() { if (Ui.dark(this) != u.dark) recreate(); }

  private Page now() { return over.isEmpty() ? tabs[tab] : over.peek(); }
  void open(int k) { if (k == tab && over.isEmpty()) { tabs[k].scroll.smoothScrollTo(0, 0); return; } over.clear(); show(k); }
  void push(Page p) { over.push(p); show(tab); }
  void back() { if (!over.isEmpty()) { over.pop(); show(tab); } else if (tab != 0) show(0); else finishAfterTransition(); }
  @Override public void onBackPressed() { if (over.isEmpty() && tab == 0) super.onBackPressed(); else back(); }
  private void show(int k) {
    tab = k; Page p = now(); if (home.text.hasFocus()) u.keys(home.text, false); stage.removeAllViews(); if (p.view.getParent() != null) ((ViewGroup) p.view.getParent()).removeView(p.view); stage.addView(p.view, new FrameLayout.LayoutParams(-1, -1)); p.build(); place(); p.view.setAlpha(0); p.view.setTranslationY(u.dp(10)); p.view.animate().alpha(1).translationY(0).setDuration(200).setInterpolator(new DecelerateInterpolator());
    for (int i = 0; i < 4; i++) { boolean on = i == k; LinearLayout c = (LinearLayout) nav.getChildAt(i); ImageView v = (ImageView) c.getChildAt(0); v.setImageDrawable(u.icon(TABS[i][0], on ? u.onPill : u.soft)); v.setPadding(u.dp(3), u.dp(3), u.dp(3), u.dp(3)); v.setBackground(on ? u.round(u.pill, 15) : null); TextView t = (TextView) c.getChildAt(1); t.setTextColor(on ? u.text : u.soft); c.setSelected(on); }
  }
  /** Keeps everything clear of the bars of the phone and of the keyboard. */
  private void place() {
    boolean typing = keys > bottom, first = over.isEmpty() && tab == 0; nav.setPadding(0, 0, 0, bottom); nav.setVisibility(typing || !over.isEmpty() ? View.GONE : View.VISIBLE); int bar = typing ? keys : over.isEmpty() ? bottom + u.dp(74) : bottom; home.dock.setVisibility(first ? View.VISIBLE : View.GONE); FrameLayout.LayoutParams d = (FrameLayout.LayoutParams) home.dock.getLayoutParams(); d.bottomMargin = bar + u.dp(10); home.dock.setLayoutParams(d); d = (FrameLayout.LayoutParams) veil.getLayoutParams(); d.height = bar + u.dp(84); veil.setLayoutParams(d); veil.setVisibility(first ? View.VISIBLE : View.GONE); now().inset(top, bar + (first ? u.dp(76) : 0));
  }

  // ---- what the pages use ----
  boolean run(String t) { if (t.trim().isEmpty()) return false; if (!JarvisService.running) { u.say("Switch Nikhil on first."); return false; } JarvisService.typed.offer(t.trim()); if (now() == home) home.scroll.smoothScrollTo(0, 0); return true; }
  /** Puts the start of a sentence into the box, for you to finish. */
  void fill(String t) { open(0); home.text.setText(t); home.text.setSelection(t.length()); u.keys(home.text, true); }
  void go(Intent i) { try { startActivity(i); } catch (ActivityNotFoundException e) { u.say("Your phone has no page for this. Look in Settings under Apps, Nikhil."); } }
  /** Your voice may open this phone, so nobody else may teach it another one while the phone lies open: the phone itself asks for your finger, face or PIN first. Nikhil only learns whether it was right. */
  void surely(Runnable then) {
    if (!Latch.has(this)) { then.run(); return; } android.hardware.biometrics.BiometricPrompt p = new android.hardware.biometrics.BiometricPrompt.Builder(this).setTitle("Is it you?").setSubtitle("Your voice will open this phone, so your phone asks first.").setAllowedAuthenticators(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG | android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL).build();
    p.authenticate(new CancellationSignal(), getMainExecutor(), new android.hardware.biometrics.BiometricPrompt.AuthenticationCallback() { @Override public void onAuthenticationSucceeded(android.hardware.biometrics.BiometricPrompt.AuthenticationResult r) { then.run(); } @Override public void onAuthenticationError(int code, CharSequence m) { if (code != android.hardware.biometrics.BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED && code != android.hardware.biometrics.BiometricPrompt.BIOMETRIC_ERROR_CANCELED) u.say(String.valueOf(m)); } });
  }
  void tapped() { JarvisService s = JarvisService.me; if (s != null) s.tapped(); else if (!JarvisService.running) begin(); }
  void toggle() { if (!JarvisService.running) begin(); else stopService(new Intent(this, JarvisService.class)); }
  void permit(String p) { if (shouldShowRequestPermissionRationale(p) || !Brain.prefs(this).getBoolean("asked " + p, false)) { Brain.prefs(this).edit().putBoolean("asked " + p, true).apply(); requestPermissions(p.equals(Manifest.permission.CALL_PHONE) ? new String[]{p, Manifest.permission.ANSWER_PHONE_CALLS} : new String[]{p}, 2); } else go(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + getPackageName()))); }
  private void begin() {
    if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS, Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE}, 1); else startForegroundService(new Intent(this, JarvisService.class));
  }
  @Override public void onRequestPermissionsResult(int r, String[] p, int[] g) { if (r != 1) return; if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) begin(); else u.say("Nikhil needs the microphone to hear you."); }
}
