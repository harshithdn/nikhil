package com.jarvis.phone;
import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.media.*;
import android.net.Uri;
import android.os.*;
import java.util.*;
import java.util.concurrent.*;

/** Rings for a timer, a reminder or an alarm: a sound, the words, and a page with big buttons over the lock screen. It works without the microphone. Say "stop" or "snooze", or press the button. */
public class Bell extends Service implements Runnable {
  static final AudioAttributes LOUD = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build(); static volatile Plan.Item now; private static final BlockingQueue<Plan.Item> next = new LinkedBlockingQueue<>(); private static volatile boolean end; private Thread worker; private volatile MediaPlayer player; private PowerManager.WakeLock light;
  static void ring(Context c, Plan.Item i) {
    next.add(i); try { c.startForegroundService(new Intent(c, Bell.class)); } catch (RuntimeException e) { JarvisService.note("no bell: " + e); }
  }
  /** Stops the ringing. nap: seconds until it rings again, or 0. */
  static synchronized void stop(Context c, int nap) {
    Plan.Item i = now; if (i == null) return; end = true; now = null; JarvisService.note("bell stopped" + (nap > 0 ? ", again in " + nap + " s" : "")); if (nap > 0) { Plan.add(c, i.kind, i.text, System.currentTimeMillis() + nap * 1000L, "", i.span, i.lang, 0); }
  }
  @Override public IBinder onBind(Intent i) { return null; }
  @Override public int onStartCommand(Intent i, int f, int id) {
    String a = i == null ? null : i.getAction(); if ("stop".equals(a)) stop(this, 0); else if ("nap".equals(a)) stop(this, nap()); show(now != null ? now : next.peek()); if (worker == null) { worker = new Thread(this, "bell"); worker.start(); } return START_NOT_STICKY;
  }
  static int nap() { Plan.Item i = now; return i != null && i.kind.equals(Plan.REMIND) ? 600 : 300; }
  static String title(Context c, Plan.Item i) { return i.kind.equals(Plan.TIMER) ? "Timer done" : i.kind.equals(Plan.REMIND) ? "Reminder" : "Alarm"; }
  static String words(Plan.Item i) { return !i.text.isEmpty() ? i.text : i.kind.equals(Plan.TIMER) ? When.span("en", i.span, false) : new java.text.SimpleDateFormat("h:mm a", Locale.ENGLISH).format(new Date()); }
  private void show(Plan.Item i) {
    NotificationManager m = getSystemService(NotificationManager.class); NotificationChannel ch = new NotificationChannel("bell", "Alarms, timers and reminders", NotificationManager.IMPORTANCE_HIGH); ch.setSound(null, null); ch.setBypassDnd(true); m.createNotificationChannel(ch); if (i == null) i = new Plan.Item();
    PendingIntent page = PendingIntent.getActivity(this, 11, new Intent(this, Ring.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT), stop = PendingIntent.getService(this, 12, new Intent(this, Bell.class).setAction("stop"), PendingIntent.FLAG_IMMUTABLE), nap = PendingIntent.getService(this, 13, new Intent(this, Bell.class).setAction("nap"), PendingIntent.FLAG_IMMUTABLE);
    Notification n = new Notification.Builder(this, "bell").setSmallIcon(getResources().getIdentifier("i_alarm", "drawable", getPackageName())).setContentTitle(title(this, i)).setContentText(words(i)).setCategory(Notification.CATEGORY_ALARM).setVisibility(Notification.VISIBILITY_PUBLIC).setOngoing(true).setContentIntent(page).setFullScreenIntent(page, true).addAction(new Notification.Action.Builder(null, "Stop", stop).build()).addAction(new Notification.Action.Builder(null, "Snooze", nap).build()).build();
    startForeground(3, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
  }
  @Override public void run() {
    try {
      for (Plan.Item i; (i = next.poll(300, TimeUnit.MILLISECONDS)) != null; ) {
        end = false; now = i; show(i); JarvisService.note("rings: " + i.kind + " " + i.id + " " + i.text); PowerManager pm = getSystemService(PowerManager.class); boolean dark = !pm.isInteractive(), locked = getSystemService(KeyguardManager.class).isKeyguardLocked(); light = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "jarvis:bell"); light.acquire(15 * 60000);
        if (dark || locked) page(); boolean calm = i.kind.equals(Plan.REMIND), quiet = JarvisService.still(this); long t0 = SystemClock.elapsedRealtime(), most = calm ? 150000 : i.kind.equals(Plan.TIMER) ? 180000 : 600000; JarvisService s = JarvisService.me; if (s != null) s.bell();
        for (int go = 0; !end && SystemClock.elapsedRealtime() - t0 < most; go++) {
          if (!quiet) { sound(calm, Math.min(1, .35f + go * .2f)); shake(calm); } nap(calm ? 1700 : go == 0 ? 3500 : 7000); hush(); if (end) break; s = JarvisService.me;
          if (quiet) JarvisService.note("would say: " + said(i)); else if (s != null && (go < 3 || go % 3 == 0)) s.announce(said(i)); nap(calm ? 9000 + go * 6000 : 3500); // quiet for a moment, so that it hears you say stop
        }
        hush(); boolean missed = !end; now = null; if (missed) missed(i); if (light.isHeld()) light.release();
      }
    } catch (InterruptedException e) { /* switched off */ } finally { hush(); now = null; worker = null; stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(); }
  }
  /** What it says while it rings. */
  static String said(Plan.Item i) {
    String l = i.lang, x = i.text; if (i.kind.equals(Plan.REMIND)) return l.equals("te") ? "గుర్తు చేస్తున్నాను: " + x : l.equals("kn") ? "ನೆನಪಿಸ್ತಿದ್ದೀನಿ: " + x : l.equals("hi") ? "याद दिला रही हूँ: " + x : "Reminder: " + x;
    if (i.kind.equals(Plan.TIMER)) { String t = When.span(l, i.span, true); return l.equals("te") ? t + " టైమర్ అయిపోయింది." : l.equals("kn") ? t + " ಟೈಮರ್ ಮುಗಿದಿದೆ." : l.equals("hi") ? t + " का टाइमर पूरा हो गया।" : "Your " + When.span("en", i.span, false) + " timer is done."; }
    String t = When.clock(l, Calendar.getInstance()); return (l.equals("te") ? "టైమ్ " + t + " అయింది. " : l.equals("kn") ? "ಸಮಯ " + t + " ಆಗಿದೆ. " : l.equals("hi") ? t + " हो गए हैं। " : "It's " + t + ". ") + x;
  }
  private void nap(long ms) throws InterruptedException { boolean was = false; for (long t = 0; t < ms && !end; t += 100) { Thread.sleep(100); boolean l = SystemClock.elapsedRealtime() < low; MediaPlayer p = player; if (l != was && p != null) try { float k = l ? .06f : loud; p.setVolume(k, k); } catch (RuntimeException e) { /* it just ended */ } was = l; } }
  private float loud = 1;
  private void page() { Intent i = new Intent(this, Ring.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); try { Hands h = Hands.me; if (h != null) h.startActivity(i); } catch (RuntimeException e) { JarvisService.note("no page: " + e); } }
  private void sound(boolean calm, float loud) {
    hush(); this.loud = loud; try { Uri u = calm ? RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION) : RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM); if (u == null) u = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM); if (u == null) u = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE);
      MediaPlayer p = new MediaPlayer(); p.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()); p.setDataSource(this, u); p.setLooping(!calm); p.setVolume(loud, loud); p.prepare(); p.start(); player = p;
    } catch (java.io.IOException | RuntimeException e) { JarvisService.note("no sound: " + e); ToneGenerator t = new ToneGenerator(AudioManager.STREAM_ALARM, 90); t.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 1500); new Handler(Looper.getMainLooper()).postDelayed(t::release, 1800); }
  }
  private void shake(boolean calm) { Vibrator v = getSystemService(Vibrator.class); if (v != null && v.hasVibrator()) v.vibrate(calm ? VibrationEffect.createOneShot(400, 160) : VibrationEffect.createWaveform(new long[]{0, 500, 600}, 0), new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()); }
  private static volatile long low; private static long lowered;
  /** Somebody talks: the bell gets quiet for a moment, so that Nikhil can hear "stop". Not again at once, because the bell itself may sound like a voice. */
  static void quieter() { long t = SystemClock.elapsedRealtime(); if (now == null || t - lowered < 7000) return; lowered = t; low = t + 2600; }
  private void hush() { Vibrator v = getSystemService(Vibrator.class); if (v != null) v.cancel(); MediaPlayer p = player; player = null; if (p != null) try { p.stop(); p.release(); } catch (RuntimeException e) { /* already gone */ } }
  /** Nobody stopped it: an alarm rings again after ten minutes, twice; the rest stays as a message. */
  private void missed(Plan.Item i) {
    JarvisService.note("nobody stopped " + i.kind + " " + i.id); if (i.kind.equals(Plan.ALARM) && i.naps < 2) { Plan.add(this, i.kind, i.text, System.currentTimeMillis() + 600000, "", i.span, i.lang, i.naps + 1); return; } if (JarvisService.still(this)) { JarvisService.note("would leave a message"); return; }
    NotificationManager m = getSystemService(NotificationManager.class); m.createNotificationChannel(new NotificationChannel("missed", "Missed reminders", NotificationManager.IMPORTANCE_DEFAULT)); PendingIntent open = PendingIntent.getActivity(this, 14, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
    m.notify(100 + i.id, new Notification.Builder(this, "missed").setSmallIcon(getResources().getIdentifier("i_alarm", "drawable", getPackageName())).setContentTitle("Missed: " + title(this, i)).setContentText(words(i)).setContentIntent(open).setAutoCancel(true).build());
  }
  @Override public void onDestroy() { end = true; now = null; hush(); if (worker != null) worker.interrupt(); if (light != null && light.isHeld()) light.release(); super.onDestroy(); }
}
