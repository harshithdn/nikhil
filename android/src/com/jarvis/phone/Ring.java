package com.jarvis.phone;
import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.*;

/** The page of a ringing alarm, timer or reminder. It shows over the lock screen without opening the phone. */
public class Ring extends Activity {
  private final Handler ui = new Handler(Looper.getMainLooper()); private TextView clock; private Plan.Item mine;
  private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }
  private TextView text(String s, float size, int color) { TextView t = new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(color); t.setGravity(Gravity.CENTER); return t; }
  private Button button(String s, int back, int front, View.OnClickListener k) { Button b = new Button(this); b.setText(s); b.setAllCaps(false); b.setTextSize(20); b.setTextColor(front); GradientDrawable g = new GradientDrawable(); g.setColor(back); g.setCornerRadius(dp(40)); b.setBackground(g); b.setStateListAnimator(null); b.setOnClickListener(k); return b; }
  @Override protected void onCreate(Bundle s) {
    super.onCreate(s); setShowWhenLocked(true); setTurnScreenOn(true); getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    mine = Bell.now; if (mine == null) { finish(); return; } LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); l.setGravity(Gravity.CENTER); l.setPadding(dp(28), dp(72), dp(28), dp(56)); l.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFF2A1B4D, 0xFF141218}));
    l.addView(text(Bell.title(this, mine), 18, 0xFFCAC4D0)); clock = text("", 68, Color.WHITE); clock.setTypeface(android.graphics.Typeface.create("sans-serif-light", 0)); l.addView(clock); TextView w = text(Bell.words(mine), 26, 0xFFE6E0E9); w.setPadding(0, dp(12), 0, 0); if (!mine.kind.equals(Plan.ALARM) || !mine.text.isEmpty()) l.addView(w);
    l.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1)); l.addView(text("Say \u201Cstop\u201D or \u201Csnooze\u201D", 16, 0xFFCAC4D0)); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(76)); p.topMargin = dp(20);
    l.addView(button("Stop", 0xFFD0BCFF, 0xFF381E72, v -> { Bell.stop(this, 0); finish(); }), p); p = new LinearLayout.LayoutParams(-1, dp(64)); p.topMargin = dp(14); l.addView(button("Snooze " + Bell.nap() / 60 + " minutes", 0xFF4A4458, 0xFFE8DEF8, v -> { Bell.stop(this, Bell.nap()); finish(); }), p); setContentView(l); ui.post(tick);
  }
  private final Runnable tick = new Runnable() { public void run() { if (Bell.now != mine) { finish(); return; } clock.setText(new SimpleDateFormat("h:mm", Locale.ENGLISH).format(new Date())); ui.postDelayed(this, 300); } };
  @Override public void onBackPressed() { /* only the buttons */ }
  @Override protected void onDestroy() { ui.removeCallbacksAndMessages(null); super.onDestroy(); }
}
