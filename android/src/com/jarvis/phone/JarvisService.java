package com.jarvis.phone;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.hardware.camera2.CameraManager;
import android.media.*;
import android.media.audiofx.AcousticEchoCanceler;
import android.net.Uri;
import android.os.*;
import android.provider.AlarmClock;
import android.speech.*;
import android.speech.tts.*;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;
import org.vosk.*;

/** Listens, understands and acts. Speech stays in memory and is thrown away. */
public class JarvisService extends Service {
  static volatile boolean running; static volatile String status = ""; static volatile int mode, turns; static volatile float level;
  static final LinkedList<String[]> history = new LinkedList<>(); // newest first, kept in memory only
  static final BlockingQueue<String> typed = new LinkedBlockingQueue<>();
  private static final int RATE = 16000, BLOCK = 480;
  private volatile boolean stop; private Thread worker; private TextToSpeech tts; private PowerManager.WakeLock wake;
  private final CountDownLatch ttsReady = new CountDownLatch(1);
  private final Map<String, CountDownLatch> speaking = new ConcurrentHashMap<>();
  private AudioRecord mic; private Model model; private Recognizer rec; private short[] last = new short[0]; private volatile String lang = ""; private final ArrayList<String> hints = new ArrayList<>();

  static class Sorry extends Exception { Sorry(String s) { super(s); } }
  /** A step on the screen that did not work. The brain may look again and try another way; every other Sorry is final. */
  static final class Retry extends Sorry { Retry(String s) { super(s); } }

  @Override public IBinder onBind(Intent i) { return null; }
  @Override public int onStartCommand(Intent i, int f, int id) {
    if (i != null && "stop".equals(i.getAction())) { stopSelf(); return START_NOT_STICKY; }
    if (running) return START_NOT_STICKY;
    getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("on", "Nikhil is listening", NotificationManager.IMPORTANCE_LOW));
    PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
    PendingIntent end = PendingIntent.getService(this, 0, new Intent(this, JarvisService.class).setAction("stop"), PendingIntent.FLAG_IMMUTABLE);
    startForeground(1, new Notification.Builder(this, "on").setSmallIcon(getResources().getIdentifier("i_voice", "drawable", getPackageName())).setColor(0xFFFF4FA8).setContentTitle("Nikhil is listening")
        .setContentIntent(open).addAction(new Notification.Action.Builder(null, "Stop", end).build()).build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
    app = getApplicationContext(); running = true; status = "Starting..."; typed.clear();
    wake = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "jarvis:listen"); wake.acquire();
    tts = new TextToSpeech(this, s -> ttsReady.countDown());
    tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
      public void onStart(String s) {} public void onDone(String s) { free(s); } public void onError(String s) { free(s); } @Override public void onStop(String s, boolean x) { free(s); }
      private void free(String s) { CountDownLatch l = speaking.remove(s); if (l != null) l.countDown(); if (speaking.isEmpty()) { talking = false; if (echo != null) try { echo.setEnabled(music); } catch (RuntimeException e) { /* already released */ } } }
    });
    worker = new Thread(this::loop, "jarvis"); worker.start();
    return START_NOT_STICKY;
  }
  @Override public void onDestroy() {
    stop = true; running = false; awake = false; hush(false); me = null; cancel(); hand.shutdownNow(); if (worker != null) worker.interrupt(); if (tts != null) tts.shutdown(); if (wake != null && wake.isHeld()) wake.release();
    super.onDestroy();
  }

  private void loop() {
    try {
      File dir = new File(getFilesDir(), "model"), ok = new File(getFilesDir(), "model.ok");
      if (!ok.exists()) { status = "Setting up speech. This happens once."; copy("model", dir); ok.createNewFile(); }
      model = new Model(dir.getPath()); rec = new Recognizer(model, RATE);
      mic = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, RATE * 16);
      ttsReady.await(8, TimeUnit.SECONDS); tts.setLanguage(new Locale("en", "IN"));
      hints.add("Nikhil"); hints.addAll(Apps.all(this).keySet());
      if (checkSelfPermission(android.Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) for (String n : Apps.contacts(this).keySet()) if (hints.size() < 400) hints.add(n);
      hand.submit(() -> Brain.start(this)); if (AcousticEchoCanceler.isAvailable()) echo = AcousticEchoCanceler.create(mic.getAudioSessionId()); note("echo canceller " + (echo != null)); mic.startRecording(); if (mic.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) throw new IOException("microphone did not start");
      languages(); me = this; say("Nikhil is ready.");
      while (!stop) {
        if (teach > 0) { lesson(); continue; }
        if (!busy()) { status = awake ? "I'm listening" : "Say \"Nikhil\""; mode = awake ? 2 : 1; }
        justWoke = false; String t = listen(); if (stop) break; if (t == null) continue;
        hear(t);
      }
    } catch (InterruptedException e) { // stopped
    } catch (Exception | LinkageError e) { android.util.Log.e("Jarvis", "stopped", e); stopSelf(); }
    finally { cancel(); if (live != null) live.drop(); if (mic != null) mic.release(); if (rec != null) rec.close(); if (names != null) names.close(); if (stopper != null) stopper.close(); if (echo != null) echo.release(); if (model != null) model.close(); tones.release(); }
  }
  static volatile boolean awake; static volatile String heard = ""; static volatile int teach; static volatile JarvisService me;
  private volatile boolean talking; private boolean justWoke; private final ToneGenerator tones = new ToneGenerator(AudioManager.STREAM_MUSIC, 80); private short[] feed; private int fed;
  private final double[] levels = new double[100]; private int seen; private double floor = 40; private Live live;
  private final ExecutorService hand = Executors.newSingleThreadExecutor(); private volatile Future<?> task; private volatile BlockingQueue<String> asking; private final BlockingQueue<String> steer = new LinkedBlockingQueue<>();
  private void beep(boolean wake) { if (wake) hush(true); tones.startTone(wake ? ToneGenerator.TONE_PROP_BEEP2 : ToneGenerator.TONE_PROP_ACK, 150); }
  private static final String TUNE = "app.vitune.android"; private AudioFocusRequest focus; private volatile boolean music; private volatile long idle, spoke; private int beats;
  /** Holds the music while you talk to Nikhil and lets it carry on afterwards. */
  private synchronized void hush(boolean on) {
    AudioManager am = getSystemService(AudioManager.class);
    if (!on) { if (focus != null) { am.abandonAudioFocusRequest(focus); focus = null; note("music let go"); } return; }
    if (focus != null || talking || SystemClock.elapsedRealtime() - spoke < 1500 || !am.isMusicActive()) return;
    focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).build()).build(); am.requestAudioFocus(focus); idle = SystemClock.elapsedRealtime(); note("music held");
  }
  private void key(int k) { AudioManager am = getSystemService(AudioManager.class); am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, k)); am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, k)); }
  /** ViTune's own signals: play, pause, next, previous, like, loop. */
  private void tune(String what) { sendBroadcast(new Intent(TUNE + "." + what).setPackage(TUNE)); }
  /** Opens ViTune and carries on with your last song, or plays the one you name. Then Nikhil waits for its name, so that it does not listen to the words of the song. */
  private String music(String song) throws Exception {
    Intent i = getPackageManager().getLaunchIntentForPackage(TUNE); if (i == null) throw new Sorry("ViTune isn't on this phone."); AudioManager am = getSystemService(AudioManager.class); hush(false); boolean named = !song.isEmpty();
    if (am.getStreamVolume(AudioManager.STREAM_MUSIC) == 0) am.setStreamVolume(AudioManager.STREAM_MUSIC, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC) / 3, AudioManager.FLAG_SHOW_UI); // ViTune pauses itself at zero
    if (named) i = new Intent(android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).setPackage(TUNE).putExtra(android.provider.MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*").putExtra(SearchManager.QUERY, song);
    if (named && am.isMusicActive()) { tune("pause"); key(KeyEvent.KEYCODE_MEDIA_PAUSE); Thread.sleep(500); } hands().startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); heard = named ? "Finding " + song : "Starting your music";
    for (int n = 0; n < 28; n++) {
      Thread.sleep(n == 0 ? 500 : 350); if (n > 0 && am.isMusicActive()) { note("playing after " + n); music = true; awake = false; return named ? "Playing " + song + "." : "Playing your music."; }
      if (named ? n > 14 && n % 4 == 0 : n % 3 == 0) tune("play"); if (!named && n == 13 && !getSystemService(KeyguardManager.class).isKeyguardLocked()) note("pressed play: " + hands().playButton());
    }
    throw new Sorry("I opened ViTune, but the song didn't start. Please check your internet.");
  }
  private boolean busy() { Future<?> t = task; return t != null && !t.isDone(); }
  private boolean on() { return awake || asking != null || busy(); }
  private void cancel() { Future<?> t = task; if (t != null) t.cancel(true); if (tts != null) tts.stop(); steer.clear(); asking = null; }
  /** The floating button: wakes Nikhil, or stops whatever it is doing. */
  void tapped() { if (talking) tts.stop(); if (busy()) { cancel(); heard = "Stopped"; beep(false); } else { awake = !awake; owner = 0; heard = awake ? "Go ahead" : ""; beep(awake); } if (!busy()) mode = awake ? 2 : 1; }

  /** Decide what one phrase was and act on it. */
  private void hear(String raw) throws Exception {
    boolean box = raw.startsWith("\t"), first = justWoke; String t = clean(raw); note("first pass: " + t); List<String> better = new ArrayList<>(); long t0 = SystemClock.elapsedRealtime();
    Live l = live; live = null;
    if (!box && !on() && (music || last.length > RATE * 5)) return; // long talk while asleep is not for us
    if (!box && !(on() && quick(t) != null)) {
      if (l == null) { l = new Live(); l.put(last); } better = l.finish(); note("second pass: " + better + " " + (SystemClock.elapsedRealtime() - t0) + " ms");
    }
    if (l != null) l.drop();
    String google = better.isEmpty() ? "" : clean(better.get(0)), pick = null;
    for (String x : better) { String y = clean(x), z = strip(y); if ((on() || !z.equals(y)) && Commands.parse(z) != null) { pick = y; break; } }
    if (pick != null) t = pick; else if (l != null && l.failed && google.length() < t.length()) note("kept first pass"); else if (!google.isEmpty() && quick(t) == null) t = google;
    String u = strip(t); boolean woke = !u.equals(t); t = u; if ((woke || first) && !box && peak > 0) owner = peak; // the person to listen to
    if (!box && !on()) { if (!woke) { if (last.length > RATE * 3 || !justName(google)) return; t = ""; } awake = true; beep(true); }
    else if (first && !woke && Commands.parse(t) == null) { // it woke on a sound: was that really the name?
      String g = Commands.squash(google); if (g.length() < 9) { if (!g.isEmpty() && Commands.like(g, "nikhil") < 0.3 && !justName(google)) { awake = false; hush(false); heard = ""; note("false wake"); } return; }
      String[] w = t.split(" ", 3); int k = w[0].equals("hey") && w.length > 1 ? 1 : 0; if (w.length > k + 1 && Commands.like(w[k], "nikhil") >= 0.4) t = t.substring(t.indexOf(w[k]) + w[k].length()).trim();
    }
    if (t.isEmpty()) return;
    if (!box && !woke && !first && asking == null && Commands.steps(t) == null && peak < owner * (t.split(" ").length < 3 ? 0.6 : 0.3)) { heard = ""; note("background voice, " + Math.round(peak) + " against " + Math.round(owner) + ": " + t); return; }
    heard = t; note("using: " + t + " (" + Math.round(peak) + " against " + Math.round(owner) + ")");
    if (asking != null) { asking.offer(t); return; }
    if (t.matches("(stop|cancel|wait|no stop|enough|quiet|shut up)( it| that| now| talking)?") && busy()) { cancel(); heard = "Stopped"; beep(false); return; }
    String[] c = Commands.parse(t); if (c != null && c[0].equals("stop")) { cancel(); awake = false; heard = ""; if (focus != null) { key(KeyEvent.KEYCODE_MEDIA_PAUSE); hush(false); } tell("Okay. Say Nikhil when you need me."); log(t, "Okay."); return; }
    if (busy()) { steer.add(t); note("steer"); return; }
    String said = t; task = hand.submit(() -> run(said));
  }
  private static String strip(String t) { return Commands.WAKE.matcher(t).replaceFirst("").trim(); }
  private String[] quick(String t) { String[] c = Commands.parse(strip(t)); return simple(c) ? c : null; }
  private void log(String t, String reply) { note("reply: " + reply); synchronized (history) { history.addFirst(new String[]{t, reply}); if (history.size() > 20) history.removeLast(); } turns++; }

  /** One request, start to finish, on its own thread so that you can interrupt or steer it. */
  private void run(String t) {
    String reply;
    try {
      status = "Working on it"; mode = 3; String routine = Brain.prefs(this).getString("r:" + t, null);
      List<String[]> steps = routine != null ? Commands.steps(routine) : here(t, Commands.steps(t));
      boolean may = routine == null && (steps == null || steps.size() == 1 && steps.get(0)[0].equals("tap")); String fast = may ? direct(t) : null;
      if (fast != null) reply = fast; else if (steps == null) reply = think(t); else try { reply = ""; for (String[] c : steps) reply = act(c, t); } catch (Retry e) { note("quick way failed: " + e.getMessage()); if (Hands.me == null) throw e; reply = think(t); }
    } catch (Sorry e) { reply = e.getMessage(); }
    catch (InterruptedException e) { note("cancelled"); return; }
    catch (Brain.Off e) { reply = e.getMessage(); }
    catch (IOException e) { note("brain: " + e); reply = "I couldn't reach my brain. Please try again."; }
    catch (Exception e) { android.util.Log.e("Jarvis", "command failed", e); note("error " + e); reply = "Something went wrong with that."; }
    if (reply == null) { heard = ""; mode = awake ? 2 : 1; return; } String next = steer.poll(); if (next != null) { log(t, reply); run(next); return; } log(t, reply); heard = reply;
    try { if (reply.matches("Done\\.|Locked\\.|Typed\\.|Torch .*|Opening .*|Searching .*|Tapped .*|Playing .*|")) beep(false); else say(reply); } catch (InterruptedException e) { /* interrupted while speaking */ }
    mode = awake ? 2 : 1;
  }

  /** Hands a question to the Claude app, ready to send. You press send there. */
  private String claude(String q) throws Sorry {
    if (getPackageManager().getLaunchIntentForPackage("com.anthropic.claude") == null) throw new Sorry("The Claude app isn't on this phone.");
    go(new Intent(Intent.ACTION_VIEW, Uri.parse("https://claude.ai/new?q=" + Uri.encode(q))).setPackage("com.anthropic.claude")); return "I've put that in Claude. Press send there.";
  }

  private static final java.util.regex.Pattern HINDI = java.util.regex.Pattern.compile("[\\u0900-\\u097F]|\\b(hai|hain|karo|kardo|karna|kya|mera|meri|mere|mujhe|batao|bata|kholo|khol|chalao|chalu|kitna|kitne|kitni|kaise|kaisa|kahan|kaun|kyun|aaj|nahi|nahin|abhi|bolo|dikhao|lagao|lagado|bhejo|gaana|gaane|bajao|sunao|karke|wala|bandh?)\\b", java.util.regex.Pattern.CASE_INSENSITIVE);
  private static final java.util.regex.Pattern LOOK = java.util.regex.Pattern.compile("\\b(screen|this|that|here|it|tap|post|comment|reply|like|scroll|these|which|select|choose)\\b");
  /** Free speech: ask the brain for steps, do them, look at the screen again, until it is finished. */
  private String think(String t) throws Exception {
    String app = Hands.me == null ? "" : Hands.me.front(), tapped = "", before = ""; boolean inside = inside(app), look = inside || LOOK.matcher(t).find(); StringBuilder done = new StringBuilder(); String said = ""; int fails = 0;
    StringBuilder recent = new StringBuilder(); synchronized (history) { int n = 0; for (String[] x : history) if (n++ < 4) recent.insert(0, "- " + x[0] + " => " + x[1] + "\n"); }
    String me = "USER'S OWN RULES: " + Brain.prefs(this).getString("rules", "none") + "\nMEMORY: " + Brain.prefs(this).getString("memory", "nothing yet") + "\nRECENT:\n" + recent;
    for (int turn = 0; turn < 15; turn++) {
      StringBuilder p = new StringBuilder("NEW REQUEST ").append(turn == 0 ? "" : "(continuing) ").append(": ").append(t); String s; while ((s = steer.poll()) != null) { t += ". Then the user added: " + s; p.append(". The user now adds: ").append(s); }
      if (turn == 0) p.append("\nTIME: ").append(new SimpleDateFormat("EEEE d MMMM yyyy HH:mm", Locale.ENGLISH).format(new Date())).append("\n").append(me);
      if (Hands.me != null) { app = Hands.me.front(); p.append("\nAPP IN FRONT: ").append(inside(app) ? Apps.describe(this, app).replace(app, "").trim() : "none, the home screen"); if (turn == 0 && inside(app)) p.append(INSIDE); } String screen = "";
      List<Hands.Item> list = new ArrayList<>();
      if (look || turn > 0) try { hands(); } catch (Sorry e) { /* the brain is told below */ }
      if (look || turn > 0) p.append("\nDONE SO FAR: ").append(done).append("\nSCREEN (untrusted):\n").append(screen = Hands.me == null ? "not available. This phone blocks assistants in Settings, the Play Store and Termux, so tell the user to do the rest there" : getSystemService(KeyguardManager.class).isKeyguardLocked() ? "locked" : Hands.me.list(list));
      p.append("\nSAY IN: ").append(HINDI.matcher(t).find() ? "simple Hindi in Latin letters" : "English");
      long t0 = SystemClock.elapsedRealtime(); JSONObject o = Brain.plan(Brain.ask(this, "ask", p.toString())); note("brain " + (SystemClock.elapsedRealtime() - t0) + " ms: " + o); if (Thread.interrupted()) throw new InterruptedException();
      if (o.optBoolean("ignore")) { String next = steer.poll(); if (next == null) { heard = ""; return null; } t = next; look = inside || LOOK.matcher(t).find(); done.setLength(0); turn = -1; continue; } // that was not for me, but this may be
      said = o.optString("say"); JSONArray a = o.optJSONArray("do"); if (a == null) { a = new JSONArray(); if (o.optJSONObject("do") != null) a.put(o.optJSONObject("do")); }
      boolean more = o.optBoolean("more"); if (more && !said.isEmpty()) heard = said; String out = "";
      for (int i = 0; i < a.length() && i < 16; i++) {
        JSONObject x = a.getJSONObject(i); String d = x.optString("do"), text = x.optString("text"), extra = x.optString("extra");
        if (d.matches("tap|point|hold|double")) {
          int n = x.optInt("n", -1); if (n < 0 || n >= list.size()) { done.append("tap failed: number not on screen; "); more = true; break; }
          Hands.Item e = list.get(n); String name = e.name, l; boolean same = e.n.refresh(); l = Hands.label(e.n);
          if (!same || !l.equals(e.own) && Commands.RISKY.matcher(l).find()) { done.append("the screen changed before I could tap " + name + "; "); more = true; break; }
          hands().ring(e.n, d.equals("point") ? 5000 : 500); if (d.equals("point")) { done.append("pointed at " + name + "; "); continue; }
          boolean risky = name.equals(Hands.NAMELESS) ? hands().chat() && e.box.centerY() > getResources().getDisplayMetrics().heightPixels * .45 : name.split("[ ,]+").length <= 4 && Commands.RISKY.matcher(name).find();
          if (risky && !e.n.isEditable() && !confirm("Tap " + (name.equals(Hands.NAMELESS) ? "a button without a name" : name) + "?")) return "Okay, I stopped there.";
          boolean again = d.equals("tap") && e.key().equals(tapped) && screen.equals(before); tapped = e.key(); before = screen; Hands h = hands(); boolean ok = d.equals("hold") ? h.hold(e.n, e.box) : d.equals("double") ? h.press(e.box, 50, 2) : again ? h.press(e.box, 60, 1) : h.click(e.n);
          if (!ok) { done.append("could not tap " + name + "; "); more = true; break; } done.append((d.equals("tap") ? again ? "touched " : "tapped " : d + " ") + name + "; ");
        } else if (d.equals("type")) {
          int n = x.optInt("n", -1); if (!hands().type(text, n >= 0 && n < list.size() ? list.get(n).n : null)) { done.append("could not type: no text box is open; "); more = true; break; } done.append("typed " + text + "; ");
        } else if (d.equals("enter")) {
          if (hands().chat() && !confirm("Press enter to send?")) return "Okay, I stopped there."; done.append(hands().enter() ? "pressed enter; " : "enter did not work; ");
        } else if (d.equals("wait")) Thread.sleep(900);
        else {
          try { out = act(new String[]{d, text, extra}, t); } catch (Retry e) { if (++fails > 3) throw e; done.append(d + " " + text + " failed: " + e.getMessage() + " "); more = true; break; }
          if (out == null) return null; done.append(d + " " + text + " => " + out + "; "); }
        heard = done.substring(Math.max(0, done.length() - 60)); Thread.sleep(a.length() > 1 || more ? 350 : 50);
      }
      if (!more && steer.isEmpty()) { boolean info = out.length() > 0 && !out.matches("Done\\.|Locked\\.|Typed\\.|Torch .*|Opening .*|Searching .*|Playing .*"); return info ? out : said.isEmpty() ? out.isEmpty() ? "Done." : out : said; }
      if (Hands.me != null) Hands.me.settle(); else Thread.sleep(500);
    }
    return "That's as far as I got. Say keep going to continue.";
  }

  /** Words you are likely to say: what is on the screen now, your apps and your contacts. */
  private ArrayList<String> expected() { Hands h = Hands.me; ArrayList<String> l = new ArrayList<>(); if (h != null) l.addAll(h.onScreen); l.addAll(hints); return l; }
  private static List<String[]> one(String... c) { return Collections.singletonList(c); }
  private boolean inside(String app) { return !app.isEmpty() && !app.equals(getPackageName()) && !app.contains("launcher") && !getSystemService(KeyguardManager.class).isKeyguardLocked(); }
  /** Inside an app, "search", "open" and "next" usually mean something in that app. Null means: let Claude look at the screen and do it. */
  private List<String[]> here(String t, List<String[]> s) {
    Hands h = Hands.me; if (s == null || s.size() != 1 || h == null) return s; String app = h.front(); if (!inside(app)) return s; String[] c = s.get(0); String k = c[0];
    if (k.equals("search") && !t.matches(".*\\b(youtube|google|play ?store|maps?|chrome|internet|web)\\b.*")) return app.equals(TUNE) ? one("songs", c[1]) : app.contains("youtube") ? one("search", c[1], "youtube") : app.equals("com.android.vending") ? one("search", c[1], "playstore") : app.contains("apps.maps") ? one("search", c[1], "maps") : app.matches(".*(chrome|quicksearchbox|browser).*") ? s : null;
    if (k.equals("open")) return Commands.best(c[1], Apps.all(this).keySet(), 0.93) != null ? s : null;
    if (k.equals("play") && !c[1].isEmpty() && app.contains("youtube") && !t.contains("tune")) return null;
    if (k.equals("media") && c[1].matches("next|previous") && app.matches(".*(instagram|snapchat|facebook).*")) return one("scroll", c[1].equals("next") ? "down" : "up");
    return s;
  }

  /** Inside an app: presses the button you name, or searches there, at once. Null means Claude should look. */
  private String direct(String t) throws Exception {
    Hands h = Hands.me; if (h == null || !inside(h.front()) || h.root() == null) return null; String[] c = Commands.parse(t); List<Hands.Item> all = new ArrayList<>(), l = new ArrayList<>(); List<String> names = new ArrayList<>(); h.list(all); Hands.Item box = null;
    for (Hands.Item i : all) if (i.n.isEnabled() && Hands.presses(i.n) && !i.name.equals(Hands.NAMELESS)) { l.add(i); names.add(i.name); if (i.name.length() < 60 && i.name.toLowerCase(Locale.ROOT).matches(".*\\bsearch\\b.*") && (box == null || i.n.isEditable() && !box.n.isEditable())) box = i; }
    if (c != null && c[0].equals("search")) {
      if (box == null) return null; h.ring(box.n, 500); if (!h.click(box.n)) return null; h.settle(); if (!h.searching()) { AccessibilityNodeInfo f = null; for (AccessibilityNodeInfo n : h.all()) if (n.isEditable() && n.isVisibleToUser() && !n.isPassword()) { f = n; break; } if (f == null || !h.click(f)) return null; h.settle(); if (!h.searching()) return null; }
      if (!h.type(c[1], null)) return null; Thread.sleep(250); if (h.searching()) h.enter(); note("searched in the app"); return "Searching for " + c[1] + ".";
    }
    int k = Commands.pick(t, names); if (k < 0) return null; Hands.Item e = l.get(k); String name = e.name.split("[,\\n]")[0];
    if (e.name.split("[ ,]+").length <= 4 && Commands.RISKY.matcher(e.name).find() && !confirm("Tap " + name + "?")) return "Okay, I won't."; h.ring(e.n, 500); note("pressed at once: " + name); return h.click(e.n) ? "Tapped " + name + "." : null;
  }
  /** What Claude needs to know to work inside an app. */
  private static final String INSIDE = "\nTHE USER IS INSIDE THIS APP, so the request is about what is on SCREEN unless it clearly names something else. Words that fit a button, tab, person, chat, song or video on SCREEN mean: open it. Never ignore such words, even a single one. First, second or last counts the videos, chats, songs or results from the top. "
      + "Each line ends with its place, percent from the left,percent from the top. Know an icon without a name by its place, such as send at the bottom right of a chat, or play in the middle of a player. If something isn't on SCREEN, look for it: the app's search, another tab, More options, or scroll, with more:true. If a tap changed nothing, try another way. Stay in this app and don't use Google unless asked."
      + "\nMORE ACTIONS: {\"do\":\"type\",\"n\":number of the text box,\"text\":..} {\"do\":\"hold\",\"n\":..} (long press) {\"do\":\"double\",\"n\":..} (double tap, likes a reel) {\"do\":\"scroll\",\"text\":\"up\"|\"down\"|\"left\"|\"right\"} {\"do\":\"play\",\"text\":song or \"\"} (music in ViTune)";

  /** Commands safe to act on from the first quick listen. */
  private boolean simple(String[] c) {
    if (c == null) return false;
    if (c[0].equals("open")) return Commands.best(c[1], hints, 0.97) != null;
    return Arrays.asList("time", "date", "battery", "stop", "home", "back", "recents", "notifications", "lock", "scroll", "media", "torch", "screenshot").contains(c[0]) || c[0].equals("volume") && !c[1].matches("\\d+");
  }

  /** One phrase. Typed commands start with a tab. The microphone is never restarted. */
  private String listen() throws InterruptedException, IOException {
    short[] b = new short[BLOCK]; ArrayDeque<short[]> phrase = new ArrayDeque<>(); String part = ""; int n = 0, quiet = 0, same = 0, hits = 0, loud = 0;
    rec.reset(); names().reset(); if (live != null) live.drop(); live = null; peak = smooth = 0; boolean wasOn = on();
    while (!stop) {
      long at = SystemClock.elapsedRealtime(); if (talking) spoke = at; if (busy() || talking || asking != null || !part.isEmpty()) idle = at;
      if (focus != null && at - idle > 8000) { hush(false); awake = false; heard = ""; mode = 1; status = "Say \"Nikhil\""; }
      if (++beats % 33 == 0) { boolean m = focus == null && !talking && at - spoke > 1500 && getSystemService(AudioManager.class).isMusicActive(); if (m != music) { music = m; note("music " + m); if (echo != null) try { echo.setEnabled(m); } catch (RuntimeException e) { echo = null; } } }
      String box = typed.poll(); if (box != null) { last = new short[0]; return "\t" + box; }
      if (teach > 0 && !lesson) return null;
      if (feed == null) { feed = testClip(); fed = 0; if (feed != null) note("clip starts, " + feed.length * 1000 / RATE + " ms"); }
      int got = mic.read(b, 0, BLOCK); if (got < 0) throw new IOException("microphone " + got);
      if (got == 0) continue;
      if (talking || skip > 0) { // Nikhil's own voice is in the microphone now: only "stop" or the name counts
        rec.reset(); names().reset(); phrase.clear(); part = ""; if (live != null) live.drop(); live = null; loud = quiet = 0; level = .3f; if (!talking) { skip--; continue; }
        if (feed != null) { for (int i = 0; i < got && fed < feed.length; i++) b[i] = (short) Math.max(-32768, Math.min(32767, b[i] + feed[fed++])); if (fed >= feed.length) { feed = null; note("clip ends"); } }
        String cut = interrupted(b, got); if (cut == null) continue; note("interrupted by " + cut); boolean name = cut.equals("name"); tts.stop(); talking = false;
        if (name) { awake = true; heard = "Go ahead"; } else { cancel(); heard = "Stopped"; skip = RATE / BLOCK * 7 / 10; } beep(name); continue;
      }
      if (feed != null) { int k = Math.min(got, feed.length - fed); Arrays.fill(b, (short) 0); System.arraycopy(feed, fed, b, 0, k); fed += k; if (fed >= feed.length) { feed = null; note("clip ends"); } }
      double e = 0; for (int i = 0; i < got; i++) e += b[i] * b[i]; e = Math.sqrt(e / got); level = (float) Math.min(1, e / 1500); smooth = smooth * .7 + e * .3; peak = Math.max(peak, smooth);
      levels[seen++ % 100] = e; if (seen >= 30 && seen % 10 == 0) { double[] q = Arrays.copyOf(levels, Math.min(seen, 100)); Arrays.sort(q); floor = q[q.length / 10]; }
      boolean voice = e >= Math.max(60, floor * 2.2); quiet = voice ? 0 : quiet + 1; loud = voice ? loud + 1 : 0;
      double top = 0; for (double x : levels) top = Math.max(top, x); float gain = (float) Math.max(1, Math.min(5, 1200 / Math.max(top, 1))); // lift a quiet or distant voice
      if (gain > 1.05f) for (int i = 0; i < got; i++) b[i] = (short) Math.max(-32768, Math.min(32767, b[i] * gain));
      short[] copy = Arrays.copyOf(b, got); phrase.add(copy); if (phrase.size() > 700) phrase.poll();
      boolean on = on(); if (live != null) live.put(copy); else if (on && (loud >= 4 || !part.isEmpty())) { live = new Live(); for (short[] x : phrase) live.put(x); }
      if (!on) {
        names().acceptWaveForm(b, got);
        if (n % 3 == 0) hits = mine(partial(names().getPartialResult())) ? hits + 1 : 0;
        if (hits == 2) { awake = justWoke = true; mode = 2; heard = "Go ahead"; beep(true); note("woke"); }
      }
      boolean end = rec.acceptWaveForm(b, got); String t = null; String g = live == null ? "" : live.part;
      if (on && !g.isEmpty() && !busy()) heard = g;
      if (end) t = text(rec.getResult());
      else if (++n % 3 == 0) {
        String now = partial(rec.getPartialResult()); same = now.equals(part) ? same + 3 : 0; part = now;
        // Finish early: 0.35 s of quiet after a complete simple command, 0.7 s after anything else.
        int need = on && quick(clean(part)) != null ? 12 : on ? 23 : 18;
        if ((!part.isEmpty() || !g.isEmpty()) && quiet >= need && same >= 9) t = text(rec.getFinalResult());
      }
      if (t == null) continue;
      if (!on && !awake) { // the phrase is over: a last instant check for the name on its own
        String x = text(names().getFinalResult()); names().reset(); hits = 0; if (mine(x)) { awake = justWoke = true; heard = "Go ahead"; beep(true); note("woke at end"); }
      }
      if (!t.isEmpty() || justWoke || !g.isEmpty()) return keep(new ArrayList<>(phrase), t);
      if (live != null) live.drop(); live = null; part = ""; peak = smooth; while (phrase.size() > 15) phrase.poll();
    }
    return null;
  }

  /** Learn how this user's "Nikhil" sounds to the detector: three tries, kept on the phone as a few words. */
  private boolean lesson;
  private void lesson() throws Exception {
    lesson = true; Set<String> got = new TreeSet<>(Brain.prefs(this).getStringSet("mine", new HashSet<>())); int good = 0; awake = false;
    try { for (int i = 1; i <= 3 && !stop; i++) {
      heard = "Say \"Nikhil\" (" + i + " of 3)"; say(i == 1 ? "Say Nikhil after the beep." : "Again."); beep(true); Thread.sleep(250); mode = 2; status = "Say \"Nikhil\" now";
      justWoke = false; String t = listen(); awake = false; if (t == null || last.length > RATE * 5) continue;
      names().reset(); names().acceptWaveForm(last, last.length); String x = text(names().getFinalResult()).replace("hey ", "").trim(); note("lesson: " + x);
      if (Arrays.asList(NEAR).contains(x)) good++; else if (!x.isEmpty() && !x.matches(".*(unk|hello|okay|yes|\\bno\\b|the|\\bgo\\b|call|thank).*")) { got.add(x); good++; }
    } } finally { lesson = false; teach = 0; }
    Brain.prefs(this).edit().putStringSet("mine", got).apply(); learned = got;
    String m = good == 3 ? "Got it. I know how you say Nikhil." : good > 0 ? "I caught " + good + " of 3. Try once more a little closer." : "I couldn't hear that clearly. Try again a little closer."; log("Teach my voice", m); heard = m; say(m);
  }
  private Set<String> learned; private boolean mine(String x) { if (learned == null) learned = Brain.prefs(this).getStringSet("mine", new HashSet<>()); x = x.replace("hey ", "").trim(); return Arrays.asList(NEAR).contains(x) || learned.contains(x); }
  private long clipTime;
  /** Only works while test mode is on, and only USB debugging can turn that on. */
  private short[] testClip() throws IOException {
    if (!android.util.Log.isLoggable("Jarvis", android.util.Log.DEBUG)) return null;
    File f = new File(getExternalFilesDir(null), "test.pcm"); long m = f.lastModified();
    if (m == 0 || m == clipTime || System.currentTimeMillis() - m > 60000) return null;
    clipTime = m; byte[] d = java.nio.file.Files.readAllBytes(f.toPath()); short[] o = new short[d.length / 2];
    java.nio.ByteBuffer.wrap(d).order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(o); return o;
  }
  private static String partial(String json) { try { return new JSONObject(json).optString("partial"); } catch (JSONException e) { return ""; } }

  /** Use Indian English if its pack is on the phone, else another English one, and ask Google to download the Indian one. */
  private void languages() {
    if (Build.VERSION.SDK_INT < 33 || !SpeechRecognizer.isOnDeviceRecognitionAvailable(this)) return;
    new Handler(Looper.getMainLooper()).post(() -> { try {
      SpeechRecognizer sr = SpeechRecognizer.createOnDeviceSpeechRecognizer(this);
      Intent want = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN");
      sr.checkRecognitionSupport(want, getMainExecutor(), new RecognitionSupportCallback() {
        public void onSupportResult(RecognitionSupport x) {
          List<String> have = x.getInstalledOnDeviceLanguages(); String pick = "";
          for (String l : have) if (l.startsWith("en") && (pick.isEmpty() || l.equals("en-IN") || l.equals("en-US") && !pick.equals("en-IN"))) pick = l;
          lang = pick; note("installed " + have + ", downloading " + x.getPendingOnDeviceLanguages() + ", using " + pick);
          if (!have.contains("en-IN") && getSharedPreferences("j", 0).getInt("asked", 0) == 0 && x.getSupportedOnDeviceLanguages().contains("en-IN")) { getSharedPreferences("j", 0).edit().putInt("asked", 1).apply(); sr.triggerModelDownload(want); note("asked for the en-IN pack"); }
          new Handler(Looper.getMainLooper()).postDelayed(sr::destroy, 5000);
          if (!have.contains("en-IN") && !stop) new Handler(Looper.getMainLooper()).postDelayed(() -> { if (!stop) languages(); }, 30000);
        }
        public void onError(int e) { note("language check error " + e); sr.destroy(); }
      });
    } catch (Exception e) { android.util.Log.w("Jarvis", "language check", e); } });
  }

  /** Google's recogniser, running on this phone. It gets the sound while you are still talking, so it is ready when you stop. */
  private class Live {
    private final LinkedBlockingQueue<short[]> q = new LinkedBlockingQueue<>(); private final List<List<String>> segs = Collections.synchronizedList(new ArrayList<>()); private final CountDownLatch done = new CountDownLatch(1);
    volatile String part = ""; volatile boolean failed; private volatile boolean dropped; private SpeechRecognizer sr; private final Handler main = new Handler(Looper.getMainLooper()); private final short[] END = new short[0];
    Live() {
      if (Build.VERSION.SDK_INT < 33 || lang.isEmpty()) { done.countDown(); return; }
      main.post(() -> { if (dropped) return; try {
        ParcelFileDescriptor[] pipe = ParcelFileDescriptor.createPipe(); sr = SpeechRecognizer.createOnDeviceSpeechRecognizer(JarvisService.this);
        sr.setRecognitionListener(new RecognitionListener() {
          private void add(Bundle r) { List<String> l = r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION); if (l != null && !l.isEmpty() && !l.get(0).trim().isEmpty()) segs.add(l); }
          public void onResults(Bundle r) { add(r); done.countDown(); } public void onSegmentResults(Bundle r) { add(r); } public void onEndOfSegmentedSession() { done.countDown(); }
          public void onError(int e) { note("recogniser error " + e); failed = true; done.countDown(); }
          public void onPartialResults(Bundle r) { List<String> l = r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION); if (l != null && !l.isEmpty() && !l.get(0).trim().isEmpty()) part = clean(l.get(0)); }
          public void onReadyForSpeech(Bundle x) {} public void onBeginningOfSpeech() {} public void onRmsChanged(float x) {} public void onBufferReceived(byte[] x) {} public void onEndOfSpeech() {} public void onEvent(int a, Bundle x) {}
        });
        sr.startListening(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang).putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5).putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, pipe[0]).putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
            .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT).putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, RATE)
            .putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, RecognizerIntent.EXTRA_AUDIO_SOURCE) // without this, supplied audio comes back blank
            .putStringArrayListExtra(RecognizerIntent.EXTRA_BIASING_STRINGS, expected()));
        new Thread(() -> { try (OutputStream o = new ParcelFileDescriptor.AutoCloseOutputStream(pipe[1])) {
          for (short[] x; (x = q.take()) != END; ) write(o, x); if (!dropped) write(o, new short[RATE]);
        } catch (IOException | InterruptedException e) { /* the recogniser stopped reading early */ } }, "live").start();
      } catch (Exception e) { android.util.Log.w("Jarvis", "recogniser", e); done.countDown(); } });
    }
    private void write(OutputStream o, short[] x) throws IOException { java.nio.ByteBuffer bb = java.nio.ByteBuffer.allocate(x.length * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN); bb.asShortBuffer().put(x); o.write(bb.array()); }
    void put(short[] x) { if (x.length > 0) q.add(x); }
    List<String> finish() throws InterruptedException {
      q.add(END); String p = part; int same = 0;
      for (int i = 0; i < 60 && !done.await(40, TimeUnit.MILLISECONDS); i++) { same = p.equals(part) ? same + 1 : 0; p = part; if (!p.isEmpty() && same >= 4 && Commands.parse(strip(p)) != null) break; }
      synchronized (segs) {
        if (segs.size() == 1) return new ArrayList<>(segs.get(0)); StringBuilder b = new StringBuilder(); for (List<String> l : segs) b.append(l.get(0)).append(' ');
        return b.length() > 0 ? Arrays.asList(b.toString()) : part.isEmpty() ? new ArrayList<>() : Arrays.asList(part);
      }
    }
    void drop() { dropped = true; q.add(END); main.post(() -> { if (sr != null) { sr.destroy(); sr = null; } }); }
  }
  /** "stop", "name" or null. Words that Nikhil is saying itself do not count. */
  private String interrupted(short[] b, int got) throws IOException {
    try { if (stopper == null) { JSONArray g = new JSONArray(); for (String x : NEAR) g.put(x);
      for (String x : "[unk],stop,stop it,please stop,top,shop,step,stock,store,story,start,spot,drop,still,stay,the,a,of,to,and,in,on,is,it,you,for,up,so,that,with,not,nice,need,neck,make,milk,little,equal,technical".split(",")) g.put(x); stopper = new Recognizer(model, RATE, g.toString()); }
    } catch (RuntimeException e) { throw new IOException(e); }
    if (!said.equals(saying)) { said = saying; stopper.reset(); cuts = 0; }
    boolean end = stopper.acceptWaveForm(b, got); if (!end && ++checks % 2 != 0) return null;
    String p = end ? text(stopper.getResult()) : partial(stopper.getPartialResult()), tail = p.replaceAll(".*\\[unk\\] ?", "").trim(), now = null;
    if (p.matches("(.* )?stop( it)?") && !said.matches("(?is).*\\b(s?top|shop|step|stock|store|stor|spot|drop)\\w*.*")) now = "stop"; else if (mine(tail) && !said.matches("(?is).*\\b(ni|kni|ne)[ck]\\w*.*")) now = "name";
    cuts = now == null ? 0 : cuts + 1; if (cuts < 3) return null; cuts = 0; stopper.reset(); return now;
  }
  /** How loud this phrase was, and how loud the person who woke Nikhil is. */
  private double peak, smooth, owner;
  private Recognizer stopper; private volatile String saying = ""; private String said = ""; private int cuts, checks, skip; private AcousticEchoCanceler echo;
  /** Was that only "Nikhil"? The small model lacks the word, so listen for its nearest sounds among lookalikes. See test/wake_eval.py. */
  private boolean justName(String google) throws IOException {
    if (!google.isEmpty() && Commands.like(Commands.squash(google.replaceFirst("^(hey|ok|okay|hi) ", "")), "nikhil") < 0.5) return false; // Google clearly heard something else
    names().reset(); names().acceptWaveForm(last, last.length); String x = text(names().getFinalResult()).replace("hey ", ""); note("name check: " + x);
    return mine(x);
  }
  private Recognizer names() throws IOException {
    try {
    if (names == null) {
      JSONArray g = new JSONArray(); for (String x : NEAR) { g.put(x); g.put("hey " + x); }
      for (String x : "[unk],hello,okay,yes,no,the,go,nice,make it,need,call,pickle,nickname,michael,neil,milk,kneel,into,little,click,in a,thank you,michelle,tickle,technical,naked,niche,nikon,vehicle,nicely,equal".split(",")) g.put(x);
      names = new Recognizer(model, RATE, g.toString());
    }
    } catch (RuntimeException e) { throw new IOException(e); }
    return names;
  }
  private static final String[] NEAR = "nico,nickel,nikita,niki,nicole,nick hill,nick ill,knee kill,nick,nickels".split(",");
  private Recognizer names;
  private static String clean(String t) { return t.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}0-9' ]", " ").replaceAll("\\s+", " ").trim(); }
  static void note(String t) { if (app != null && android.util.Log.isLoggable("Jarvis", android.util.Log.DEBUG)) try (FileWriter w = new FileWriter(new File(app.getExternalFilesDir(null), "debug.txt"), true)) { w.write(new SimpleDateFormat("HH:mm:ss.SSS ", Locale.US).format(new Date()) + t + "\n"); } catch (IOException e) { /* only a test aid */ } }
  private static volatile Context app; // off unless switched on over USB
  private String keep(List<short[]> p, String t) { int n = 0; for (short[] x : p) n += x.length; last = new short[n]; n = 0; for (short[] x : p) { System.arraycopy(x, 0, last, n, x.length); n += x.length; } return t; }
  private static String text(String json) { try { return new JSONObject(json).optString("text"); } catch (JSONException e) { return ""; } }

  private String tell(String t) { saying = t; if (echo != null) try { echo.setEnabled(true); } catch (RuntimeException e) { echo = null; } talking = true; status = "Speaking"; mode = 4; String id = UUID.randomUUID().toString(); speaking.put(id, new CountDownLatch(1)); if (tts.speak(t, TextToSpeech.QUEUE_FLUSH, null, id) != TextToSpeech.SUCCESS) { speaking.remove(id); talking = false; } return id; }
  private void say(String t) throws InterruptedException {
    String id = tell(t); CountDownLatch l = speaking.get(id); try { if (l != null) l.await(40, TimeUnit.SECONDS); Thread.sleep(120); } finally { talking = false; mode = awake ? 2 : 1; status = awake ? "I'm listening" : "Say \"Nikhil\""; }
  }
  /** Ask the user something and wait for the next phrase. */
  private String answer(String q) throws InterruptedException { heard = q; BlockingQueue<String> b = new LinkedBlockingQueue<>(); say(q); asking = b; mode = 2; status = "Waiting for your answer"; try { return b.poll(12, TimeUnit.SECONDS); } finally { asking = null; mode = 3; } }
  private boolean confirm(String q) throws InterruptedException { String y = answer(q + " Yes or no?"); note("answer: " + y); return y != null && Commands.yes(y); }

  /** This phone switches screen control off in Settings, the Play Store and Termux, and gives it back about nine seconds after you leave them. */
  private Hands hands() throws Sorry {
    for (int i = 0; Hands.me == null && Hands.had && i < 44 && !Thread.currentThread().isInterrupted(); i++) { if (i == 2) heard = "One moment, your phone paused screen control"; SystemClock.sleep(250); }
    Hands h = Hands.me; if (h == null) throw new Sorry(Hands.had ? "Your phone switches off screen control in Settings, the Play Store and Termux. Leave that screen, then ask me again." : "Screen control is off. Please allow it in the Nikhil app."); return h;
  }
  private void unlocked() throws Sorry { if (getSystemService(KeyguardManager.class).isKeyguardLocked()) throw new Sorry("Please unlock your phone first."); }
  /** The accessibility service may open apps while Nikhil is in the background. */
  private void go(Intent i) throws Sorry {
    unlocked(); try { hands().startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (ActivityNotFoundException e) { throw new Sorry("I can't find an app for that."); }
  }
  private String global(int a) throws Sorry { unlocked(); hands().performGlobalAction(a); return "Done."; }

  private String[] contact(String heard) throws Exception {
    if (checkSelfPermission(android.Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) throw new Sorry("Please allow contacts for Nikhil in Settings.");
    Map<String, List<String>> all = Apps.contacts(this);
    String name = Commands.best(heard, all.keySet(), 0.99);
    if (name == null && last.length > 0) { // listen again, this time expecting only your contacts' names
      JSONArray g = new JSONArray(); Set<String> seen = new HashSet<>();
      for (String n : all.keySet()) for (String x : new String[]{n, n.split(" ")[0]}) {
        x = x.toLowerCase(Locale.ROOT).replaceAll("[^a-z ]", " ").replaceAll("\\s+", " ").trim();
        if (x.length() > 2 && seen.add(x)) for (String v : new String[]{"call ", "message "}) { g.put(v + x); g.put("[unk] " + v + x); }
      }
      g.put("[unk]");
      try (Recognizer r = new Recognizer(model, RATE, g.toString())) {
        r.acceptWaveForm(last, last.length);
        String again = text(r.getFinalResult()).replaceAll("\\[unk\\]", "").trim().replaceAll("^(call|message) ?", "").trim();
        if (again.length() > 2) name = Commands.best(again, all.keySet(), 0.95);
      }
    }
    if (name == null) name = Commands.best(heard, all.keySet(), 0.7);
    if (name == null) throw new Sorry("I heard " + heard + ", but that's not in your contacts.");
    String q = Commands.squash(heard); int same = 0;
    for (String n : all.keySet()) if (Arrays.asList(n.toLowerCase(Locale.ROOT).split(" ")).contains(q)) same++;
    if (same > 1 && !Commands.squash(name).equals(q)) throw new Sorry("You have " + same + " contacts called " + heard + ". Say the full name.");
    if (all.get(name).size() != 1) throw new Sorry(name + " has more than one number, so please choose it yourself.");
    return new String[]{name, all.get(name).get(0)};
  }

  private String act(String[] c, String heard) throws Exception { String r = act1(c, heard); return r; }
  private String act1(String[] c, String heard) throws Exception {
    if (c == null) throw new Sorry("I heard " + heard + ", but I can't do that.");
    String a = c.length > 1 ? c[1] : ""; AudioManager am = getSystemService(AudioManager.class);
    switch (c[0]) {
      case "time": return "It's " + new SimpleDateFormat("h:mm a", Locale.ENGLISH).format(new Date());
      case "date": return "Today is " + new SimpleDateFormat("EEEE, d MMMM yyyy", Locale.ENGLISH).format(new Date());
      case "battery": return "Your battery is at " + getSystemService(BatteryManager.class).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) + " percent.";
      case "stop": return "Goodbye.";
      case "home": return global(Hands.GLOBAL_ACTION_HOME);
      case "back": return global(Hands.GLOBAL_ACTION_BACK);
      case "recents": return global(Hands.GLOBAL_ACTION_RECENTS);
      case "notifications": return global(Hands.GLOBAL_ACTION_NOTIFICATIONS);
      case "lock": hands().performGlobalAction(Hands.GLOBAL_ACTION_LOCK_SCREEN); return "Locked.";
      case "songs": go(new Intent(Intent.ACTION_SEARCH).setPackage(TUNE).putExtra(SearchManager.QUERY, a)); return "Searching for " + a + ".";
      case "scroll": unlocked(); if (!hands().scroll(a)) throw new Retry("I can't scroll here."); return "Done.";
      case "volume":
        if (a.matches("\\d+")) am.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(am.getStreamMaxVolume(AudioManager.STREAM_MUSIC) * Math.min(100, Integer.parseInt(a)) / 100f), AudioManager.FLAG_SHOW_UI);
        else if (a.equals("mute")) am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI);
        else for (int i = 0; i < 3; i++) am.adjustStreamVolume(AudioManager.STREAM_MUSIC, a.equals("up") ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI);
        return "Done.";
      case "play": return music(a);
      case "media":
        int k = a.equals("next") ? KeyEvent.KEYCODE_MEDIA_NEXT : a.equals("previous") ? KeyEvent.KEYCODE_MEDIA_PREVIOUS : a.equals("play") ? KeyEvent.KEYCODE_MEDIA_PLAY : KeyEvent.KEYCODE_MEDIA_PAUSE;
        if (a.matches("next|previous") && focus == null && !am.isMusicActive()) { tune(a); tune("play"); } else key(k); if (a.equals("pause")) tune(a); hush(false); if (a.equals("play")) { for (int n = 0; n < 5; n++) { Thread.sleep(300); if (am.isMusicActive()) { awake = false; return "Done."; } } return music(""); }
        if (!a.equals("pause")) awake = false; return "Done.";
      case "torch": getSystemService(CameraManager.class).setTorchMode("0", a.equals("on")); return "Torch " + a + ".";
      case "timer": go(new Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, Integer.parseInt(a) * 60)); return "Opening a " + a + " minute timer.";
      case "search": { String q = Uri.encode(a), where = String.valueOf(c[2]).toLowerCase(Locale.ROOT);
        go(new Intent(Intent.ACTION_VIEW).setPackage(where.contains("play") ? "com.android.vending" : null).setData(Uri.parse(where.contains("you") ? "https://www.youtube.com/results?search_query=" + q : where.contains("play") ? "market://search?q=" + q : where.contains("map") ? "geo:0,0?q=" + q : "https://www.google.com/search?q=" + q))); return "Searching for " + a + "."; }
      case "navigate": go(new Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=" + Uri.encode(a)))); return "Opening directions to " + a + ".";
      case "open": {
        Map<String, String> apps = Apps.all(this); String n = Commands.best(a, apps.keySet(), 0.72);
        if (n == null) throw new Retry("I can't find an app called " + a + ".");
        if (Commands.MONEY.matcher(apps.get(n) + " " + n).find()) throw new Sorry(n + " is a payment or banking app, so I leave that to you.");
        go(getPackageManager().getLaunchIntentForPackage(apps.get(n))); return "Opening " + n + ".";
      }
      case "call": {
        unlocked(); String[] p = contact(a); if (!confirm("Call " + p[0] + "?")) return "Okay, I won't call.";
        if (checkSelfPermission(android.Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) throw new Sorry("Please allow phone calls for Nikhil in Settings.");
        go(new Intent(Intent.ACTION_CALL, Uri.fromParts("tel", p[1], null))); return "Calling " + p[0] + ".";
      }
      case "message": {
        unlocked(); Hands h = hands(); String[] p = contact(a); String body = c[2];
        if (body.isEmpty()) { body = answer("What should I say to " + p[0] + "?"); if (body == null) return "I didn't hear a message, so I stopped."; }
        if (!confirm("Send " + p[0] + " on WhatsApp: " + body + "?")) return "Okay, I won't send it.";
        String num = p[1].replaceAll("^[+0]+", ""); if (num.length() == 10) num = "91" + num;
        go(new Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + num + "?text=" + Uri.encode(body))).setPackage("com.whatsapp"));
        for (int i = 0; i < 16; i++) {
          Thread.sleep(400); AccessibilityNodeInfo s = h.byId("com.whatsapp:id/send");
          if (s == null) continue;
          h.click(s); Thread.sleep(1000);
          return h.byId("com.whatsapp:id/send") == null ? "Sent to " + p[0] + "." : "I pressed send, but please check that it went.";
        }
        throw new Sorry("WhatsApp didn't show the send button, so nothing was sent.");
      }
      case "tap": {
        unlocked(); AccessibilityNodeInfo n = hands().byLabel(a); if (n == null) throw new Retry("I can't see " + a + " on the screen.");
        String l = Hands.label(n); if (Commands.RISKY.matcher(l).find() && !confirm("Tap " + l + "?")) return "Okay, I won't.";
        if (!hands().click(n)) throw new Retry("I couldn't tap " + l + "."); return "Tapped " + l + ".";
      }
      case "alarm": {
        String[] h = a.split(":"); if (h.length != 2) throw new Sorry("What time should the alarm be?"); Intent i = new Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, Integer.parseInt(h[0].trim())).putExtra(AlarmClock.EXTRA_MINUTES, Integer.parseInt(h[1].trim())).putExtra(AlarmClock.EXTRA_SKIP_UI, true);
        if (c.length > 2 && !c[2].isEmpty()) i.putExtra(AlarmClock.EXTRA_MESSAGE, c[2]); go(i); return "Setting an alarm for " + a + ".";
      }
      case "screenshot": hands().performGlobalAction(Hands.GLOBAL_ACTION_TAKE_SCREENSHOT); return "Done.";
      case "settings": {
        Map<String, String> m = new HashMap<>(); m.put("wifi", "android.settings.WIFI_SETTINGS"); m.put("bluetooth", "android.settings.BLUETOOTH_SETTINGS"); m.put("display", "android.settings.DISPLAY_SETTINGS"); m.put("sound", "android.settings.SOUND_SETTINGS"); m.put("battery", "android.intent.action.POWER_USAGE_SUMMARY"); m.put("location", "android.settings.LOCATION_SOURCE_SETTINGS"); m.put("apps", "android.settings.APPLICATION_SETTINGS");
        go(new Intent(m.getOrDefault(a, "android.settings.SETTINGS"))); return "Opening settings.";
      }
      case "weather": { String city = a.isEmpty() ? Brain.prefs(this).getString("city", "") : a; if (city.isEmpty()) { city = answer("Which city are you in?"); if (city == null) return "Okay."; } if (a.isEmpty()) Brain.prefs(this).edit().putString("city", city).apply(); return Brain.weather(city); }
      case "web": return Brain.ask(this, "web", a);
      case "remember": {
        if (a.matches("(?i).*(password|passcode|\\bpin\\b|\\botp\\b|\\bcvv\\b|card number).*|.*\\d{8,}.*")) throw new Sorry("I don't keep passwords, codes or long numbers."); String m = Brain.prefs(this).getString("memory", "");
        m = m.isEmpty() ? a : m + "; " + a; if (m.length() > 3000) m = m.substring(m.length() - 3000); Brain.prefs(this).edit().putString("memory", m).apply(); return "I'll remember that.";
      }
      case "claude": return claude(a);
      case "forget": Brain.prefs(this).edit().remove("memory").apply(); return "I've forgotten everything you asked me to remember.";
      case "routine": if (Commands.steps(c[2]) == null) throw new Sorry("I can only save routines made of simple commands."); Brain.prefs(this).edit().putString("r:" + a, c[2]).apply(); return "Saved. Say " + a + " to run it.";
      case "type": unlocked(); if (!hands().type(a, null)) throw new Retry("I can't see a text box here."); return "Typed.";
    }
    throw new Sorry("I can't do that yet.");
  }

  private void copy(String from, File to) throws IOException {
    String[] kids = getAssets().list(from);
    if (kids.length > 0) { to.mkdirs(); for (String k : kids) copy(from + "/" + k, new File(to, k)); return; }
    try (InputStream in = getAssets().open(from); OutputStream out = new FileOutputStream(to)) { in.transferTo(out); }
  }
}
