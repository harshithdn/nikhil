package com.jarvis.phone;
import android.accessibilityservice.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.hardware.HardwareBuffer;
import android.os.*;
import android.text.TextUtils;
import android.view.*;
import android.view.accessibility.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

/** Presses buttons on screen. Android only allows this after you switch it on in Settings > Accessibility. */
public class Hands extends AccessibilityService {
  static volatile Hands me; static volatile boolean had;
  @Override protected void onServiceConnected() { me = this; had = true; ui.post(this::bubble); }
  @Override public void onAccessibilityEvent(AccessibilityEvent e) { if (e.getPackageName() == null || getPackageName().contentEquals(e.getPackageName())) return; changed = SystemClock.uptimeMillis(); marks.moved(); study(); }
  final Marks marks = new Marks(this);
  private final ExecutorService eyes = Executors.newSingleThreadExecutor(); private volatile boolean looking; private volatile long looked; volatile List<String> onScreen = Collections.emptyList();
  /** Learns the words on the screen while you talk, so that names of songs, people and buttons are heard correctly. */
  void study() {
    if (looking || !JarvisService.awake || SystemClock.uptimeMillis() - looked < 1500) return; looking = true;
    try { eyes.submit(() -> { try { Thread.sleep(200); List<String> l = new ArrayList<>(); for (AccessibilityNodeInfo n : all()) { String s = n.isVisibleToUser() ? tidy(label(n)) : ""; if (s.length() > 2 && s.length() < 45 && !s.contains("hidden]") && !l.contains(s)) l.add(s); if (l.size() >= 70) break; } onScreen = l; } catch (InterruptedException | RuntimeException x) { /* only a help for hearing */ } finally { looked = SystemClock.uptimeMillis(); looking = false; } }); } catch (RejectedExecutionException x) { looking = false; }
  }
  @Override public void onInterrupt() {}
  @Override public void onDestroy() { me = null; marks.end(); eyes.shutdownNow(); ui.removeCallbacksAndMessages(null); if (orb != null) for (View v : new View[]{orb, strip}) try { getSystemService(WindowManager.class).removeView(v); } catch (IllegalArgumentException e) { /* already gone */ } super.onDestroy(); }

  private final Handler ui = new Handler(Looper.getMainLooper()); private FrameLayout strip; private volatile Orb orb; private TextView words; private volatile long changed;
  int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }
  private static final int BIG = 64, SMALL = 48; private final WindowManager.LayoutParams spot = window(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE), beside = window(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE); private int high; private long touched; private boolean big = true, wanted; private volatile boolean aside;
  private static WindowManager.LayoutParams window(int flags) { WindowManager.LayoutParams p = new WindowManager.LayoutParams(-2, -2, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, flags, PixelFormat.TRANSLUCENT); p.gravity = Gravity.END | Gravity.TOP; return p; }
  /** A small floating button on every screen: shows what Nikhil hears and does. Tap it to talk or to stop. Hold and move it up or down. The words next to it let every touch through to the app under them. */
  private void bubble() {
    words = new TextView(this); words.setTextColor(0xFFEAF0FA); words.setTextSize(15); words.setMaxLines(4); words.setEllipsize(TextUtils.TruncateAt.START); words.setMaxWidth(dp(250)); words.setPadding(dp(14), dp(8), dp(14), dp(8));
    GradientDrawable g = new GradientDrawable(); g.setColor(0xF2140B2C); g.setStroke(dp(1), 0x66B79BFF); g.setCornerRadius(dp(18)); words.setBackground(g); strip = new FrameLayout(this); strip.addView(words, new FrameLayout.LayoutParams(-2, -2, Gravity.END | Gravity.CENTER_VERTICAL)); strip.setVisibility(View.GONE);
    orb = new Orb(this); orb.setContentDescription("Nikhil: tap to talk or stop"); orb.setVisibility(View.GONE); high = Brain.prefs(this).getInt("y", dp(420)); wanted = Brain.prefs(this).getBoolean("orb", true);
    orb.setOnTouchListener(new View.OnTouchListener() { float y0; int p0; boolean moved; public boolean onTouch(View v, MotionEvent e) {
      touched = SystemClock.uptimeMillis(); if (e.getAction() == MotionEvent.ACTION_DOWN) { y0 = e.getRawY(); p0 = high; moved = false; }
      else if (e.getAction() == MotionEvent.ACTION_MOVE && (moved || Math.abs(e.getRawY() - y0) > dp(10))) { moved = true; high = Math.max(0, p0 + (int) (e.getRawY() - y0)); place(); }
      else if (e.getAction() == MotionEvent.ACTION_UP) { if (moved) Brain.prefs(Hands.this).edit().putInt("y", high).apply(); else v.performClick(); } return true; } });
    orb.setOnClickListener(v -> { JarvisService s = JarvisService.me; if (s != null) s.tapped(); else if (!JarvisService.running) startActivity(new Intent(this, MainActivity.class).putExtra("start", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); });
    beside.x = dp(BIG + 2); beside.height = dp(120); measure(); WindowManager w = getSystemService(WindowManager.class); try { w.addView(strip, beside); w.addView(orb, spot); } catch (WindowManager.BadTokenException e) { orb = null; return; } ui.post(tick);
  }
  private void measure() { int d = dp(big ? BIG : SMALL); spot.width = spot.height = d; spot.y = high + (dp(BIG) - d) / 2; beside.y = Math.max(0, high + dp(BIG) / 2 - dp(60)); orb.setAlpha(big ? 1 : .6f); }
  private void place() { measure(); WindowManager w = getSystemService(WindowManager.class); try { w.updateViewLayout(orb, spot); w.updateViewLayout(strip, beside); } catch (IllegalArgumentException e) { /* not there yet */ } }
  /** Shows the floating button or takes it away, as you choose under Settings. */
  void button(boolean on) { ui.post(() -> { wanted = on; if (orb != null) { ui.removeCallbacks(tick); tick.run(); } }); }
  private String shown = ""; private long since;
  private final Runnable tick = new Runnable() { public void run() {
    boolean active = JarvisService.running && JarvisService.mode > 1; String t = JarvisService.running ? JarvisService.heard : ""; long now = SystemClock.uptimeMillis(); if (!t.equals(shown)) { shown = t; since = now; words.setText(t); }
    // Gone, not only invisible: an invisible window still catches the touches. Asleep it is small and pale, and away while a video or a game fills the screen sideways.
    boolean lying = getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE, away = aside || !wanted || MainActivity.shown || lying && !active, wide = active || now - touched < 3000;
    if (wide != big) { big = wide; place(); } orb.setVisibility(away ? View.GONE : View.VISIBLE); strip.setVisibility(!away && !t.isEmpty() && (JarvisService.mode > 2 || now - since < 6000) ? View.VISIBLE : View.GONE); orb.invalidate(); ui.postDelayed(this, active ? 90 : 500);
  } };
  /** Circles something on the screen. */
  void ring(AccessibilityNodeInfo n, int ms) {
    Rect b = new Rect(); n.getBoundsInScreen(b); ui.post(() -> {
      WindowManager w = getSystemService(WindowManager.class); GradientDrawable g = new GradientDrawable(); g.setStroke(dp(3), 0xFFFFB454); g.setCornerRadius(dp(14)); View v = new View(this); v.setBackground(g);
      WindowManager.LayoutParams p = new WindowManager.LayoutParams(b.width() + dp(12), b.height() + dp(12), b.left - dp(6), b.top - dp(6), WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT); p.gravity = Gravity.TOP | Gravity.START;
      try { w.addView(v, p); ui.postDelayed(() -> w.removeView(v), ms); } catch (RuntimeException e) { /* only a visual aid */ }
    });
  }
  /** Wait until the screen has stopped changing, at most 2.5 seconds. */
  void settle() throws InterruptedException { Thread.sleep(250); for (int i = 0; i < 22 && SystemClock.uptimeMillis() - changed < 300; i++) Thread.sleep(100); }
  static String id(AccessibilityNodeInfo n) { String s = n.getViewIdResourceName(); return s == null ? "" : s.substring(s.indexOf('/') + 1); }
  /** One thing on the screen: what it says and where it is. */
  static final class Item { final AccessibilityNodeInfo n; final String name, own; final Rect box; Item(AccessibilityNodeInfo n, String name, Rect box) { this.n = n; this.name = name; this.box = box; own = label(n); } String key() { return name + box.centerX() / 40 + "," + box.centerY() / 40; } }
  static String tidy(String l) { l = mask(l); return l.length() > 120 ? l.substring(0, 120) : l; }
  /** Hides codes and card numbers. */
  static String mask(String l) { return l.replaceAll("\\s+", " ").trim().replaceAll("\\b\\d(?:[ -]?\\d){11,18}\\b", "[number hidden]").replaceAll("(?i)\\b(otp|code|pin)\\b(\\D{0,20})\\d{4,8}", "$1$2[hidden]"); }
  /** Can it be pressed? Some apps draw their keys themselves, such as a calculator: those have a name for blind people but don't say that they are buttons. */
  static boolean presses(AccessibilityNodeInfo n) { return n.isClickable() || n.isEditable() || n.isCheckable() || n.isLongClickable() || n.getChildCount() == 0 && (n.getClassName() == null || n.getClassName().toString().trim().isEmpty()) && !label(n).trim().isEmpty() && label(n).length() < 30; }
  /** What is on the screen, numbered: buttons with all the words in them, text boxes and other words, each with its place in percent from the left and the top. Codes and card numbers are hidden. */
  String list(List<Item> out) { return list(out, 9500); }
  /** The same with room for more letters, for screens with a lot on them. */
  String list(List<Item> out, int room) {
    AccessibilityNodeInfo r = root(); if (r == null) return "hidden (nothing readable, or a payment or banking app)"; StringBuilder b = new StringBuilder("app: " + Apps.describe(this, r.getPackageName().toString()) + "\n");
    walk(r, out, b, new HashSet<>(), new int[]{3000, room}, 0, ""); if (keyboard()) b.append("(the keyboard is open)\n"); return b.toString();
  }
  private void walk(AccessibilityNodeInfo n, List<Item> out, StringBuilder b, Set<String> seen, int[] left, int depth, String told) {
    if (n == null || left[0]-- <= 0 || depth > 70 || out.size() >= (left[1] > 9500 ? 260 : 120) || b.length() > left[1] || !n.isVisibleToUser()) return; int W = getResources().getDisplayMetrics().widthPixels, H = getResources().getDisplayMetrics().heightPixels;
    Rect q = new Rect(); n.getBoundsInScreen(q); boolean edit = n.isEditable(), press = presses(n), huge = (long) q.width() * q.height() > (long) W * H * 55 / 100; String l = n.isPassword() ? "password box, only the user fills this" : tidy(label(n));
    if (edit && !n.isPassword()) { String h = n.getHintText() == null ? "" : tidy(n.getHintText().toString()); l = h.isEmpty() || h.equals(l) ? l.isEmpty() ? "empty" : l : l.isEmpty() ? "empty, for: " + h : l + " (for: " + h + ")"; }
    else if (press && l.isEmpty() && !huge) { StringBuilder w = new StringBuilder(); words(n, w, 0); l = tidy(w.toString()); if (l.isEmpty()) l = !id(n).isEmpty() ? id(n).replace('_', ' ') : q.width() > dp(12) && q.height() > dp(12) ? NAMELESS : ""; }
    if (l.isEmpty() && n.getRangeInfo() != null && n.getClassName() != null && n.getClassName().toString().contains("SeekBar")) l = id(n).isEmpty() ? "slider" : id(n).replace('_', ' ');
    if (!l.isEmpty() && !q.isEmpty() && (press || !told.contains(l)) && seen.add(l + q.centerX() / 30 + "," + q.centerY() / 30)) {
      b.append(out.size()).append(": ").append(n.getRangeInfo() != null && n.getClassName() != null && n.getClassName().toString().contains("SeekBar") ? "[slider at " + Math.round(100 * (n.getRangeInfo().getCurrent() - n.getRangeInfo().getMin()) / Math.max(.001f, n.getRangeInfo().getMax() - n.getRangeInfo().getMin())) + "%] " : edit ? n.isFocused() ? "[text box with the cursor] " : "[text box] " : press ? "[button] " : "").append(l).append(" @").append(Math.max(0, Math.min(100, q.centerX() * 100 / W))).append(',').append(Math.max(0, Math.min(100, q.centerY() * 100 / H)))
          .append(n.isCheckable() ? n.isChecked() ? " (on)" : " (off)" : n.isSelected() ? " (selected)" : "").append(n.isEnabled() ? "" : " (greyed out)").append("\n"); out.add(new Item(n, l, q)); if (press) told = told + "\n" + l; }
    for (int i = 0; i < n.getChildCount(); i++) walk(n.getChild(i), out, b, seen, left, depth + 1, told);
  }
  static final String NAMELESS = "icon without a name";
  /** The words inside a button that has no name of its own. */
  private static void words(AccessibilityNodeInfo n, StringBuilder w, int depth) { for (int i = 0; i < n.getChildCount() && w.length() < 120 && depth < 12; i++) { AccessibilityNodeInfo c = n.getChild(i); if (c == null || !c.isVisibleToUser() || presses(c)) continue; String l = tidy(label(c)); if (!l.isEmpty() && w.indexOf(l) < 0) w.append(w.length() > 0 ? ", " : "").append(l); words(c, w, depth + 1); } }
  /** What lies at this place, the smallest thing first. */
  static String under(List<Item> l, int x, int y) { Item f = null; for (Item i : l) if (i.box.contains(x, y) && (f == null || (long) i.box.width() * i.box.height() <= (long) f.box.width() * f.box.height())) f = i; return f == null || f.name.equals(NAMELESS) ? "" : f.name; }
  /** Moves a slider such as brightness to this many percent. */
  boolean slide(AccessibilityNodeInfo n, int percent) {
    AccessibilityNodeInfo.RangeInfo r = n.getRangeInfo(); percent = Math.max(0, Math.min(100, percent)); if (r != null) { Bundle b = new Bundle(); b.putFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE, r.getMin() + (r.getMax() - r.getMin()) * percent / 100f); if (n.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.getId(), b)) return true; }
    Rect q = new Rect(); n.getBoundsInScreen(q); return !q.isEmpty() && root() != null && touch(q.left + q.width() * Math.max(2, Math.min(98, percent)) / 100f, q.centerY(), q.left + q.width() * Math.max(2, Math.min(98, percent)) / 100f, q.centerY(), 60, 1);
  }
  /** Are these words on the screen, for example the name of a song? */
  boolean shows(String what) { String[] w = Tongue.rough(what).split(" "); StringBuilder b = new StringBuilder(" "); for (AccessibilityNodeInfo n : all()) if (n.isVisibleToUser() && !n.isEditable()) b.append(Tongue.rough(label(n))).append(' '); int hit = 0; for (String x : w) if (b.indexOf(" " + x) >= 0) hit++; return w.length > 0 && hit * 3 >= w.length * 2; }
  /** The phone's own windows, such as the quick settings. Payment apps never show up here. */
  private List<AccessibilityNodeInfo> panel() {
    List<AccessibilityNodeInfo> out = new ArrayList<>(); for (AccessibilityWindowInfo w : getWindows()) { AccessibilityNodeInfo r = w.getType() == AccessibilityWindowInfo.TYPE_SYSTEM ? w.getRoot() : null; if (r == null || r.getPackageName() == null) continue; out.add(r); for (int i = out.size() - 1; i < out.size() && i < 4000; i++) for (int k = 0; k < out.get(i).getChildCount(); k++) { AccessibilityNodeInfo c = out.get(i).getChild(k); if (c != null) out.add(c); } } return out;
  }
  // ---- the phone's own lock page ----
  /** Its number keys, by digit. Only complete when all ten are there. */
  private Map<Integer, AccessibilityNodeInfo> keypad(List<AccessibilityNodeInfo> l) {
    Map<Integer, AccessibilityNodeInfo> m = new HashMap<>(); int W = getResources().getDisplayMetrics().widthPixels;
    for (AccessibilityNodeInfo n : l) {
      if (!n.isVisibleToUser()) continue; String i = id(n).toLowerCase(Locale.ROOT), t = label(n).trim(); java.util.regex.Matcher x = java.util.regex.Pattern.compile("(?:.*_)?(?:key|num|number|digit|btn|button|pin|one|n)_?([0-9])").matcher(i); int d = x.matches() ? x.group(1).charAt(0) - '0' : t.matches("[0-9](?:[\\s,]+[A-Za-z+ ]{1,6})?") ? t.charAt(0) - '0' : -1; if (d < 0) continue;
      AccessibilityNodeInfo b = n; for (int up = 0; up < 3 && b != null && !b.isClickable(); up++) b = b.getParent(); if (b == null || !b.isClickable()) b = n; Rect q = new Rect(); b.getBoundsInScreen(q); if (q.isEmpty() || q.width() > W / 2) continue; AccessibilityNodeInfo old = m.get(d); if (old == null || !old.isClickable() && b.isClickable()) m.put(d, b);
    } return m;
  }
  private static AccessibilityNodeInfo enter(List<AccessibilityNodeInfo> l) { for (AccessibilityNodeInfo n : l) if (n.isVisibleToUser() && n.isEnabled() && n.isClickable() && (id(n).toLowerCase(Locale.ROOT).matches(".*(enter|confirm|ok|done)") || label(n).toLowerCase(Locale.ROOT).matches("enter|ok|okay|confirm|done"))) return n; return null; }
  /** How many characters the lock page shows as typed, -1 when it does not tell. */
  private static int filled(List<AccessibilityNodeInfo> l) { for (AccessibilityNodeInfo n : l) if (n.isPassword() || id(n).toLowerCase(Locale.ROOT).matches(".*(?:pin_?entry|password_?entry|passwd|pwd).*")) { CharSequence t = n.getText(); return t == null ? 0 : t.length(); } return -1; }
  private static final java.util.regex.Pattern WRONG = java.util.regex.Pattern.compile("(?is).*(?:(?:pin|password|passcode).{0,20}(?:wrong|incorrect|error|invalid)|(?:wrong|incorrect|invalid).{0,20}(?:pin|password|passcode)|attempts? (?:left|remaining)|try again (?:in|after) \\d).*");
  private void key(AccessibilityNodeInfo n, int way) { Rect b = new Rect(); n.getBoundsInScreen(b); if (way == 1 || !n.performAction(AccessibilityNodeInfo.ACTION_CLICK)) touch(b.centerX(), b.centerY(), b.centerX(), b.centerY(), 40, 1); }
  /** Types these digits on the phone's own lock page. 1: it is open. 0: the keys were not there or did not react. -1: the phone says that they are wrong. 2: pressed, and nothing happened. way: 0 presses the keys themselves, 1 touches where they are. Nothing about the digits is written down. */
  int dial(byte[] digits, int way) throws InterruptedException {
    android.app.KeyguardManager g = getSystemService(android.app.KeyguardManager.class);
    for (int go = 0; go < 32; go++) {
      if (!g.isKeyguardLocked()) return 1; List<AccessibilityNodeInfo> l = panel(); Map<Integer, AccessibilityNodeInfo> k = keypad(l); if (k.size() < 10) { if (go == 10) { android.util.DisplayMetrics d = getResources().getDisplayMetrics(); touch(d.widthPixels / 2f, d.heightPixels * .8f, d.widthPixels / 2f, d.heightPixels * .25f, 250, 1); } if (go == 9 || go == 20 || go == 31) JarvisService.note("number keys: " + k.size()); Thread.sleep(100); continue; }
      int before = filled(l); boolean counts = false;
      for (int i = 0; i < digits.length; i++) {
        if (!g.isKeyguardLocked()) return 1; AccessibilityNodeInfo n = k.get((int) digits[i]); key(n, way); Thread.sleep(way == 1 ? 90 : 60); if (i > 0 || before < 0) continue;
        for (int go2 = 0; go2 < 2 && !counts; go2++) { for (int t = 0; t < 7 && !counts; t++) { counts = filled(panel()) > before; if (!counts) Thread.sleep(40); } if (!counts && go2 == 0) { way = 1 - way; key(n, way); } } // the page shows a dot for each digit: did the first one arrive?
        if (!counts) { JarvisService.note("the number keys do not react"); return g.isKeyguardLocked() ? 0 : 1; }
      }
      Thread.sleep(180); if (g.isKeyguardLocked()) { AccessibilityNodeInfo e = enter(panel()); if (e != null) key(e, way); }
      for (int t = 0; t < 14 && g.isKeyguardLocked(); t++) Thread.sleep(100); boolean open = !g.isKeyguardLocked(), wrong = false; if (!open) for (AccessibilityNodeInfo n : panel()) wrong |= n.isVisibleToUser() && WRONG.matcher(label(n)).matches();
      JarvisService.note("number keys " + (way == 0 ? "pressed" : "touched") + (counts ? ", the page counted them" : ", the page does not count") + ": " + (open ? "open" : wrong ? "wrong" : "nothing happened")); return open ? 1 : wrong ? -1 : 2;
    } return 0;
  }
  /** Test aid: what the lock page is made of, without pressing anything. */
  String lockPage() { List<AccessibilityNodeInfo> l = panel(); StringBuilder b = new StringBuilder("number keys " + keypad(l).keySet() + ", enter " + (enter(l) != null) + ", counts " + (filled(l) >= 0)); for (AccessibilityNodeInfo n : l) if (n.isVisibleToUser() && (n.isClickable() || n.isPassword() || id(n).matches("(?i).*(?:pin|pwd|passw|entry|dot|message|error|title).*"))) b.append("; ").append(id(n)).append(' ').append(String.valueOf(n.getClassName()).replaceAll(".*\\.", "")).append(n.isClickable() ? " c" : "").append(n.isPassword() ? " p" : "").append(n.getText() == null ? "" : " t"); return b.length() > 1800 ? b.substring(0, 1800) : b.toString(); }

  private static String state(AccessibilityNodeInfo n) { CharSequence s = Build.VERSION.SDK_INT >= 30 ? n.getStateDescription() : null; return s == null ? "" : s.toString(); }
  /** Is this switch on? Null when it does not say so. */
  private static Boolean on(AccessibilityNodeInfo n) {
    for (AccessibilityNodeInfo x = n; x != null; x = x.getParent()) { if (x.isCheckable()) return x.isChecked(); if (x != n && x.isClickable()) break; } String s = (state(n) + " " + n.getContentDescription()).toLowerCase(Locale.ROOT); return s.matches(".*\\b(off|closed|disabled|disconnected|not connected|unselected)\\b.*") ? Boolean.FALSE : s.matches(".*\\b(on|opened|open|enabled|connected|selected)\\b.*") ? Boolean.TRUE : null;
  }
  /** Is the panel with the quick settings still over the app? */
  private boolean opened() { int H = getResources().getDisplayMetrics().heightPixels; for (AccessibilityWindowInfo w : getWindows()) { Rect b = new Rect(); w.getBoundsInScreen(b); if (w.getType() == AccessibilityWindowInfo.TYPE_SYSTEM && b.height() > H / 2) return true; } return false; }
  private void close() throws InterruptedException { if (Build.VERSION.SDK_INT >= 31) performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE); for (int go = 0; go < 3; go++) { for (int i = 0; i < 9; i++) { Thread.sleep(100); if (!opened()) return; } if (go < 2) performGlobalAction(GLOBAL_ACTION_BACK); } JarvisService.note("the panel is still open"); }
  /** What a switch is called: its text, its description or the small text beside it. */
  private static String called(AccessibilityNodeInfo n) {
    StringBuilder b = new StringBuilder(); for (CharSequence s : new CharSequence[]{n.getContentDescription(), n.getText(), n.getTooltipText()}) if (s != null && s.length() > 0 && s.length() < 60) b.append(s.toString().toLowerCase(Locale.ROOT)).append('\n'); AccessibilityNodeInfo l = n.getLabeledBy(); if (l != null) b.append(label(l).toLowerCase(Locale.ROOT)).append('\n'); return b.toString();
  }
  /** Switches something in the quick settings. Null when it is not there, "was" when it was already like that. */
  String tile(String re, boolean on) throws InterruptedException {
    performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS); try { for (int go = 0; go < 9; go++) { Thread.sleep(go == 0 ? 500 : 250);
      for (AccessibilityNodeInfo n : panel()) { String l = null; for (String x : called(n).split("[\n,.]")) if (!x.trim().isEmpty() && x.trim().matches(re)) l = x.trim(); if (l == null) continue; AccessibilityNodeInfo b = n; while (b != null && !b.isClickable()) b = b.getParent(); if (b == null) continue; Boolean now = on(n); if (now == null) now = on(b); JarvisService.note("tile " + l + ", " + now); if (now != null && now == on) return "was"; return b.performAction(AccessibilityNodeInfo.ACTION_CLICK) ? "ok" : null; }
      } return null; } finally { Thread.sleep(250); close(); }
  }
  /** Whether this switch in the quick settings is on. It is only looked at. */
  Boolean look(String re) throws InterruptedException {
    if (re == null) return null; performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS); try { for (int go = 0; go < 9; go++) { Thread.sleep(go == 0 ? 500 : 250); for (AccessibilityNodeInfo n : panel()) { boolean hit = false; for (String x : called(n).split("[\n,.]")) hit |= !x.trim().isEmpty() && x.trim().matches(re); if (!hit) continue; AccessibilityNodeInfo b = n; while (b != null && !b.isClickable()) b = b.getParent(); if (b == null) continue; Boolean now = on(n); if (now == null) now = on(b); if (now != null) return now; } } return null; } finally { Thread.sleep(200); close(); }
  }
  /** Moves the brightness slider in the quick settings. This phone's slider stands upright and only follows a finger. */
  boolean bright(String to) throws InterruptedException {
    performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS); try { for (int go = 0; go < 9; go++) { Thread.sleep(go == 0 ? 500 : 250); for (AccessibilityNodeInfo n : panel()) {
      AccessibilityNodeInfo.RangeInfo r = n.getRangeInfo(); if (!(id(n) + " " + called(n)).toLowerCase(Locale.ROOT).contains("bright") || r == null && !String.valueOf(n.getClassName()).endsWith("SeekBar")) continue;
      int now = percent(n), want = Math.max(0, Math.min(100, to.equals("up") ? now + 20 : to.equals("down") ? now - 20 : Integer.parseInt(to))); JarvisService.note("brightness " + now + " to " + want); if (r != null) return slide(n, want); Rect q = new Rect(); n.getBoundsInScreen(q); if (q.isEmpty()) continue;
      for (int t = 0; t < 4 && Math.abs(now - want) > 4; t++) { boolean tall = q.height() > q.width(); float a = Math.max(.03f, Math.min(.97f, now / 100f)), b = Math.max(.01f, Math.min(.99f, want / 100f)); if (tall) touch(q.centerX(), q.bottom - q.height() * a, q.centerX(), q.bottom - q.height() * b, 320, 1); else touch(q.left + q.width() * a, q.centerY(), q.left + q.width() * b, q.centerY(), 320, 1); Thread.sleep(300); n.refresh(); int is = percent(n); JarvisService.note("brightness is " + is); if (is == now) break; now = is; } return true; } } return false; } finally { Thread.sleep(200); close(); }
  }
  private static int percent(AccessibilityNodeInfo n) { AccessibilityNodeInfo.RangeInfo r = n.getRangeInfo(); if (r != null) return Math.round((r.getCurrent() - r.getMin()) * 100 / Math.max(1, r.getMax() - r.getMin())); java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d{1,3}) ?%").matcher(state(n) + " " + called(n)); return m.find() ? Integer.parseInt(m.group(1)) : 50; }
  /** The button that turns the camera around. */
  AccessibilityNodeInfo turn() { for (AccessibilityNodeInfo n : all()) if (n.isVisibleToUser() && n.isClickable() && (id(n).toLowerCase(Locale.ROOT).matches(".*(camera_?switch|switch_?camera|camera_?flip|flip_?camera|camera_?toggle).*") || label(n).toLowerCase(Locale.ROOT).matches("(switch|flip|turn|change) (the )?camera.*|switch to (the )?(front|rear|back).*"))) return n; return null; }
  /** The big button of the camera. */
  AccessibilityNodeInfo shutter() { for (AccessibilityNodeInfo n : all()) if (n.isVisibleToUser() && n.isEnabled() && ((id(n).toLowerCase(Locale.ROOT).matches(".*shutter.*") && n.isClickable()) || label(n).toLowerCase(Locale.ROOT).matches("shutter( button)?|take (a )?(photo|picture)|capture|(start )?record(ing)?( video)?|photo shutter.*"))) return n; return null; }
  /** Test aid: the parts of the phone's own windows, or of the app in front, below something with this id. Only used for the quick settings and the camera, never where private things are. */
  void tree(boolean quick, String id, String not) throws InterruptedException {
    if (quick) { performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS); Thread.sleep(1800); } int k = 0; List<AccessibilityNodeInfo> l = quick ? panel() : all();
    for (AccessibilityNodeInfo n : l) { boolean in = false, out = false; int deep = 0; for (AccessibilityNodeInfo p = n; p != null; p = p.getParent()) { in |= id(p).matches(id); out |= id(p).matches(not); deep++; } if (!in || out) continue; k++; String x = label(n); if (x.isEmpty() && state(n).isEmpty() && !n.isClickable() && !n.isCheckable() && n.getRangeInfo() == null) continue; Rect b = new Rect(); n.getBoundsInScreen(b);
      x += " [" + called(n).replace('\n', '/') + "]"; JarvisService.note("tree|" + deep + "|" + String.valueOf(n.getClassName()).replaceAll(".*\\.", "") + "|" + id(n) + "|" + (x.length() > 260 ? x.substring(0, 260) : x).replace('\n', ' ') + "|" + state(n) + (n.isCheckable() ? "|checked " + n.isChecked() : "") + (n.isClickable() ? "|click" : "") + (n.getRangeInfo() != null ? "|slider" : "") + (n.isVisibleToUser() ? "" : "|hidden") + "|" + b.centerX() + "," + b.centerY()); } JarvisService.note("tree had " + k + " of " + l.size()); if (quick) close();
  }
  AccessibilityNodeInfo sendButton() { int H = getResources().getDisplayMetrics().heightPixels; for (AccessibilityNodeInfo n : all()) { Rect b = new Rect(); n.getBoundsInScreen(b); if (n.isVisibleToUser() && n.isEnabled() && n.isClickable() && b.centerY() > H * .4 && (label(n) + " " + id(n).replace('_', ' ')).toLowerCase(Locale.ROOT).matches(".*\\bsend\\b.*") && !label(n).toLowerCase(Locale.ROOT).matches(".*(money|payment|location).*")) return n; } return null; }
  /** A small picture of the screen for Claude, for things that have no name. Never in payment or banking apps, in chats, mail and messages, or next to a password box. Codes and card numbers are painted over. */
  byte[] picture() {
    AccessibilityNodeInfo r = root(); if (r == null || chat()) return null; List<Rect> hide = new ArrayList<>(); int H = getResources().getDisplayMetrics().heightPixels;
    for (AccessibilityWindowInfo w : getWindows()) { Rect b = new Rect(); w.getBoundsInScreen(b); AccessibilityNodeInfo x = w.getRoot(); String p = x == null || x.getPackageName() == null ? "" : x.getPackageName().toString(); // a second app in split screen counts too, and messages that pop up are painted over
      if (w.getType() == AccessibilityWindowInfo.TYPE_APPLICATION && !p.isEmpty() && (p.matches(PRIVATE) || Commands.MONEY.matcher(Apps.describe(this, p)).find())) return null; if (w.getType() == AccessibilityWindowInfo.TYPE_SYSTEM && b.top < H / 4 && b.height() < H / 2) hide.add(b); }
    for (AccessibilityNodeInfo n : all()) if (n.isVisibleToUser()) { if (n.isPassword()) return null; if (tidy(label(n)).contains("hidden]")) { Rect b = new Rect(); n.getBoundsInScreen(b); hide.add(b); } }
    CountDownLatch done = new CountDownLatch(1); byte[][] out = new byte[1][]; try {
      takeScreenshot(Display.DEFAULT_DISPLAY, eyes, new TakeScreenshotCallback() {
        @Override public void onSuccess(ScreenshotResult s) { try (HardwareBuffer h = s.getHardwareBuffer()) {
          Bitmap hard = Bitmap.wrapHardwareBuffer(h, s.getColorSpace()), soft = hard.copy(Bitmap.Config.ARGB_8888, true); Canvas c = new Canvas(soft); Paint p = new Paint(); for (Rect b : hide) c.drawRect(b, p); int w = 560; Bitmap small = Bitmap.createScaledBitmap(soft, w, soft.getHeight() * w / soft.getWidth(), true);
          java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream(); small.compress(Bitmap.CompressFormat.JPEG, 62, o); out[0] = o.toByteArray(); hard.recycle(); soft.recycle(); small.recycle(); } catch (RuntimeException e) { /* no picture then */ } finally { done.countDown(); } }
        @Override public void onFailure(int e) { JarvisService.note("picture error " + e); done.countDown(); } }); done.await(3, TimeUnit.SECONDS);
    } catch (InterruptedException e) { Thread.currentThread().interrupt(); } catch (RuntimeException e) { JarvisService.note("picture " + e); } return front().equals(String.valueOf(r.getPackageName())) ? out[0] : null;
  }
  boolean keyboard() { for (AccessibilityWindowInfo w : getWindows()) if (w.getType() == AccessibilityWindowInfo.TYPE_INPUT_METHOD) return true; return false; }
  /** ViTune's small player has pictures without names. Play is the second from the right. */
  boolean playButton() { List<Item> l = new ArrayList<>(), p = new ArrayList<>(); list(l); int H = getResources().getDisplayMetrics().heightPixels; for (Item i : l) if (i.name.equals(NAMELESS) && i.box.centerY() > H * .8 && i.box.width() < dp(70)) p.add(i); p.sort((a, b) -> a.box.left - b.box.left); return p.size() > 1 && click(p.get(p.size() - 2).n); }
  /** True when the cursor is in a search box. In a chat this keeps a search from becoming a message. */
  boolean searching() { AccessibilityNodeInfo r = root(), f = r == null ? null : r.findFocus(AccessibilityNodeInfo.FOCUS_INPUT); return f != null && f.isEditable() && !f.isPassword() && (!chat() || (id(f) + " " + f.getHintText() + " " + label(f)).toLowerCase(Locale.ROOT).contains("search")); }
  /** The search, go or send key of the keyboard. */
  boolean enter() {
    AccessibilityNodeInfo r = root(), f = r == null ? null : r.findFocus(AccessibilityNodeInfo.FOCUS_INPUT); if (f == null || f.isPassword()) return false;
    if (Build.VERSION.SDK_INT >= 33 && getInputMethod() != null && getInputMethod().getCurrentInputStarted()) { InputMethod.AccessibilityInputConnection c = getInputMethod().getCurrentInputConnection(); EditorInfo e = getInputMethod().getCurrentInputEditorInfo(); int a = e == null ? 0 : e.imeOptions & EditorInfo.IME_MASK_ACTION;
      if (c != null) { if (a > EditorInfo.IME_ACTION_NONE) c.performEditorAction(a); else { c.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER)); c.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER)); } return true; } }
    return f.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.getId());
  }
  private static final String PRIVATE = ".*(whatsapp|telegram|instagram|discord|snapchat|messaging|facebook|orca|signal|twitter|linkedin|gm|mail).*";
  boolean chat() { AccessibilityNodeInfo r = root(); return r == null || r.getPackageName().toString().matches(PRIVATE); }

  private AccessibilityNodeInfo top() {
    AccessibilityNodeInfo r = getRootInActiveWindow(); if (r != null && r.getPackageName() != null) return r;
    for (AccessibilityWindowInfo w : getWindows()) { AccessibilityNodeInfo x = w.getType() == AccessibilityWindowInfo.TYPE_APPLICATION ? w.getRoot() : null; if (x != null && x.getPackageName() != null) return x; } return null;
  }
  /** The app you are in, or nothing. */
  String front() { AccessibilityNodeInfo r = top(); return r == null ? "" : r.getPackageName().toString(); }
  /** The current screen, or null if it is a payment or banking app. */
  AccessibilityNodeInfo root() { AccessibilityNodeInfo r = top(); return r == null || Commands.MONEY.matcher(Apps.describe(this, r.getPackageName().toString())).find() ? null : r; }
  List<AccessibilityNodeInfo> all() {
    List<AccessibilityNodeInfo> out = new ArrayList<>();
    AccessibilityNodeInfo r = root();
    if (r != null) out.add(r);
    for (int i = 0; i < out.size() && i < 3000; i++)
      for (int k = 0; k < out.get(i).getChildCount(); k++) { AccessibilityNodeInfo c = out.get(i).getChild(k); if (c != null) out.add(c); }
    return out;
  }
  static String label(AccessibilityNodeInfo n) {
    CharSequence t = n.getText() != null && n.getText().length() > 0 ? n.getText() : n.getContentDescription();
    return t == null || n.isPassword() ? "" : t.toString();
  }
  AccessibilityNodeInfo byId(String id) {
    AccessibilityNodeInfo r = root();
    if (r == null) return null;
    for (AccessibilityNodeInfo n : r.findAccessibilityNodeInfosByViewId(id)) if (n.isVisibleToUser()) return n;
    return null;
  }
  AccessibilityNodeInfo byLabel(String want) {
    Map<String, AccessibilityNodeInfo> m = new LinkedHashMap<>();
    for (AccessibilityNodeInfo n : all()) if (n.isVisibleToUser() && !label(n).isEmpty() && label(n).length() < 60) m.putIfAbsent(label(n), n);
    String b = Commands.best(want, m.keySet(), 0.75);
    return b == null ? null : m.get(b);
  }
  boolean click(AccessibilityNodeInfo n) {
    if (n == null) return false; Rect b = new Rect(), o = new Rect(); n.getBoundsInScreen(b); boolean edit = n.isEditable(); int all = getResources().getDisplayMetrics().widthPixels * getResources().getDisplayMetrics().heightPixels;
    for (AccessibilityNodeInfo x = n; x != null; x = x.getParent()) if (x.isClickable() || edit) { x.getBoundsInScreen(o); if (x != n && o.width() * o.height() > all / 2) break; if (edit) x.performAction(AccessibilityNodeInfo.ACTION_FOCUS); if (x.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true; break; }
    return press(b, 60, 1);
  }
  /** A real touch, for apps that ignore the polite way. Also used for long and double presses. */
  boolean press(Rect b, int ms, int times) { return !b.isEmpty() && root() != null && touch(b.centerX(), b.centerY(), b.centerX(), b.centerY(), ms, times); }
  boolean hold(AccessibilityNodeInfo n, Rect b) { for (AccessibilityNodeInfo x = n; x != null; x = x.getParent()) if (x.isLongClickable()) { if (x.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK)) return true; break; } return press(b, 750, 1); }
  boolean touch(float x, float y, float x2, float y2, int ms, int times) {
    int[] at = new int[2]; boolean under = false; Orb o = orb; if (o != null) { o.getLocationOnScreen(at); under = o.getVisibility() == View.VISIBLE && x >= at[0] && x <= at[0] + o.getWidth() && y >= at[1] && y <= at[1] + o.getHeight(); }
    CountDownLatch done = new CountDownLatch(1); boolean[] ok = {false}; GestureDescription.Builder g = new GestureDescription.Builder(); for (int i = 0; i < times; i++) { Path p = new Path(); p.moveTo(x, y); if (x != x2 || y != y2) p.lineTo(x2, y2); g.addStroke(new GestureDescription.StrokeDescription(p, i * (ms + 90L), ms)); }
    try {
      if (under) { aside = true; ui.post(() -> o.setVisibility(View.GONE)); Thread.sleep(140); } // the floating button must not catch the touch
      if (!dispatchGesture(g.build(), new GestureResultCallback() { @Override public void onCompleted(GestureDescription d) { ok[0] = true; done.countDown(); } @Override public void onCancelled(GestureDescription d) { done.countDown(); } }, ui)) return false; done.await(ms * times + 1500L, TimeUnit.MILLISECONDS); return ok[0];
    } catch (InterruptedException e) { Thread.currentThread().interrupt(); return false; } finally { aside = false; }
  }
  /** Writes in the box you mean, else where the cursor is, else in the first box on the screen. Waits a moment for one to appear, for example after pressing a search picture. */
  boolean type(String text, AccessibilityNodeInfo box) throws InterruptedException {
    for (int i = 0; i < 12; i++) {
      AccessibilityNodeInfo r = root(), f = box != null && box.refresh() && box.isEditable() ? box : r == null ? null : r.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
      if (f == null || !f.isEditable()) { f = null; for (AccessibilityNodeInfo n : all()) if (n.isEditable() && n.isVisibleToUser() && !n.isPassword()) { f = n; break; } }
      if (f != null && f.isPassword()) return false;
      if (f != null) {
        if (!f.isFocused()) { f.performAction(AccessibilityNodeInfo.ACTION_FOCUS); f.performAction(AccessibilityNodeInfo.ACTION_CLICK); Thread.sleep(250); f.refresh(); }
        Bundle b = new Bundle(); b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text); if (f.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b)) return true;
        if (Build.VERSION.SDK_INT >= 33 && getInputMethod() != null && getInputMethod().getCurrentInputStarted() && getInputMethod().getCurrentInputConnection() != null) { getInputMethod().getCurrentInputConnection().commitText(text, 1, null); return true; }
      }
      box = null; Thread.sleep(200);
    }
    return false;
  }
  /** Presses the call button of the WhatsApp chat in front, after the spoken yes. Some versions first show a small menu, or ask once more. */
  boolean ringUp(boolean video) throws InterruptedException {
    boolean menu = false, rung = false; for (int go = 0; go < 24; go++) { Thread.sleep(300); if (!front().equals("com.whatsapp")) { if (rung) return true; continue; } AccessibilityNodeInfo exact = null, any = null, sure = null; for (AccessibilityNodeInfo n : all()) { if (!n.isVisibleToUser() || !n.isEnabled()) continue; String l = label(n).trim().toLowerCase(Locale.ROOT); if (l.matches(video ? "(?:start )?video call" : "(?:start )?(?:voice|audio) call")) exact = n; else if (l.matches("(?:start (?:a )?)?call|calls? menu|call options")) { if (String.valueOf(n.getClassName()).endsWith("Button") && !id(n).isEmpty() && id(n).contains("button1")) sure = n; else any = n; } }
      if (rung) { if (sure != null) { click(sure); return true; } if (exact == null) return true; if (go > 20) return true; continue; } if (exact != null) { rung = click(exact); go = Math.max(go, 15); } else if (any != null && !menu) menu = click(any); } return rung;
  }

  // ---- two apps at once ----
  private Rect divided() { for (AccessibilityWindowInfo w : getWindows()) if (w.getType() == AccessibilityWindowInfo.TYPE_SPLIT_SCREEN_DIVIDER) { Rect b = new Rect(); w.getBoundsInScreen(b); return b; } return null; }
  /** Splits the screen: the app in front goes to the top and the next one that opens comes below. vivo phones ignore Android's own command for it and want three fingers that swipe up. */
  boolean split() throws InterruptedException {
    if (divided() != null) return true; String app = front(); if (app.isEmpty() || app.matches(".*launcher.*|com\\.jarvis\\.phone")) return false; float w = getResources().getDisplayMetrics().widthPixels, h = getResources().getDisplayMetrics().heightPixels;
    if (!Build.MANUFACTURER.equalsIgnoreCase("vivo")) { performGlobalAction(GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN); for (int i = 0; i < 12; i++) { Thread.sleep(100); if (divided() != null || !front().equals(app)) return true; } }
    GestureDescription.Builder g = new GestureDescription.Builder(); for (int i = -1; i < 2; i++) { Path p = new Path(); p.moveTo(w * (.5f + .2f * i), h * .78f); p.lineTo(w * (.5f + .2f * i), h * .3f); g.addStroke(new GestureDescription.StrokeDescription(p, 0, 320)); } dispatchGesture(g.build(), null, ui); for (int i = 0; i < 25; i++) { Thread.sleep(100); if (divided() != null || front().contains("launcher")) return true; } JarvisService.note("no split, in front " + front()); return false;
  }
  /** Back to one app: the line in the middle is pulled down to the bottom, so the upper app stays. */
  boolean whole() throws InterruptedException { Rect b = divided(); if (b == null) return false; float h = getResources().getDisplayMetrics().heightPixels; touch(b.centerX(), b.centerY(), b.centerX(), h - 6, 450, 1); for (int i = 0; i < 12; i++) { Thread.sleep(100); if (divided() == null) return true; } return false; }
  /** What the map says about the way: minutes, the road, and how far when it shows that. Null when nothing came. */
  Object[] way() throws InterruptedException {
    int min = 0; String far = null, road = null; for (int go = 0, seen = 0; go < 28 && seen < 3; go++) { Thread.sleep(300); if (!front().contains("maps")) continue; if (min > 0) seen++; for (AccessibilityNodeInfo n : all()) { if (!n.isVisibleToUser()) continue; for (CharSequence c : new CharSequence[]{n.getContentDescription(), n.getText()}) { if (c == null || c.length() > 200) continue; String x = c.toString().replace('\u00a0', ' ').replace('\u202f', ' '); boolean best = x.startsWith("Selected route");
      java.util.regex.Matcher t = java.util.regex.Pattern.compile("(?i)\\b(?:(\\d+) ?(?:days?|d)\\b,? ?)?(?:(\\d+) ?(?:hours?|hrs?|h)\\b ?)?(?:(\\d+) ?(?:minutes?|mins?)\\b)?").matcher(x), k = java.util.regex.Pattern.compile("(?i)\\b([\\d,.]+ ?(?:km|m))\\b").matcher(x), v = java.util.regex.Pattern.compile(" via (.+?)(?:, (?:has|with|avoids|toll).*|$)").matcher(x);
      while (t.find()) { int one = num(t.group(1)) * 1440 + num(t.group(2)) * 60 + num(t.group(3)); if (one > 0 && (min == 0 || best)) { min = one; if (best && v.find()) { road = v.group(1); seen = 3; } break; } } if (far == null && k.find()) far = k.group(1).trim(); } } } JarvisService.note("the map: " + (min > 0 ? "a time" : "no time") + ", " + (road != null ? "a road" : "no road") + ", " + (far != null ? "a distance" : "no distance")); return min == 0 ? null : new Object[]{min, road, far};
  }
  private static int num(String s) { return s == null ? 0 : Integer.parseInt(s); }

  // ---- working in a text ----
  /** The text box with the cursor, else the only one on the screen. */
  private AccessibilityNodeInfo box() { AccessibilityNodeInfo r = root(), f = r == null ? null : r.findFocus(AccessibilityNodeInfo.FOCUS_INPUT), one = null; if (f != null && f.isEditable()) return f.isPassword() ? null : f; for (AccessibilityNodeInfo n : all()) if (n.isEditable() && n.isVisibleToUser() && !n.isPassword()) { if (one != null) return null; one = n; } return one; }
  private static String written(AccessibilityNodeInfo n) { return n.getText() == null || n.isShowingHintText() ? "" : n.getText().toString(); }
  private String wiped = ""; // for "undo"
  private boolean write(AccessibilityNodeInfo f, String x) { wiped = written(f); Bundle b = new Bundle(); b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, x); if (!f.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b)) return false; f.refresh(); mark(f, x.length(), x.length()); return true; }
  private boolean mark(AccessibilityNodeInfo f, int from, int to) { Bundle b = new Bundle(); b.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, from); b.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, to); return f.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, b); }
  /** Changes the text you are writing: clear, word, undo, all, copy, cut, paste or hide (the keyboard). False when there is no text box. */
  boolean edit(String what) throws InterruptedException {
    if (what.equals("hide")) { if (keyboard()) performGlobalAction(GLOBAL_ACTION_BACK); return true; } AccessibilityNodeInfo f = box(); if (f == null) return false; if (!f.isFocused()) { f.performAction(AccessibilityNodeInfo.ACTION_FOCUS); Thread.sleep(200); f.refresh(); } String t = written(f);
    switch (what) {
      case "clear": return write(f, ""); case "word": return write(f, t.replaceFirst("\\s*\\S+\\s*$", "")); case "undo": return write(f, wiped); case "all": return mark(f, 0, t.length()); case "paste": wiped = t; return f.performAction(AccessibilityNodeInfo.ACTION_PASTE);
      case "copy": case "cut": { int a = f.getTextSelectionStart(), b = f.getTextSelectionEnd(); boolean part = a >= 0 && b > a && b <= t.length(); if (t.isEmpty()) return false; getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("", part ? t.substring(a, b) : t)); return what.equals("copy") || write(f, part ? t.substring(0, a) + t.substring(b) : ""); }
    } return false;
  }

  // ---- reading aloud ----
  /** What is worth reading aloud on this screen, from top to bottom: the sentences of an article, or on other screens the words that are there. Codes and card numbers stay hidden. */
  List<String> page(Collection<String> before) {
    List<String> all = new ArrayList<>(), good = new ArrayList<>(); AccessibilityNodeInfo r = root(); if (r == null) return all; read(r, all, new int[]{4000}, 0); int long_ = 0; for (String x : all) if (x.length() >= 60) long_ += x.length(); boolean article = long_ >= 150; int sum = 0;
    for (int i = 0; i < all.size() && sum < 1800; i++) { String x = all.get(i); if (before.contains(x) || x.contains("hidden]") && x.length() < 30) continue; boolean title = article && x.length() > 14 && x.length() < 60 && x.indexOf(' ') > 0 && i + 1 < all.size() && all.get(i + 1).length() >= 60; if (article ? x.length() >= 60 || title : x.length() > 2 && good.size() < 14) { good.add(x); sum += x.length(); } } return good;
  }
  private void read(AccessibilityNodeInfo n, List<String> out, int[] left, int depth) {
    if (n == null || left[0]-- <= 0 || depth > 70 || !n.isVisibleToUser() || n.isPassword() || n.isEditable()) return; int was = out.size(); for (int i = 0; i < n.getChildCount(); i++) read(n.getChild(i), out, left, depth + 1);
    if (out.size() == was || n.getText() != null && n.getText().length() > 0) { String x = mask(label(n)).trim(); if (x.length() > 1 && !out.contains(x)) { for (int i = was; i < out.size(); ) if (x.contains(out.get(i))) out.remove(i); else i++; out.add(was > out.size() ? out.size() : was, x); } }
  }
  /** The first visible thing with a name like this. */
  AccessibilityNodeInfo named(String re) { for (AccessibilityNodeInfo n : all()) if (n.isVisibleToUser() && n.isEnabled()) for (CharSequence x : new CharSequence[]{n.getContentDescription(), n.getText()}) if (x != null && x.length() < 90 && x.toString().trim().matches(re)) return n; return null; }
  /** Presses "Skip ad" as soon as it can be pressed. */
  boolean skip() throws InterruptedException {
    for (int i = 0; i < 22; i++) { AccessibilityNodeInfo n = named("(?i)skip(?: ads?| video| intro| recap)?(?: [>›»])?"); if (n == null) n = byId("com.google.android.youtube:id/skip_ad_button"); if (n == null) n = byId("com.google.android.youtube:id/modern_skip_ad_button"); if (n != null && click(n)) return true; if (i == 3 && named("(?i)(?:sponsored|ad|advertisement|visit advertiser|video will play after ad)(?:\\W.*)?|(?i).*ad (?:·|•|-|\\d).*") == null) return false; Thread.sleep(300); } return false;
  }
  /** Where the video is on the screen. */
  private Rect player() { Rect b = new Rect(); int w = getResources().getDisplayMetrics().widthPixels, h = getResources().getDisplayMetrics().heightPixels; for (String id : new String[]{"com.google.android.youtube:id/player_view", "com.google.android.youtube:id/watch_player", "com.google.android.youtube:id/player_fragment_container"}) { AccessibilityNodeInfo n = byId(id); if (n != null) { n.getBoundsInScreen(b); if (b.width() > w / 2 && b.height() > 200) return b; } } if (w > h) return new Rect(0, 0, w, h); return new Rect(0, (int) (h * .05), w, (int) (h * .05 + w * 9 / 16.0)); }
  /** Does the video fill the whole screen? */
  private boolean filled() {
    AccessibilityNodeInfo r = root(); if (r == null) return false; Rect all = new Rect(), b = new Rect(); r.getBoundsInScreen(all); for (String id : new String[]{"player_view", "watch_player", "player_fragment_container"}) { AccessibilityNodeInfo n = byId("com.google.android.youtube:id/" + id); if (n != null) { n.getBoundsInScreen(b); if (b.width() >= all.width() * .9 && b.height() >= all.height() * .85) return true; } }
    return !front().equals("com.google.android.youtube") && all.width() > all.height();
  }
  /** Full screen on or off. Players hide the button until you touch the video. Back leaves the full screen, "minimize" would hide the video. */
  boolean wide(boolean on) throws InterruptedException {
    if (filled() == on) return true; if (!on) { if (!performGlobalAction(GLOBAL_ACTION_BACK)) return false; for (int i = 0; i < 10 && filled(); i++) Thread.sleep(130); return !filled(); }
    String re = "(?i)(?:enter |go )?full[ -]?screen(?: mode)?|expand(?: video)?|maximi[sz]e"; AccessibilityNodeInfo n = named(re); if (n == null) { Rect p = player(); touch(p.centerX(), p.top + p.height() * .3f, p.centerX(), p.top + p.height() * .3f, 50, 1); for (int i = 0; i < 6 && n == null; i++) { Thread.sleep(130); n = named(re); } }
    return n != null && click(n);
  }
  /** Double taps the right or left side of the video: ten seconds for every tap after the first. */
  boolean seek(int by) { String app = front(); if (!app.matches("com\\.google\\.android\\.youtube|com\\.instagram.*|.*(?:hotstar|netflix|primevideo|videoplayer|vlc|mxtech|video).*")) return false; Rect p = player(); float x = p.left + p.width() * (by > 0 ? .84f : .16f), y = p.top + p.height() * .5f; int n = Math.max(1, Math.min(9, Math.round(Math.abs(by) / 10f))); return touch(x, y, x, y, 40, n + 1); }
  /** Two fingers that move apart or together. */
  boolean pinch(boolean in) {
    if (root() == null) return false; float w = getResources().getDisplayMetrics().widthPixels, h = getResources().getDisplayMetrics().heightPixels, x = w / 2, y = h / 2, near = w * .09f, wide = w * .34f; CountDownLatch done = new CountDownLatch(1); boolean[] ok = {false}; GestureDescription.Builder g = new GestureDescription.Builder();
    for (int side = -1; side < 2; side += 2) { Path p = new Path(); float a = in ? near : wide, b = in ? wide : near; p.moveTo(x + side * a, y + side * a * .5f); p.lineTo(x + side * b, y + side * b * .5f); g.addStroke(new GestureDescription.StrokeDescription(p, 0, 320)); }
    try { if (!dispatchGesture(g.build(), new GestureResultCallback() { @Override public void onCompleted(GestureDescription d) { ok[0] = true; done.countDown(); } @Override public void onCancelled(GestureDescription d) { done.countDown(); } }, ui)) return false; done.await(1800, TimeUnit.MILLISECONDS); return ok[0]; } catch (InterruptedException e) { Thread.currentThread().interrupt(); return false; }
  }
  /** Closes the small window in which a video goes on after you left its app. False when there is none. */
  boolean small() {
    for (AccessibilityWindowInfo w : getWindows()) if (w.isInPictureInPictureMode()) { AccessibilityNodeInfo r = w.getRoot(); if (r != null && r.performAction(AccessibilityNodeInfo.ACTION_DISMISS)) return true; Rect b = new Rect(); w.getBoundsInScreen(b); int W = getResources().getDisplayMetrics().widthPixels, H = getResources().getDisplayMetrics().heightPixels; return touch(b.centerX(), b.centerY(), W / 2f, H * .97f, 420, 1); } return false;
  }
  /** What Maps shows while it leads you: {time left, distance and arrival}. With stop it ends the navigation. Null when none is running. */
  String[] way(boolean stop) throws InterruptedException {
    for (int i = 0; i < 12; i++) { AccessibilityNodeInfo end = null; String t = "", d = ""; for (AccessibilityNodeInfo n : all()) { String x = label(n).replaceAll("[\\u00A0\\u2007\\u2009\\u202F\\s]+", " ").trim(); if (n.isVisibleToUser() && x.toLowerCase(Locale.ROOT).matches("(close|exit|end|stop) navigation")) end = n; if (id(n).endsWith("navigation_time_remaining_label")) t = String.valueOf(n.getText()).replaceAll("[\\u00A0\\u2007\\u2009\\u202F\\s]+", " ").trim(); else if (d.isEmpty() && x.matches("[\\d.,]+ ?(km|m|mi)\\b.*\\d.*")) d = x; }
      if (end != null) { if (stop && !click(end)) return null; return new String[]{t, d}; } Thread.sleep(200); } return null;
  }
  /** Waits for YouTube's results for these words. A video that was open before can hide them: back shows them. */
  void results(String q) throws InterruptedException {
    String want = q.toLowerCase(Locale.ROOT); for (int go = 0; go < 2; go++) { for (int i = 0; i < (go == 0 ? 10 : 14); i++) { AccessibilityNodeInfo n = byId("com.google.android.youtube:id/search_query"); if (n != null && n.isVisibleToUser() && Commands.like(label(n).toLowerCase(Locale.ROOT), want) > .8) return; Thread.sleep(160); }
      if (go == 0) { AccessibilityNodeInfo p = byId("com.google.android.youtube:id/watch_player"); Rect b = new Rect(); if (p != null) p.getBoundsInScreen(b); if (b.width() < getResources().getDisplayMetrics().widthPixels * .8) return; performGlobalAction(GLOBAL_ACTION_BACK); } }
  }
  /** Presses a video in a list, counted from the top (-1: the last one), and returns its name. Waits until the list is there. */
  String video(int which, long wait) throws InterruptedException {
    long end = SystemClock.uptimeMillis() + wait; String was = ""; do {
      List<AccessibilityNodeInfo> l = new ArrayList<>(); List<Rect> at = new ArrayList<>(); if (front().equals("com.google.android.youtube")) for (AccessibilityNodeInfo n : all()) { if (!n.isVisibleToUser() || n.getContentDescription() == null) continue; String x = n.getContentDescription().toString(); if (!x.matches("(?is).+ - play (?:video|short)") || x.matches("(?is).*\\b(?:sponsored|ad)\\b ?[·•-].*")) continue; Rect b = new Rect(); n.getBoundsInScreen(b); if (b.height() < 90) continue; int k = 0; while (k < at.size() && at.get(k).top <= b.top) k++; at.add(k, b); l.add(k, n); }
      int k = which < 0 ? l.size() - 1 : which - 1; if (k >= 0 && k < l.size()) { String x = l.get(k).getContentDescription().toString(); if (x.equals(was) && click(l.get(k))) return x.replaceFirst("(?s) - .*", "").trim(); was = x; } Thread.sleep(220);
    } while (SystemClock.uptimeMillis() < end); return null;
  }
  /** All the way up or down. */
  private boolean far(boolean up) {
    int w = getResources().getDisplayMetrics().widthPixels, h = getResources().getDisplayMetrics().heightPixels; AccessibilityNodeInfo best = null; long most = 0; for (AccessibilityNodeInfo n : all()) if (n.isVisibleToUser() && n.isScrollable()) { Rect b = new Rect(); n.getBoundsInScreen(b); long a = (long) b.width() * b.height(); if (b.height() > h / 4 && a > most) { most = a; best = n; } }
    AccessibilityNodeInfo.AccessibilityAction act = up ? AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD : AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD; if (best != null && best.getActionList().contains(act)) { int go = 0; try { for (int miss = 0; go < 60 && miss < 2; go++) { if (best.performAction(act.getId())) { miss = 0; Thread.sleep(90); } else { miss++; Thread.sleep(160); } best.refresh(); } } catch (InterruptedException e) { Thread.currentThread().interrupt(); } if (go > 2) return true; }
    for (int i = 0; i < 7; i++) if (!touch(w / 2f, h * (up ? .30f : .74f), w / 2f, h * (up ? .80f : .24f), 90, 1)) return i > 0; return true;
  }
  /** Shows what lies further down, up, left or right. */
  boolean scroll(String to) {
    if (root() == null) return false; int w = getResources().getDisplayMetrics().widthPixels, h = getResources().getDisplayMetrics().heightPixels;
    switch (to) { case "top": return far(true); case "bottom": return far(false); case "up": return touch(w / 2f, h * .30f, w / 2f, h * .74f, 260, 1); case "left": return touch(w * .15f, h / 2f, w * .85f, h / 2f, 240, 1); case "right": return touch(w * .85f, h / 2f, w * .15f, h / 2f, 240, 1); default: return touch(w / 2f, h * .74f, w / 2f, h * .30f, 260, 1); }
  }
}
