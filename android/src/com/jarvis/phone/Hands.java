package com.jarvis.phone;
import android.accessibilityservice.*;
import android.content.Intent;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.text.TextUtils;
import android.view.*;
import android.view.accessibility.*;
import android.widget.*;
import java.util.*;

/** Presses buttons on screen. Android only allows this after you switch it on in Settings > Accessibility. */
public class Hands extends AccessibilityService {
  static volatile Hands me; static volatile boolean had;
  @Override protected void onServiceConnected() { me = this; had = true; ui.post(this::bubble); }
  @Override public void onAccessibilityEvent(AccessibilityEvent e) { changed = SystemClock.uptimeMillis(); }
  @Override public void onInterrupt() {}
  @Override public void onDestroy() { me = null; ui.removeCallbacksAndMessages(null); if (strip != null) try { getSystemService(WindowManager.class).removeView(strip); } catch (IllegalArgumentException e) { /* already gone */ } super.onDestroy(); }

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
  /** What is on the screen, numbered, with codes and card numbers hidden. Fills `out` in the same order. */
  String list(List<AccessibilityNodeInfo> out) {
    AccessibilityNodeInfo r = root(); if (r == null) return "hidden (nothing readable, or a payment or banking app)"; StringBuilder b = new StringBuilder("app: " + r.getPackageName() + "\n"); Set<String> seen = new HashSet<>();
    for (AccessibilityNodeInfo n : all()) {
      if (out.size() >= 110 || b.length() > 9000) break; if (!n.isVisibleToUser() || n.isPassword()) continue; String l = label(n).replaceAll("\\s+", " ").trim(); boolean press = n.isClickable() || n.isEditable() || n.isCheckable();
      if (l.isEmpty() && press && !n.isEditable()) for (int i = 0; i < n.getChildCount() && l.isEmpty(); i++) if (n.getChild(i) != null) l = label(n.getChild(i));
      if (l.isEmpty() && !(press && (n.isEditable() || !id(n).isEmpty()))) continue; Rect q = new Rect(); n.getBoundsInScreen(q); if (!seen.add(l + q.centerY() / 20)) continue;
      l = l.replaceAll("\\b\\d(?:[ -]?\\d){11,18}\\b", "[number hidden]").replaceAll("(?i)(otp|code|pin)(\\D{0,20})\\d{4,8}", "$1$2[hidden]"); if (l.length() > 100) l = l.substring(0, 100);
      b.append(out.size()).append(": ").append(n.isEditable() ? "[text box" + (n.isFocused() ? ", focused" : "") + "] " : press ? "[button] " : "").append(l.isEmpty() ? id(n) : l).append(n.isCheckable() ? n.isChecked() ? " (on)" : " (off)" : "").append("\n"); out.add(n);
    }
    return b.toString();
  }
  boolean enter() { AccessibilityNodeInfo r = root(), f = r == null ? null : r.findFocus(AccessibilityNodeInfo.FOCUS_INPUT); return f != null && !f.isPassword() && f.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.getId()); }
  boolean chat() { AccessibilityNodeInfo r = root(); return r == null || r.getPackageName().toString().matches(".*(whatsapp|telegram|instagram|discord|snapchat|messaging|facebook|orca|signal|twitter|linkedin|gm|mail).*"); }

  /** The current screen, or null if it is a payment or banking app. */
  AccessibilityNodeInfo root() {
    AccessibilityNodeInfo r = getRootInActiveWindow();
    return r == null || r.getPackageName() == null || Commands.MONEY.matcher(Apps.describe(this, r.getPackageName().toString())).find() ? null : r;
  }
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
    if (n == null) return false; Rect b = new Rect(); n.getBoundsInScreen(b); boolean edit = n.isEditable();
    for (AccessibilityNodeInfo x = n; x != null; x = x.getParent()) if (x.isClickable() || edit) { if (edit) x.performAction(AccessibilityNodeInfo.ACTION_FOCUS); if (x.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true; break; }
    if (b.isEmpty() || root() == null) return false; Path p = new Path(); p.moveTo(b.centerX(), b.centerY());
    return dispatchGesture(new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(p, 0, 60)).build(), null, null);
  }
  boolean type(String text) {
    AccessibilityNodeInfo r = root(), f = r == null ? null : r.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
    if (f == null || !f.isEditable() || f.isPassword()) return false;
    Bundle b = new Bundle(); b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
    return f.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b);
  }
  boolean scroll(boolean down) {
    if (root() == null) return false;
    int w = getResources().getDisplayMetrics().widthPixels, h = getResources().getDisplayMetrics().heightPixels;
    Path p = new Path(); p.moveTo(w / 2f, h * (down ? .7f : .3f)); p.lineTo(w / 2f, h * (down ? .3f : .7f));
    return dispatchGesture(new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(p, 0, 300)).build(), null, null);
  }
}
