package com.jarvis.phone;
import android.app.*;
import android.os.*;

/** Lights up the screen and brings up the phone's own unlock page. You unlock it yourself, with your finger, your face or your PIN. Only when you have switched that on yourself does Nikhil type the PIN for you, see Latch. */
public class Door extends Activity {
  static volatile boolean up; private boolean asked;
  @Override protected void onCreate(Bundle b) { super.onCreate(b); setShowWhenLocked(true); setTurnScreenOn(true); new Handler(getMainLooper()).postDelayed(this::finish, 20000); }
  @Override protected void onResume() { super.onResume(); if (!asked) ask(4); asked = true; }
  private void ask(int left) {
    KeyguardManager k = getSystemService(KeyguardManager.class); if (isFinishing()) return; if (!k.isKeyguardLocked()) { finish(); return; } long since = SystemClock.elapsedRealtime();
    k.requestDismissKeyguard(this, new KeyguardManager.KeyguardDismissCallback() {
      @Override public void onDismissSucceeded() { JarvisService.note("unlocked"); finish(); }
      /** The phone closes its unlock page by itself while this page is still coming up. No finger is that fast, so it is asked for again. */
      @Override public void onDismissCancelled() { long was = SystemClock.elapsedRealtime() - since; up = false; JarvisService.note("the unlock page was closed after " + was + " ms, " + left); if (left > 0 && was < 1000 && k.isKeyguardLocked()) new Handler(getMainLooper()).postDelayed(() -> ask(left - 1), 150); else finish(); }
      @Override public void onDismissError() { JarvisService.note("no unlock page, " + left); if (left > 0) new Handler(getMainLooper()).postDelayed(() -> ask(left - 1), 300); else finish(); }
    }); up = true;
  }
  @Override protected void onDestroy() { up = false; super.onDestroy(); }
}
