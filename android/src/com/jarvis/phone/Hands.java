package com.jarvis.phone;
import android.accessibilityservice.*;
import android.content.Intent;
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
  @Override public void onAccessibilityEvent(AccessibilityEvent e) { if (e.getPackageName() == null || getPackageName().contentEquals(e.getPackageName())) return; changed = SystemClock.uptimeMillis(); study(); }
  private final ExecutorService eyes = Executors.newSingleThreadExecutor(); private volatile boolean looking; private volatile long looked; volatile List<String> onScreen = Collections.emptyList();
  /** Learns the words on the screen while you talk, so that names of songs, people and buttons are heard correctly. */
  void study() {
    if (looking || !JarvisService.awake || SystemClock.uptimeMillis() - looked < 1500) return; looking = true;
    try { eyes.submit(() -> { try { Thread.sleep(200); List<String> l = new ArrayList<>(); for (AccessibilityNodeInfo n : all()) { String s = n.isVisibleToUser() ? tidy(label(n)) : ""; if (s.length() > 2 && s.length() < 45 && !s.contains("hidden]") && !l.contains(s)) l.add(s); if (l.size() >= 70) break; } onScreen = l; } catch (InterruptedException | RuntimeException x) { /* only a help for hearing */ } finally { looked = SystemClock.uptimeMillis(); looking = false; } }); } catch (RejectedExecutionException x) { looking = false; }
  }
  @Override public void onInterrupt() {}
  @Override public void onDestroy() { me = null; eyes.shutdownNow(); ui.removeCallbacksAndMessages(null); if (strip != null) try { getSystemService(WindowManager.class).removeView(strip); } catch (IllegalArgumentException e) { /* already gone */ } super.onDestroy(); }

  private final Handler ui = new Handler(Looper.getMainLooper()); private LinearLayout strip; private Orb orb; private TextView words; private volatile long changed;
  private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }
  /** A small floating button on every screen: shows what Nikhil hears and does. Tap it to talk or to stop. Hold and move it up or down. */
  private void bubble() {
    WindowManager w = getSystemService(WindowManager.class); strip = new LinearLayout(this); strip.setGravity(Gravity.CENTER_VERTICAL); words = new TextView(this); words.setTextColor(0xFFEAF0FA); words.setTextSize(15); words.setMaxLines(4); words.setEllipsize(TextUtils.TruncateAt.START); words.setMaxWidth(dp(250)); words.setPadding(dp(14), dp(8), dp(14), dp(8));
    GradientDrawable g = new GradientDrawable(); g.setColor(0xF2140B2C); g.setStroke(dp(1), 0x66B79BFF); g.setCornerRadius(dp(18)); words.setBackground(g); words.setVisibility(View.GONE); strip.addView(words); orb = new Orb(this); orb.setContentDescription("Nikhil: tap to talk or stop"); strip.addView(orb, new LinearLayout.LayoutParams(dp(64), dp(64)));
    WindowManager.LayoutParams p = new WindowManager.LayoutParams(-2, -2, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT); p.gravity = Gravity.END | Gravity.TOP; p.y = Brain.prefs(this).getInt("y", dp(420));
    orb.setOnTouchListener(new View.OnTouchListener() { float y0; int p0; boolean moved; public boolean onTouch(View v, MotionEvent e) {
      if (e.getAction() == MotionEvent.ACTION_DOWN) { y0 = e.getRawY(); p0 = p.y; moved = false; }
      else if (e.getAction() == MotionEvent.ACTION_MOVE && (moved || Math.abs(e.getRawY() - y0) > dp(10))) { moved = true; p.y = Math.max(0, p0 + (int) (e.getRawY() - y0)); w.updateViewLayout(strip, p); }
      else if (e.getAction() == MotionEvent.ACTION_UP) { if (moved) Brain.prefs(Hands.this).edit().putInt("y", p.y).apply(); else v.performClick(); } return true; } });
    orb.setOnClickListener(v -> { JarvisService s = JarvisService.me; if (s != null) s.tapped(); else if (!JarvisService.running) startActivity(new Intent(this, MainActivity.class).putExtra("start", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); });
    try { w.addView(strip, p); } catch (WindowManager.BadTokenException e) { strip = null; return; } ui.post(tick);
  }
  private String shown = ""; private long since;
  private final Runnable tick = new Runnable() { public void run() {
    boolean active = JarvisService.running && JarvisService.mode > 1; String t = JarvisService.running ? JarvisService.heard : ""; if (!t.equals(shown)) { shown = t; since = SystemClock.uptimeMillis(); words.setText(t); }
    words.setVisibility(!t.isEmpty() && (JarvisService.mode > 2 || SystemClock.uptimeMillis() - since < 6000) ? View.VISIBLE : View.GONE); orb.invalidate(); ui.postDelayed(this, active ? 90 : 500);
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
  private static String tidy(String l) { l = l.replaceAll("\\s+", " ").trim().replaceAll("\\b\\d(?:[ -]?\\d){11,18}\\b", "[number hidden]").replaceAll("(?i)\\b(otp|code|pin)\\b(\\D{0,20})\\d{4,8}", "$1$2[hidden]"); return l.length() > 120 ? l.substring(0, 120) : l; }
  static boolean presses(AccessibilityNodeInfo n) { return n.isClickable() || n.isEditable() || n.isCheckable() || n.isLongClickable(); }
  /** What is on the screen, numbered: buttons with all the words in them, text boxes and other words, each with its place in percent from the left and the top. Codes and card numbers are hidden. */
  String list(List<Item> out) {
    AccessibilityNodeInfo r = root(); if (r == null) return "hidden (nothing readable, or a payment or banking app)"; StringBuilder b = new StringBuilder("app: " + Apps.describe(this, r.getPackageName().toString()) + "\n");
    walk(r, out, b, new HashSet<>(), new int[]{3000}, 0, ""); if (keyboard()) b.append("(the keyboard is open)\n"); return b.toString();
  }
  private void walk(AccessibilityNodeInfo n, List<Item> out, StringBuilder b, Set<String> seen, int[] left, int depth, String told) {
    if (n == null || left[0]-- <= 0 || depth > 70 || out.size() >= 120 || b.length() > 9500 || !n.isVisibleToUser()) return; int W = getResources().getDisplayMetrics().widthPixels, H = getResources().getDisplayMetrics().heightPixels;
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
    int[] at = new int[2]; boolean under = false; if (strip != null) { strip.getLocationOnScreen(at); under = strip.getVisibility() == View.VISIBLE && x >= at[0] && x <= at[0] + strip.getWidth() && y >= at[1] && y <= at[1] + strip.getHeight(); }
    CountDownLatch done = new CountDownLatch(1); boolean[] ok = {false}; GestureDescription.Builder g = new GestureDescription.Builder(); for (int i = 0; i < times; i++) { Path p = new Path(); p.moveTo(x, y); if (x != x2 || y != y2) p.lineTo(x2, y2); g.addStroke(new GestureDescription.StrokeDescription(p, i * (ms + 90L), ms)); }
    try {
      if (under) { ui.post(() -> strip.setVisibility(View.GONE)); Thread.sleep(140); } // the floating button must not catch the touch
      if (!dispatchGesture(g.build(), new GestureResultCallback() { @Override public void onCompleted(GestureDescription d) { ok[0] = true; done.countDown(); } @Override public void onCancelled(GestureDescription d) { done.countDown(); } }, ui)) return false; done.await(ms * times + 1500L, TimeUnit.MILLISECONDS); return ok[0];
    } catch (InterruptedException e) { Thread.currentThread().interrupt(); return false; } finally { if (under) ui.post(() -> strip.setVisibility(View.VISIBLE)); }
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
  /** Shows what lies further down, up, left or right. */
  boolean scroll(String to) {
    if (root() == null) return false; int w = getResources().getDisplayMetrics().widthPixels, h = getResources().getDisplayMetrics().heightPixels;
    switch (to) { case "up": return touch(w / 2f, h * .30f, w / 2f, h * .74f, 260, 1); case "left": return touch(w * .15f, h / 2f, w * .85f, h / 2f, 240, 1); case "right": return touch(w * .85f, h / 2f, w * .15f, h / 2f, 240, 1); default: return touch(w / 2f, h * .74f, w / 2f, h * .30f, 260, 1); }
  }
}
