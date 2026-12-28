package com.jarvis.phone;
import android.content.Context;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.view.accessibility.AccessibilityWindowInfo;
import java.util.*;
import java.util.concurrent.*;

/** A small number on everything that can be pressed, in any app. You say the number and Nikhil presses it, also when a button has no name. The numbers follow the screen and go away by themselves. */
final class Marks {
  private static final int MOST = 99; private static final long KEEP = 60000;
  private final Hands h; private final Handler ui = new Handler(Looper.getMainLooper()); private final ExecutorService look = Executors.newSingleThreadExecutor();
  private volatile List<Hands.Item> items = Collections.emptyList(); private volatile boolean on; private volatile long used; private volatile boolean planned; private Sheet sheet;
  Marks(Hands h) { this.h = h; }
  boolean on() { return on; }

  /** Puts the numbers on the screen and returns how many there are. */
  int show() { List<Hands.Item> l = read(); if (l.isEmpty()) { hide(); return 0; } used = SystemClock.uptimeMillis(); items = l; on = More.marked = true; ui.post(this::draw); ui.removeCallbacks(over); ui.postDelayed(over, 2000); return l.size(); }
  void hide() { on = More.marked = false; items = Collections.emptyList(); ui.post(() -> { ui.removeCallbacks(over); ui.removeCallbacks(again); planned = false; if (sheet != null) try { h.getSystemService(WindowManager.class).removeView(sheet); } catch (IllegalArgumentException e) { /* already gone */ } sheet = null; }); }
  void end() { hide(); look.shutdownNow(); }
  /** The thing with this number, or null. */
  Hands.Item get(int n) { used = SystemClock.uptimeMillis(); List<Hands.Item> l = items; return n < 1 || n > l.size() ? null : l.get(n - 1); }
  /** Something on the screen changed: look again in a moment. */
  void moved() { if (on && !planned) { planned = true; ui.postDelayed(again, 450); } }

  private final Runnable over = new Runnable() { public void run() { if (!on) return; if (SystemClock.uptimeMillis() - used > KEEP || !JarvisService.awake && SystemClock.uptimeMillis() - used > 8000) hide(); else ui.postDelayed(this, 1000); } };
  private final Runnable again = () -> { planned = false; if (on) try { look.submit(this::follow); } catch (RejectedExecutionException e) { /* it ends */ } };
  /** Keeps the numbers of what is still in its place, so that they don't jump while you read them. */
  private void follow() {
    try {
      List<Hands.Item> now = read(), old = items; if (!on) return; int same = 0, had = 0; List<Hands.Item> l = new ArrayList<>(); boolean[] taken = new boolean[now.size()];
      for (Hands.Item o : old) { Hands.Item f = null; if (o != null) { had++; for (int k = 0; k < now.size() && f == null; k++) if (!taken[k] && near(o.box, now.get(k).box)) { f = now.get(k); taken[k] = true; same++; } } l.add(f); }
      if (had == 0 || same * 10 < had * 7) l = now; else { for (int k = 0; k < now.size(); k++) if (!taken[k]) { int free = l.indexOf(null); if (free >= 0 && now.size() > 20) l.set(free, now.get(k)); else if (l.size() < MOST) l.add(now.get(k)); } while (!l.isEmpty() && l.get(l.size() - 1) == null) l.remove(l.size() - 1); }
      items = l; ui.post(this::draw);
    } catch (RuntimeException e) { JarvisService.note("numbers: " + e); }
  }
  private static boolean near(Rect a, Rect b) { return Math.abs(a.left - b.left) < 14 && Math.abs(a.top - b.top) < 14 && Math.abs(a.right - b.right) < 14 && Math.abs(a.bottom - b.bottom) < 14; }
  /** What can be pressed now, from the top left to the bottom right. */
  private List<Hands.Item> read() {
    List<Hands.Item> all = new ArrayList<>(), l = new ArrayList<>(); h.list(all, 90000); int low = Integer.MAX_VALUE; for (AccessibilityWindowInfo w : h.getWindows()) if (w.getType() == AccessibilityWindowInfo.TYPE_INPUT_METHOD) { Rect b = new Rect(); w.getBoundsInScreen(b); if (!b.isEmpty()) low = b.top; }
    for (Hands.Item i : all) { if (!i.n.isEnabled() || !Hands.presses(i.n) || i.box.width() < h.dp(10) || i.box.height() < h.dp(10) || i.box.centerY() > low) continue; boolean twice = false; for (Hands.Item k : l) twice |= near(k.box, i.box); if (!twice) l.add(i); }
    int row = Math.max(1, h.dp(26)); l.sort((a, b) -> a.box.centerY() / row != b.box.centerY() / row ? a.box.centerY() / row - b.box.centerY() / row : a.box.left - b.box.left); return l.size() > MOST ? new ArrayList<>(l.subList(0, MOST)) : l;
  }
  private void draw() {
    if (!on) return; WindowManager w = h.getSystemService(WindowManager.class); if (sheet == null) { Sheet s = new Sheet(h); WindowManager.LayoutParams p = new WindowManager.LayoutParams(-1, -1, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT);
      p.gravity = Gravity.TOP | Gravity.START; if (Build.VERSION.SDK_INT >= 30) p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS; try { w.addView(s, p); sheet = s; } catch (WindowManager.BadTokenException | IllegalStateException e) { on = More.marked = false; JarvisService.note("numbers: " + e); return; } }
    sheet.set(items);
  }
  /** Draws all numbers at once. Touches go through it. */
  private static final class Sheet extends View {
    private List<Hands.Item> l = Collections.emptyList(); private final Paint back = new Paint(Paint.ANTI_ALIAS_FLAG), edge = new Paint(Paint.ANTI_ALIAS_FLAG), ink = new Paint(Paint.ANTI_ALIAS_FLAG); private final float d;
    Sheet(Context c) { super(c); d = c.getResources().getDisplayMetrics().density; back.setColor(0xF5161A22); edge.setColor(0xFFFFC857); edge.setStyle(Paint.Style.STROKE); edge.setStrokeWidth(1.5f * d); ink.setColor(0xFFFFFFFF); ink.setTextSize(13.5f * d); ink.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD)); ink.setTextAlign(Paint.Align.CENTER); setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS); }
    void set(List<Hands.Item> x) { l = x; invalidate(); }
    @Override protected void onDraw(Canvas c) {
      int[] o = new int[2]; getLocationOnScreen(o); List<RectF> done = new ArrayList<>(); float tall = 21 * d;
      for (int i = 0; i < l.size(); i++) {
        if (l.get(i) == null) continue; Rect b = l.get(i).box; String t = String.valueOf(i + 1); float wide = Math.max(tall, ink.measureText(t) + 11 * d); boolean small = b.width() < 72 * d && b.height() < 72 * d; float x = small ? b.exactCenterX() - wide / 2 : b.left + 4 * d, y = small ? b.top - tall * .3f : b.height() < 90 * d ? b.top - tall * .35f : b.top + 4 * d; RectF r = new RectF();
        for (int go = 0; go < 6; go++) { float x1 = Math.max(0, Math.min(getWidth() - wide, x - o[0] + (go % 3) * (wide + 3 * d))), y1 = Math.max(0, Math.min(getHeight() - tall, y - o[1] + (go / 3) * (tall + 2 * d))); r = new RectF(x1, y1, x1 + wide, y1 + tall); boolean hit = false; for (RectF k : done) hit |= RectF.intersects(k, r); if (!hit) break; }
        done.add(r); c.drawRoundRect(r, tall / 2, tall / 2, back); c.drawRoundRect(r, tall / 2, tall / 2, edge); c.drawText(t, r.centerX(), r.centerY() - (ink.ascent() + ink.descent()) / 2, ink);
      }
    }
  }
}
