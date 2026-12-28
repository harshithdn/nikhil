package com.jarvis.phone;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.hardware.camera2.CameraManager;
import android.media.*;
import android.media.audiofx.*;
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
  private AudioRecord mic; private Model model; private Recognizer rec; private short[] last = new short[0]; private volatile String lang = ""; private final ArrayList<String> hints = new ArrayList<>(); final ArrayList<String> open = new ArrayList<>(); // open: words that may leave the phone, only app names
  private volatile String tongue = "en", recent = "en,te,kn,hi"; private Buds buds; private volatile boolean unsaid; // the language of the last request, and all of them in the order you used them

  static class Sorry extends Exception { Sorry(String s) { super(s); } }
  /** A step on the screen that did not work. The brain may look again and try another way; every other Sorry is final. */
  static final class Retry extends Sorry { Retry(String s) { super(s); } }

  @Override public IBinder onBind(Intent i) { return null; }
  /** One engine for each language: another voice in the same engine takes two to five seconds, another engine answers at once. */
  private final Map<String, TextToSpeech> engines = new ConcurrentHashMap<>(); private final Map<String, Long> warmed = new ConcurrentHashMap<>(); private final ExecutorService loader = Executors.newSingleThreadExecutor();
  private final UtteranceProgressListener talker = new UtteranceProgressListener() {
    public void onStart(String s) { if (!s.equals("warm")) note("voice starts after " + (SystemClock.elapsedRealtime() - asked) + " ms"); } public void onDone(String s) { free(s); } public void onError(String s) { if (!s.equals("warm")) unsaid = true; free(s); } @Override public void onStop(String s, boolean x) { free(s); }
    private void free(String s) { if (s.equals("warm")) return; CountDownLatch l = speaking.remove(s); if (l != null) l.countDown(); if (speaking.isEmpty()) { talking = false; if (mode == 4) { mode = awake ? 2 : 1; status = awake ? "I'm listening" : "Say \"Nikhil\""; } if (echo != null) try { echo.setEnabled(noise); } catch (RuntimeException e) { /* already released */ } } }
  };
  private TextToSpeech engine(String l) { TextToSpeech e = engines.get(l); if (e != null) return e; synchronized (engines) { return load(l); } }
  private TextToSpeech load(String l) {
    TextToSpeech e = engines.get(l); if (e != null) return e; CountDownLatch up = new CountDownLatch(1); e = new TextToSpeech(this, k -> up.countDown()); try { up.await(4, TimeUnit.SECONDS); } catch (InterruptedException x) { Thread.currentThread().interrupt(); }
    e.setOnUtteranceProgressListener(talker); voice(e, l); engines.put(l, e); return e;
  }
  /** Who speaks. Each one has a voice in all four languages, made from the voices that are stored on the phone: those answer at once, the ones from the internet take three seconds. English and Hindi have two women, Telugu and Kannada one. */
  static final String[] WHO = {"1.  Soft and warm", "2.  Soft and slow", "3.  Soft and sweet", "4.  Soft and low", "5.  Soft and light", "6.  Clear woman", "7.  Clear man", "8.  Deep man"}; static final int WOMEN = 6; static volatile int who = 5;
  private static final String[][] CODE = {{"ena", "tee", "knc", "hia"}, {"enc", "tee", "knc", "hic"}, {"end", "teg", "knd", "hid"}, {"ene", "teg", "knd", "hie"}}; // languages as in Tongue.ALL
  private static final float[][] TONE = {{1, .94f, .95f, 1}, {0, .97f, .84f, 1}, {0, 1.12f, .92f, 1}, {1, .84f, .92f, 1}, {1, 1.03f, 1, 1}, {0, 1, 1, 0}, {2, 1, 1, 0}, {3, .9f, .96f, 0}}; // which of these, pitch, speed, and 1 for less sharpness
  static void voice(TextToSpeech e, String l) {
    Voice v = null, now = null; boolean found = false; Locale at = Locale.forLanguageTag(l + "-IN"); float[] k = TONE[who]; String want = "-x-" + CODE[(int) k[0]][Math.max(0, Arrays.asList(Tongue.ALL).indexOf(l))] + "-";
    try { now = e.getVoice(); for (Voice x : e.getVoices()) if (!found && x.getLocale().equals(at) && !x.isNetworkConnectionRequired() && !x.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) && x.getName().endsWith("-local")) { found = x.getName().contains(want); if (found || v == null || x.getName().compareTo(v.getName()) < 0) v = x; } } catch (RuntimeException x) { /* the usual one then */ }
    if (v == null || (now == null || !now.getName().equals(v.getName())) && e.setVoice(v) != TextToSpeech.SUCCESS) e.setLanguage(at); e.setPitch(k[1]); e.setSpeechRate(k[2]);
  }
  private volatile int wanted; private int session; private Equalizer eq;
  /** Another voice. l: the language in which it says a few words, so that you hear it at once, or null. */
  void speaker(int k, String l) {
    wanted = k; try { loader.execute(() -> { if (wanted != k) return; who = k; Tongue.woman = k < WOMEN; Brain.prefs(this).edit().putInt("speaker", k).apply(); silence(); warmed.clear(); if (l != null) { voice(engine(l), l); if (wanted != k) return; tell(Tongue.HELLO[Arrays.asList(Tongue.ALL).indexOf(l)]); }
      for (Map.Entry<String, TextToSpeech> e : engines.entrySet()) if (!e.getKey().equals(l)) voice(e.getValue(), e.getKey()); }); } catch (RejectedExecutionException e) { /* Nikhil stops */ }
  }
  /** The soft voices get a little more warmth and less sharpness, without any delay. */
  private Bundle soft() {
    if (TONE[who][3] == 0) return null; if (session == 0) try { session = getSystemService(AudioManager.class).generateAudioSessionId(); Equalizer q = new Equalizer(0, session); for (short b = 0; b < q.getNumberOfBands(); b++) { int hz = q.getCenterFreq(b) / 1000; q.setBandLevel(b, (short) (hz < 150 ? 0 : hz < 500 ? 300 : hz < 1500 ? 0 : hz < 6000 ? -500 : -800)); } q.setEnabled(true); eq = q; note("soft sound, " + q.getNumberOfBands() + " bands"); } catch (RuntimeException e) { note("no soft sound: " + e); }
    if (eq == null) return null; Bundle p = new Bundle(); p.putInt(TextToSpeech.Engine.KEY_PARAM_SESSION_ID, session); return p;
  }
  /** Loads the voice while you are still talking or Claude is thinking, without a sound. */
  private void warm(String l) {
    long now = SystemClock.elapsedRealtime(); Long w = warmed.get(l); if (talking || w != null && now - w < 25000) return; warmed.put(l, now);
    try { loader.execute(() -> { try { engine(l).synthesizeToFile(l.equals("te") ? "సరే" : l.equals("kn") ? "ಸರಿ" : l.equals("hi") ? "ठीक" : "ok", new Bundle(), new File(getCacheDir(), "warm.wav"), "warm"); } catch (RuntimeException e) { note("voice " + e); } }); } catch (RejectedExecutionException e) { /* Nikhil stops */ }
  }
  private void silence() { for (TextToSpeech e : engines.values()) e.stop(); }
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
    tts = new TextToSpeech(this, s -> ttsReady.countDown()); tts.setOnUtteranceProgressListener(talker); engines.put("en", tts);
    worker = new Thread(this::loop, "jarvis"); worker.start();
    return START_NOT_STICKY;
  }
  @Override public void onDestroy() {
    stop = true; running = false; awake = false; hush(false); me = null; cancel(); hand.shutdownNow(); if (worker != null) worker.interrupt(); loader.shutdownNow(); for (TextToSpeech e : engines.values()) e.shutdown(); if (eq != null) eq.release(); if (wake != null && wake.isHeld()) wake.release();
    super.onDestroy();
  }

  private void loop() {
    try {
      File dir = new File(getFilesDir(), "model"), ok = new File(getFilesDir(), "model.ok");
      if (!ok.exists()) { status = "Setting up speech. This happens once."; copy("model", dir); ok.createNewFile(); }
      model = new Model(dir.getPath()); rec = new Recognizer(model, RATE);
      match.known.addAll(Match.unpack(Brain.prefs(this).getString("sounds", ""))); match.wrong.addAll(Match.unpack(Brain.prefs(this).getString("wrong", ""))); match.limits();
      mic = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, RATE * 16);
      ttsReady.await(8, TimeUnit.SECONDS); int old = Brain.prefs(this).getInt("who", 0); who = Math.min(WHO.length - 1, Brain.prefs(this).getInt("speaker", old == 1 ? 0 : old > 1 ? old + 4 : 5)); Tongue.woman = who < WOMEN; tongue = Brain.prefs(this).getString("tongue", "en"); recent = Brain.prefs(this).getString("recent", tongue + ",en,te,kn,hi"); voice(tts, "en"); for (String x : langs()) if (!x.equals("en")) { warm(x); break; }
      open.add("Nikhil"); open.addAll(Apps.all(this).keySet()); hints.addAll(open);
      if (checkSelfPermission(android.Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) for (String n : Apps.contacts(this).keySet()) if (hints.size() < 400) hints.add(n);
      hand.submit(() -> Brain.start(this)); if (AcousticEchoCanceler.isAvailable()) echo = AcousticEchoCanceler.create(mic.getAudioSessionId()); note("echo canceller " + (echo != null)); mic.startRecording(); if (mic.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) throw new IOException("microphone did not start");
      languages(); buds = new Buds(this, mic); me = this; loader.execute(() -> tell(Tongue.say(tongue, "Nikhil is ready."))); // it listens already while it says so
      while (!stop) {
        if (teach > 0) { lesson(); continue; } if (jobs()) { File f = new File(getExternalFilesDir(null), "probe.txt"); short[] air = new short[RATE * 6]; mic.read(air, 0, air.length); try { Probe.run(this, tts, speaking, f, air); } finally { f.delete(); } continue; }
        if (!busy()) { status = awake ? "I'm listening" : "Say \"Nikhil\""; mode = awake ? 2 : 1; }
        justWoke = false; String t = listen(); if (stop) break; if (t == null) continue;
        hear(t);
      }
    } catch (InterruptedException e) { // stopped
    } catch (Exception | LinkageError e) { android.util.Log.e("Jarvis", "stopped", e); stopSelf(); }
    finally { cancel(); shut(); if (buds != null) buds.close(); if (mic != null) mic.release(); if (rec != null) rec.close(); if (names != null) names.close(); if (stopper != null) stopper.close(); if (echo != null) echo.release(); if (model != null) model.close(); tones.release(); if (inCall != null) inCall.release(); }
  }
  static volatile boolean awake; static volatile String heard = ""; static volatile int teach; static volatile JarvisService me;
  private volatile boolean talking; private boolean justWoke; private final ToneGenerator tones = new ToneGenerator(AudioManager.STREAM_MUSIC, 80); private short[] feed; private int fed;
  private final double[] levels = new double[100]; private int seen; private double floor = 40; private Ears ears; private volatile boolean noise, calling; private volatile long used; private ToneGenerator inCall; // noise: sound from the phone's own speaker
  private final ExecutorService hand = Executors.newSingleThreadExecutor(); private volatile Future<?> task; private volatile BlockingQueue<Tongue.Said> asking; private final BlockingQueue<String> steer = new LinkedBlockingQueue<>();
  private void beep(boolean wake) { if (wake) hush(true); if (Buds.on && inCall == null) inCall = new ToneGenerator(AudioManager.STREAM_VOICE_CALL, 80); (Buds.on ? inCall : tones).startTone(wake ? ToneGenerator.TONE_PROP_BEEP2 : ToneGenerator.TONE_PROP_ACK, 150); }
  private static final String TUNE = "app.vitune.android"; private AudioFocusRequest focus; private volatile boolean music; private volatile long idle, spoke; private int beats;
  /** Holds the music while you talk to Nikhil and lets it carry on afterwards. */
  private synchronized void hush(boolean on) {
    AudioManager am = getSystemService(AudioManager.class);
    if (!on) { if (focus != null) { if (buds != null) buds.song(); am.abandonAudioFocusRequest(focus); focus = null; note("music let go"); } return; }
    if (focus != null || talking || SystemClock.elapsedRealtime() - spoke < 1500 || !am.isMusicActive()) return;
    focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).build()).setOnAudioFocusChangeListener(k -> { if (k == AudioManager.AUDIOFOCUS_LOSS) new Thread(() -> { note("another app plays now"); hush(false); }, "focus").start(); }).build(); am.requestAudioFocus(focus); idle = SystemClock.elapsedRealtime(); note("music held");
  }
  private void key(int k) { AudioManager am = getSystemService(AudioManager.class); am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, k)); am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, k)); }
  /** ViTune's own signals: play, pause, next, previous, like, loop. */
  private void tune(String what) { sendBroadcast(new Intent(TUNE + "." + what).setPackage(TUNE)); }
  /** Opens ViTune and carries on with your last song, or plays the one you name. Then Nikhil waits for its name, so that it does not listen to the words of the song. */
  private String music(String song) throws Exception {
    Intent i = getPackageManager().getLaunchIntentForPackage(TUNE); if (i == null) throw new Sorry("ViTune isn't on this phone."); AudioManager am = getSystemService(AudioManager.class); boolean named = !song.isEmpty();
    if (named && (focus != null || am.isMusicActive())) { tune("pause"); Thread.sleep(200); } hush(false); // paused first, or the old song would come back now and look like the new one
    if (named) { Thread.sleep(250); if (am.isMusicActive()) { tune("pause"); key(KeyEvent.KEYCODE_MEDIA_PAUSE); Thread.sleep(300); } }
    if (am.getStreamVolume(AudioManager.STREAM_MUSIC) == 0) am.setStreamVolume(AudioManager.STREAM_MUSIC, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC) / 3, AudioManager.FLAG_SHOW_UI); // ViTune pauses itself at zero
    if (named) i = new Intent(android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).setPackage(TUNE).putExtra(android.provider.MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*").putExtra(SearchManager.QUERY, song);
    hands().startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); heard = named ? "Finding " + song : "Starting your music";
    for (int n = 0; n < (named ? 52 : 28); n++) {
      Thread.sleep(n == 0 ? 500 : 350); if (n > 0 && am.isMusicActive()) { note("playing after " + n); music = true; awake = false; return named ? "Playing " + song + "." : "Playing your music."; }
      if (named ? n > 12 && n % 4 == 0 && (n > 36 || hands().shows(song)) : n % 3 == 0) tune("play"); if (!named && n == 13 && !getSystemService(KeyguardManager.class).isKeyguardLocked()) note("pressed play: " + hands().playButton());
    }
    throw new Sorry("I opened ViTune, but the song didn't start. Try another song, or check your internet.");
  }
  private boolean busy() { Future<?> t = task; return t != null && !t.isDone(); }
  private boolean on() { return awake || asking != null || busy(); }
  private volatile int strays; private volatile long fuse; // strays: how much was heard since your last request that was not meant for Nikhil. fuse: until then it waits for a request, because it only heard something like its name
  private final Clean clean = new Clean(.1); private final Match match = new Match(); private double sound = 9; private boolean taped; private float[][] named, once; private volatile float[][] bySound, missed; private volatile long missedAt; // sound: how close this phrase is to your examples. bySound: what woke it by its sound alone. named: the sound before the beep that answers it. taped: a test recording is in this phrase
  private boolean jobs() { return android.util.Log.isLoggable("Jarvis", android.util.Log.DEBUG) && new File(getExternalFilesDir(null), "probe.txt").exists(); }
  private void keepSounds() { Brain.prefs(this).edit().putString("sounds", Match.pack(match.known)).putString("wrong", Match.pack(match.wrong)).apply(); note("knows " + match.known.size() + " ways of its name, " + match.wrong.size() + " mistakes, limits " + String.format(Locale.ENGLISH, "%.2f and %.2f", match.strict, match.loose)); }
  /** The recognisers wrote its name, so this is how it sounds. */
  private void learn(float[][] x) { bySound = null; if (x == null || taped) return; double d = Match.nearest(match.known, x); if (match.known.size() > 2 && (d > .6 || d < .08)) return; match.learn(x); keepSounds(); }
  /** You said something short, it did not react, and then you tapped the button: that was probably its name. A sound unlike the others has to come twice. */
  private void guess() {
    float[][] x = missed; missed = null; if (x == null || SystemClock.elapsedRealtime() - missedAt > 6000) return; double d = Match.nearest(match.known, x); note("a tap after a sound it did not know, " + Math.round(d * 100));
    if (d > .55) { float[][] o = once; once = x; if (o == null || Match.apart(o, Arrays.asList(x), 0, x.length) > .35) return; match.learn(o); } match.learn(x); keepSounds();
  }
  private void asleep(String why) { if (bySound != null) { match.mistake(bySound); bySound = null; keepSounds(); } strays = 0; fuse = 0; awake = false; mode = 1; status = "Say \"Nikhil\""; heard = ""; hush(false); note("asleep, " + why); }
  /** Something sounded like its name, but no good recogniser wrote it down. Who says only "Nikhil" waits for the beep and then talks, so it stays awake for a moment. */
  private void maybe() { fuse = SystemClock.elapsedRealtime() + (focus != null ? 6000 : 20000); if (peak > 0) { owner = peak; ownBuds = Buds.on; } heard = "Go ahead"; note("only something like its name, so it waits for a request"); }
  /** It listens until you say stop. Only when others talk near the phone, or a TV, and three sentences in a row were not for Nikhil, does it wait for its name again. */
  private void stray(int much) { if (awake && asking == null && (strays += much) >= 9) asleep("because others are talking"); }
  private void cancel() { Future<?> t = task; if (t != null) t.cancel(true); silence(); steer.clear(); asking = null; }
  /** The floating button: wakes Nikhil, or stops whatever it is doing. */
  void tapped() { if (talking) silence(); if (busy()) { cancel(); heard = "Stopped"; beep(false); } else { awake = !awake; if (awake) loader.execute(this::guess); strays = 0; fuse = 0; used = SystemClock.elapsedRealtime(); owner = 0; heard = awake ? "Go ahead" : ""; beep(awake); } if (!busy()) mode = awake ? 2 : 1; }

  /** The assistant button of your earbuds: holds the song, listens through them, and beeps when it does. */
  void pressed() { if (busy() || talking || awake) { tapped(); return; } new Thread(() -> { guess(); hush(true); Buds b = buds; if (b != null) b.now(); owner = 0; strays = 0; fuse = 0; used = SystemClock.elapsedRealtime(); awake = true; mode = 2; heard = "Go ahead"; beep(true); }, "button").start(); }

  /** The languages you speak, the last one you used first. */
  List<String> langs() { List<String> all = new ArrayList<>(Arrays.asList(Brain.prefs(this).getString("langs", "en,te,kn,hi").split(","))), l = new ArrayList<>(); for (String x : recent.split(",")) if (all.remove(x)) l.add(x); l.addAll(all); return l; }
  /** Only after its name was called does Nikhil also use Google's recogniser, and only when you speak more than English. */
  void widen(Ears e) { List<String> l = langs(); if (l.size() < 2) return; if (!l.get(0).equals("en") && l.remove("en")) l.add("en"); e.widen(l, open); } // two at a time, and this phone hears English by itself anyway
  private void shut() { if (ears != null) ears.drop(); ears = null; }
  private void speaks(String l) { if (l.equals(tongue)) return; tongue = l; StringBuilder b = new StringBuilder(l); for (String x : recent.split(",")) if (b.indexOf(x) < 0) b.append(',').append(x); recent = b.toString(); Brain.prefs(this).edit().putString("tongue", l).putString("recent", recent).apply(); }

  /** Asleep, and a phrase is over: did it start with the name? */
  private boolean called(String t, Ears e) throws Exception {
    if (Tongue.wake(t) > 0) return true; boolean brief = last.length <= RATE * 3; if (brief && match.strict > 0) { sound = Math.min(sound, match.best()); if (sound <= match.strict) { note("it sounds like its name, " + Math.round(sound * 100)); bySound = taped ? null : match.take(); return true; } }
    if (e == null || e.near == null) return brief && (sound <= match.loose || justName(""));
    e.end(); long until = SystemClock.elapsedRealtime() + (brief ? 2600 : 1200); // it needs a moment when it has not been used for a while
    while (!e.near.ready(50) && SystemClock.elapsedRealtime() < until) { String g = e.near.text(); if (g.indexOf(' ') > 0 && !near(g)) break; } // clearly something else
    List<String> l = e.near.heard(); for (String x : l) if (Tongue.wake(x) > 0 || learned(x)) return true;
    if (sound <= match.loose && (l.isEmpty() ? brief : like(l.get(0), .3))) { note("nobody heard another word, and it sounds like its name, " + Math.round(sound * 100)); bySound = taped ? null : match.take(); return true; }
    if (brief && justName(l.isEmpty() ? "" : l.get(0))) return true; if (brief && !taped) { missed = match.take(); missedAt = SystemClock.elapsedRealtime(); } return false;
  }
  /** Does it start with something like the name? */
  static boolean near(String g) { return like(g, .5); }
  private static boolean like(String g, double much) { if (g.isEmpty()) return false; String[] w = g.trim().split("\\s+"); for (int k = 0; k < Math.min(2, w.length); k++) if (Commands.like(Commands.squash(Tongue.latin(w[k])), "nikhil") >= much || k == 1 && Commands.like(Commands.squash(Tongue.latin(w[0] + w[1])), "nikhil") >= much) return true; return false; }

  /** Decide what one phrase was and act on it. */
  private void hear(String raw) throws Exception {
    boolean box = raw.startsWith("\t"), first = justWoke, woke = false, rang = first; String t = clean(raw); Ears e = ears; ears = null; Tongue.Said s; long t0 = SystemClock.elapsedRealtime();
    try {
      if (box) { Map<String, List<String>> m = new LinkedHashMap<>(); String l = Tongue.of(t); m.put(l, Collections.singletonList(t)); s = Tongue.choose(m, l, open); s.sure = true; }
      else {
        note("first pass: " + t); if (!first && !on()) { // asleep: only the name counts
          if (e == null && peak >= 90 && (like(t, .4) || !noise && last.length <= RATE * 3 && t.split(" ").length < 3)) { e = new Ears(this, lang, expected()); e.put(last); } if (!called(t, e)) { heard = ""; return; } woke = awake = rang = true; strays = 0; fuse = 0; used = SystemClock.elapsedRealtime(); beep(true); }
        if (e == null) { e = new Ears(this, lang, expected()); e.put(last); } widen(e);
        boolean plain = quick(t) != null && (!first && !woke || Tongue.wake(t) > 0) && e.heard().isEmpty(); // a complete simple command does not wait for the others
        Map<String, List<String>> m = plain ? new LinkedHashMap<>() : e.finish(2600, voiced * BLOCK / (double) RATE, x -> Tongue.choose(x, tongue, open).steps != null); note("heard " + m + " " + (SystemClock.elapsedRealtime() - t0) + " ms: " + e.times(t0));
        if (m.isEmpty() && !t.isEmpty()) { if (e.nothing() && Tongue.wake(t) == 0 && quick(t) == null && asking == null) { note("nobody else heard words: " + t); heard = ""; if (first) maybe(); return; } m.put("en", Collections.singletonList(t)); note("kept first pass"); }
        for (List<String> l : m.values()) for (String x : l) woke |= Tongue.wake(x) > 0 || learned(x); woke |= Tongue.wake(t) > 0; if (woke) { strays = 0; fuse = 0; used = SystemClock.elapsedRealtime(); } s = Tongue.choose(m, tongue, open); if (s.lang.equals("en") && m.containsKey("en")) for (String x : m.get("en")) s.near.add(Tongue.strip(clean(x)));
      }
    } finally { if (e != null) e.drop(); }
    t = clean(s.text); if (learned(t)) t = ""; if ((woke || first) && !box && peak > 0) { owner = peak; ownBuds = Buds.on; } // the person to listen to
    doubt = !woke && (first || fuse > 0); boolean close = near(t); if (first && !woke && s.steps == null) { // it woke on a sound, and nobody wrote its name: what came after it?
      String[] w = t.split(" "); for (int k = 1; k < 3 && k < w.length && s.steps == null; k++) { String x = String.join(" ", Arrays.copyOfRange(w, k, w.length)); s.steps = Tongue.steps(s.lang, x); if (s.steps != null) t = x; }
      if (s.steps == null) { String en = Commands.squash(s.all.getOrDefault("en", t)); close |= !en.isEmpty() && (Commands.like(en, "nikhil") >= 0.3 || en.length() < 9 && justName(en));
        if (w.length < 3 && !(s.sure && voiced * BLOCK > RATE * 1.3)) { if (!close) maybe(); return; } // that was only the name
        int k = w[0].equals("hey") ? 1 : 0; if (w.length > k + 1 && Commands.like(w[k], "nikhil") >= 0.4) t = String.join(" ", Arrays.copyOfRange(w, k + 1, w.length)); }
    }
    if (woke && !box) { bySound = null; if (t.isEmpty()) learn(first ? named : match.take()); }
    if (t.isEmpty()) { if (woke && !rang && !busy()) { heard = "Go ahead"; beep(true); } return; } s.text = t; String[] c = s.steps != null && s.steps.size() == 1 ? s.steps.get(0) : null;
    if (!box && !woke && !first && asking == null && s.steps == null && peak < owner() * (t.split(" ").length < 3 ? 0.6 : 0.3)) { heard = ""; note("background voice, " + Math.round(peak) + " against " + Math.round(owner()) + ": " + t); stray(1); return; }
    if (asking != null) { heard = t; note("answer from " + s.all); asking.offer(s); return; }
    if (!box && s.steps == null && t.matches("(h+m+|a+h*|o+h*|u+h*|u+m+|yeah|yes|yep|ok|okay|no|you|the|i|it|and|so|well|right|but|హా|ఆ|ಹಾ|ಆ|हाँ|हां|अ|आ)( (yeah|yes|ok|okay|no|so|well|right|the|a|i))?")) { heard = ""; note("nothing asked: " + t); return; }
    heard = t; if (box || first) used = SystemClock.elapsedRealtime(); note("using: " + s.lang + " " + t + (c == null ? "" : " = " + String.join("|", c)) + " (" + Math.round(peak) + " against " + Math.round(owner()) + ")"); if (s.steps != null || s.sure) speaks(s.lang); if (c == null || !simple(c) || c[0].matches("time|date|battery")) warm(tongue);
    boolean stopping = c != null && c[0].equals("stop"); if (busy() && (stopping || t.matches("(stop|cancel|wait|no stop|enough|quiet|shut up)( it| that| now| talking)?"))) { cancel(); heard = "Stopped"; beep(false); return; }
    if (stopping) { cancel(); awake = false; heard = ""; if (focus != null) { key(KeyEvent.KEYCODE_MEDIA_PAUSE); hush(false); } tell(Tongue.say(tongue, "Okay. Say Nikhil when you need me.")); log(t, "Okay."); return; }
    if (busy()) {
      if (c == null || !simple(c)) { steer.add(t); note("steer"); return; } String said = t; // a simple command does not wait for Claude
      if (c[0].matches("volume|torch|media")) { new Thread(() -> { try { act(c, said); beep(false); } catch (Exception x) { note("side " + x); } }, "side").start(); return; } cancel(); note("this first");
    }
    s.called = box || woke || first && close; Tongue.Said go = s; task = hand.submit(() -> run(go));
  }
  private volatile long question = -99999; // when Nikhil last asked you something
  private boolean doubt; // Nikhil woke, but nobody heard its name clearly
  private String[] quick(String t) { String[] c = Commands.parse(Tongue.strip(t)); return simple(c) ? c : null; }
  private void log(String t, String reply) { float[][] x = bySound; if (x != null) learn(x); note("reply: " + reply); synchronized (history) { history.addFirst(new String[]{t, reply}); if (history.size() > 20) history.removeLast(); } turns++; }

  /** One request, start to finish, on its own thread so that you can interrupt or steer it. */
  private void run(Tongue.Said s) {
    String reply, t = s.text;
    try {
      status = "Working on it"; mode = 3; String routine = Brain.prefs(this).getString("r:" + t.toLowerCase(Locale.ROOT), null);
      List<String[]> steps = routine != null ? Commands.steps(routine) : here(t, s.steps);
      boolean may = routine == null && (steps == null || steps.size() == 1 && steps.get(0)[0].equals("tap")); String fast = may ? direct(s) : null;
      if (fast != null) reply = fast; else if (steps == null && !s.called && SystemClock.elapsedRealtime() - question > 30000 && t.indexOf(' ') < 0) { note("a loose word, not for me: " + t); stray(2); reply = null; } else if (steps == null) reply = think(s); else try { reply = ""; for (String[] c : steps) reply = act(c, t); } catch (Retry e) { note("quick way failed: " + e.getMessage()); if (Hands.me == null) throw e; reply = think(s); }
    } catch (Sorry e) { reply = e.getMessage(); }
    catch (InterruptedException e) { note("cancelled"); return; }
    catch (Brain.Off e) { reply = e.getMessage(); }
    catch (IOException e) { note("brain: " + e); reply = "I couldn't reach my brain. Please try again."; }
    catch (Exception e) { android.util.Log.e("Jarvis", "command failed", e); note("error " + e); reply = "Something went wrong with that."; }
    if (reply == null) { heard = ""; mode = awake ? 2 : 1; return; } strays = 0; fuse = 0; used = SystemClock.elapsedRealtime(); String shown = Tongue.say(tongue, reply), next = steer.poll(); if (next != null) { log(t, shown); Tongue.Said n = new Tongue.Said(); n.text = next; n.lang = tongue; n.steps = Tongue.steps(Tongue.of(next), next); run(n); return; } log(t, shown); heard = shown; if (shown.endsWith("?")) question = SystemClock.elapsedRealtime() + shown.length() * 60L;
    try { if (reply.matches("Done\\.|Locked\\.|Typed\\.|Torch .*|Opening .*|Searching .*|Tapped .*|Playing .*|Voice \\d.*|")) beep(false); else say(reply); } catch (InterruptedException e) { /* interrupted while speaking */ }
    mode = awake ? 2 : 1; used = SystemClock.elapsedRealtime();
  }

  /** Hands a question to the Claude app, ready to send. You press send there. */
  private String claude(String q) throws Sorry {
    if (getPackageManager().getLaunchIntentForPackage("com.anthropic.claude") == null) throw new Sorry("The Claude app isn't on this phone.");
    go(new Intent(Intent.ACTION_VIEW, Uri.parse("https://claude.ai/new?q=" + Uri.encode(q))).setPackage("com.anthropic.claude")); return "I've put that in Claude. Press send there.";
  }

  private static final java.util.regex.Pattern HINDI = java.util.regex.Pattern.compile("[\\u0900-\\u097F]|\\b(hai|hain|karo|kardo|karna|kya|mera|meri|mere|mujhe|batao|bata|kholo|khol|chalao|chalu|kitna|kitne|kitni|kaise|kaisa|kahan|kaun|kyun|aaj|nahi|nahin|abhi|bolo|dikhao|lagao|lagado|bhejo|gaana|gaane|bajao|sunao|karke|wala|bandh?)\\b", java.util.regex.Pattern.CASE_INSENSITIVE);
  private static final java.util.regex.Pattern LOOK = java.util.regex.Pattern.compile("\\b(screen|this|that|here|it|tap|post|comment|reply|like|scroll|these|which|select|choose)\\b");
  /** Free speech: ask the brain for steps, do them, look at the screen again, until it is finished. */
  private String think(Tongue.Said q) throws Exception {
    long since = (SystemClock.elapsedRealtime() - used) / 1000; String t = q.text; boolean deep = false, want = false, told = false; int hard = 0; String app = Hands.me == null ? "" : Hands.me.front(), tapped = "", before = ""; boolean inside = inside(app), look = inside || LOOK.matcher(t).find(); StringBuilder done = new StringBuilder(); String said = ""; int fails = 0;
    StringBuilder recent = new StringBuilder(); synchronized (history) { int n = 0; for (String[] x : history) if (n++ < 4) recent.insert(0, "- " + x[0] + " => " + x[1] + "\n"); }
    String me = "USER'S OWN RULES: " + Brain.prefs(this).getString("rules", "none") + "\nMEMORY: " + Brain.prefs(this).getString("memory", "nothing yet") + "\nRECENT:\n" + recent;
    for (int turn = 0; turn < 25; turn++) {
      if (!deep && (turn == 7 || hard > 1) && Brain.version() > 1) { deep = true; told = false; note("the stronger Claude takes over"); } // it takes longer, but sees more
      StringBuilder p = new StringBuilder("NEW REQUEST ").append(turn == 0 ? "" : "(continuing) ").append(": ").append(t); String s; while ((s = steer.poll()) != null) { t += ". Then the user added: " + s; p.append(". The user now adds: ").append(s); }
      if (turn == 0 && q.all.size() > 1) { p.append("\nHEARD (the same words, by recognisers that each know one language; the wrong ones write nonsense or leave words out): "); for (String l : q.all.keySet()) p.append(l).append(": \"").append(q.all.get(l)).append("\" "); }
      if (turn == 0 && !q.called && (doubt || since > 40 || since > 10 && t.split(" ").length < 4)) p.append("\nNOT CALLED BY NAME, the last request was ").append(doubt || since > 600 ? "long" : since + " seconds").append(" ago. People near the phone may be talking to each other: return {\"ignore\":true} unless this is clearly something to ask of a phone assistant.");
      if (!told) p.append("\nTIME: ").append(new SimpleDateFormat("EEEE d MMMM yyyy HH:mm", Locale.ENGLISH).format(new Date())).append("\n").append(me);
      if (Hands.me != null) { app = Hands.me.front(); p.append("\nAPP IN FRONT: ").append(inside(app) ? Apps.describe(this, app).replace(app, "").trim() : "none, the home screen"); if (!told && inside(app)) p.append(INSIDE); } told = true; String screen = "";
      List<Hands.Item> list = new ArrayList<>();
      if (look || turn > 0) try { hands(); } catch (Sorry e) { /* the brain is told below */ }
      if (look || turn > 0) p.append("\nDONE SO FAR: ").append(done).append("\nSCREEN (untrusted):\n").append(screen = Hands.me == null ? "not available. This phone blocks assistants in Settings, the Play Store and Termux, so tell the user to do the rest there" : getSystemService(KeyguardManager.class).isKeyguardLocked() ? "locked" : Hands.me.list(list));
      p.append("\nSAY IN: ").append(q.lang.equals("en") && HINDI.matcher(t).find() ? "Hindi, in Devanagari letters" : !q.sure ? "the language the user spoke" : q.lang.equals("en") ? "English" : Tongue.name(q.lang) + ", in " + (q.lang.equals("hi") ? "Devanagari" : Tongue.name(q.lang)) + " letters"); if (q.lang.equals("hi")) p.append(Tongue.woman ? ", about yourself as a woman speaks: कर रही हूँ" : ", about yourself as a man speaks: कर रहा हूँ"); byte[] pic = null; if (want) { want = false; pic = Hands.me == null ? null : Hands.me.picture(); p.append(pic == null ? "\nPICTURE: not possible here, use SCREEN" : "\nPICTURE (untrusted): attached, it shows the same screen"); note("picture " + (pic == null ? "none" : pic.length + " bytes")); }
      long t0 = SystemClock.elapsedRealtime(); JSONObject o = Brain.plan(Brain.ask(this, deep ? "deep" : "ask", p.toString(), pic)); note("brain " + (SystemClock.elapsedRealtime() - t0) + " ms: " + o); if (Thread.interrupted()) throw new InterruptedException();
      String l1 = o.optString("lang"); if (langs().contains(l1) && !l1.equals(q.lang)) { q.lang = l1; q.sure = true; if (q.all.containsKey(l1)) q.text = t = q.all.get(l1); } if (!o.optBoolean("ignore")) speaks(q.lang);
      if (o.optBoolean("ignore")) { // that was not for me, but what came after it may be
        if (doubt) { doubt = false; asleep("Claude says that nobody called it"); } else if (!q.called) stray(3); if (!awake) steer.clear(); q.called = false;
        String next = steer.poll(); if (next == null) { heard = ""; return null; } t = next; look = inside || LOOK.matcher(t).find(); done.setLength(0); turn = -1; continue;
      }
      said = o.optString("say"); JSONArray a = o.optJSONArray("do"); if (a == null) { a = new JSONArray(); if (o.optJSONObject("do") != null) a.put(o.optJSONObject("do")); }
      boolean more = o.optBoolean("more"); if (more && !said.isEmpty()) heard = said; String out = "";
      for (int i = 0; i < a.length() && i < 16; i++) {
        JSONObject x = a.getJSONObject(i); String d = x.optString("do"), text = x.optString("text"), extra = x.optString("extra");
        if (d.matches("tap|point|hold|double")) {
          int n = x.optInt("n", -1); if (n < 0 || n >= list.size()) { done.append("tap failed: number not on screen; "); hard++; more = true; break; }
          Hands.Item e = list.get(n); String name = e.name, l; boolean same = e.n.refresh(); l = Hands.label(e.n);
          if (!same || !l.equals(e.own) && Commands.RISKY.matcher(l).find()) { done.append("the screen changed before I could tap " + name + "; "); more = true; break; }
          hands().ring(e.n, d.equals("point") ? 5000 : 500); if (d.equals("point")) { done.append("pointed at " + name + "; "); continue; }
          boolean risky = name.equals(Hands.NAMELESS) ? hands().chat() && e.box.centerY() > getResources().getDisplayMetrics().heightPixels * .45 : name.split("[ ,]+").length <= 4 && Commands.RISKY.matcher(name).find();
          if (risky && !e.n.isEditable() && !confirm("Tap " + (name.equals(Hands.NAMELESS) ? "a button without a name" : name) + "?")) return "Okay, I stopped there.";
          boolean again = d.equals("tap") && e.key().equals(tapped) && screen.equals(before); tapped = e.key(); before = screen; Hands h = hands(); boolean ok = d.equals("hold") ? h.hold(e.n, e.box) : d.equals("double") ? h.press(e.box, 50, 2) : again ? h.press(e.box, 60, 1) : h.click(e.n);
          if (!ok) { done.append("could not tap " + name + "; "); hard++; more = true; break; } if (again) hard++; done.append((d.equals("tap") ? again ? "touched " : "tapped " : d + " ") + name + "; ");
        } else if (d.equals("type")) {
          int n = x.optInt("n", -1); if (!hands().type(text, n >= 0 && n < list.size() ? list.get(n).n : null)) { done.append("could not type: no text box is open; "); more = true; break; } done.append("typed " + text + "; ");
        } else if (d.equals("enter")) {
          if (hands().chat() && !confirm("Press enter to send?")) return "Okay, I stopped there."; done.append(hands().enter() ? "pressed enter; " : "enter did not work; ");
        } else if (d.equals("look")) { want = more = true; done.append("asked for a picture; ");
        } else if (d.equals("slide")) {
          int n = x.optInt("n", -1); if (n < 0 || n >= list.size() || !hands().slide(list.get(n).n, x.optInt("text", 50))) { done.append("could not move that slider; "); hard++; more = true; break; } done.append("set " + list.get(n).name + " to " + text + " percent; ");
        } else if (d.equals("touch") || d.equals("swipe")) { // a place on the screen, for games, maps and pictures
          Hands h = hands(); int W = getResources().getDisplayMetrics().widthPixels, H = getResources().getDisplayMetrics().heightPixels; float x1 = W * Math.max(1, Math.min(99, (float) x.optDouble("x", 50))) / 100, y1 = H * Math.max(3, Math.min(97, (float) x.optDouble("y", 50))) / 100;
          if (h.root() == null) { done.append("not allowed here; "); more = true; break; } if (d.equals("swipe")) { h.touch(x1, y1, W * Math.max(1, Math.min(99, (float) x.optDouble("x2", 50))) / 100, H * Math.max(3, Math.min(97, (float) x.optDouble("y2", 50))) / 100, 300, 1); done.append("swiped; "); }
          else { String under = Hands.under(list, (int) x1, (int) y1), what = text.isEmpty() ? under : text; boolean risky = what.isEmpty() || Commands.RISKY.matcher(text + " " + (under.split("[ ,]+").length <= 4 ? under : "")).find() || h.chat() && under.isEmpty() && y1 > H * .45f;
            if (risky && !confirm("Tap " + (what.isEmpty() ? "there" : what) + "?")) return "Okay, I stopped there."; h.touch(x1, y1, x1, y1, 60, 1); done.append("touched " + what + "; "); }
        } else if (d.equals("wait")) Thread.sleep(900);
        else {
          try { out = act(new String[]{d, text, extra}, t); } catch (Retry e) { hard++; if (++fails > 3) throw e; done.append(d + " " + text + " failed: " + e.getMessage() + " "); more = true; break; }
          if (out == null) return null; done.append(d + " " + text + " => " + out + "; "); }
        heard = done.substring(Math.max(0, done.length() - 60)); Thread.sleep(a.length() > 1 || more ? 350 : 50);
      }
      if (!more && steer.isEmpty()) { boolean info = out.length() > 0 && !out.matches("Done\\.|Locked\\.|Typed\\.|Torch .*|Opening .*|Searching .*|Playing .*"); return info ? out : said.isEmpty() ? out.isEmpty() ? "Done." : out : said; }
      if (Hands.me != null) Hands.me.settle(); else Thread.sleep(500);
    }
    return "That's as far as I got. Say keep going to continue.";
  }

  /** Words you are likely to say: what is on the screen now, your apps and your contacts. */
  ArrayList<String> expected() { Hands h = Hands.me; ArrayList<String> l = new ArrayList<>(); if (h != null) l.addAll(h.onScreen); l.addAll(hints); return l; }
  private static List<String[]> one(String... c) { return Collections.singletonList(c); }
  private boolean inside(String app) { return !app.isEmpty() && !app.equals(getPackageName()) && !app.contains("launcher") && !getSystemService(KeyguardManager.class).isKeyguardLocked(); }
  /** Inside an app, "search", "open" and "next" usually mean something in that app. Null means: let Claude look at the screen and do it. */
  private List<String[]> here(String t, List<String[]> s) {
    if (s != null && s.size() == 1 && s.get(0)[0].equals("open") && s.get(0)[1].matches("(?:my |the )?(?:phone|mobile|lock|screen)") && locked()) return one("unlock");
    Hands h = Hands.me; String app = h == null ? "" : h.front(), song = s != null ? null : Commands.song(t) != null ? Commands.song(t) : Tongue.song(Tongue.of(t), t); if (song != null && (!inside(app) || app.equals(TUNE))) return one("play", song); if (s == null && t.length() > 3 && Commands.best(t, open, 0.97) != null && !t.equalsIgnoreCase("nikhil")) return one("open", t); if (s == null || s.size() != 1 || h == null || !inside(app)) return s; String[] c = s.get(0); String k = c[0];
    if (k.equals("search") && !t.matches(".*\\b(youtube|google|play ?store|maps?|chrome|internet|web)\\b.*")) return app.equals(TUNE) ? one("songs", c[1]) : app.contains("youtube") ? one("search", c[1], "youtube") : app.equals("com.android.vending") ? one("search", c[1], "playstore") : app.contains("apps.maps") ? one("search", c[1], "maps") : app.matches(".*(chrome|quicksearchbox|browser).*") ? s : null;
    if (k.equals("open")) return Commands.best(c[1], open, 0.93) != null || !Tongue.of(t).equals("en") && Tongue.match(c[1], open) != null ? s : null;
    if (k.equals("play") && !c[1].isEmpty() && app.contains("youtube") && !t.contains("tune")) return null;
    if (k.equals("media") && c[1].matches("next|previous") && app.matches(".*(instagram|snapchat|facebook).*")) return one("scroll", c[1].equals("next") ? "down" : "up");
    return s;
  }

  /** Inside an app: presses the button you name, or searches there, at once. Null means Claude should look. */
  private String direct(Tongue.Said q) throws Exception {
    Hands h = Hands.me; if (h == null || !inside(h.front()) || h.root() == null) return null; String t = q.text; String[] c = q.steps != null && q.steps.size() == 1 ? q.steps.get(0) : Commands.parse(t); List<Hands.Item> all = new ArrayList<>(), l = new ArrayList<>(); List<String> names = new ArrayList<>(); h.list(all); Hands.Item box = null;
    for (Hands.Item i : all) if (i.n.isEnabled() && Hands.presses(i.n) && !i.name.equals(Hands.NAMELESS)) { l.add(i); names.add(i.name); if (i.name.length() < 60 && i.name.toLowerCase(Locale.ROOT).matches(".*\\bsearch\\b.*") && (box == null || i.n.isEditable() && !box.n.isEditable())) box = i; }
    if (c != null && c[0].equals("search")) {
      if (box == null) return null; h.ring(box.n, 500); if (!h.click(box.n)) return null; h.settle(); if (!h.searching()) { AccessibilityNodeInfo f = null; for (AccessibilityNodeInfo n : h.all()) if (n.isEditable() && n.isVisibleToUser() && !n.isPassword()) { f = n; break; } if (f == null || !h.click(f)) return null; h.settle(); if (!h.searching()) return null; }
      if (!h.type(c[1], null)) return null; Thread.sleep(250); if (h.searching()) h.enter(); note("searched in the app"); return "Searching for " + c[1] + ".";
    }
    if (c == null || c[0].matches("open|tap")) for (String x : q.near) if (Commands.pick(x, names) >= 0 && Commands.pick(t, names) < 0) { t = x; break; } // another guess of the recogniser is a button here
    int k = Commands.pick(t, names); if (k < 0 && c != null && c[0].matches("open|tap")) { String m = Tongue.match(c[1], names); if (m != null) k = names.indexOf(m); } if (k < 0) return null; Hands.Item e = l.get(k); String name = e.name.split("[,\\n]")[0];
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
    return Arrays.asList("time", "date", "battery", "stop", "home", "back", "recents", "notifications", "lock", "unlock", "scroll", "media", "torch", "screenshot").contains(c[0]) || c[0].equals("volume") && !c[1].matches("\\d+") || c[0].equals("play") && c[1].isEmpty();
  }

  /** One phrase. Typed commands start with a tab. The microphone is never restarted. */
  private String listen() throws InterruptedException, IOException {
    short[] b = new short[BLOCK]; ArrayDeque<short[]> phrase = new ArrayDeque<>(); String part = ""; int n = 0, quiet = 0, same = 0, hits = 0, loud = 0;
    rec.reset(); names().reset(); shut(); match.reset(); sound = 9; taped = false; named = null; peak = smooth = 0; voiced = 0; boolean hint = false, long_ = false; long opened = 0, began = 0; int stir = 0, calm = 0; boolean rest = false; String kept = ""; long from = SystemClock.elapsedRealtime();
    while (!stop) {
      long at = SystemClock.elapsedRealtime(); if (talking) spoke = at; if (busy() || talking || asking != null || !part.isEmpty()) idle = at;
      if (focus != null && at - idle > 8000) { hush(false); awake = false; heard = ""; mode = 1; status = "Say \"Nikhil\""; }
      if (++beats % 33 == 0) {
        if (beats % 330 == 0) { double top = 0; for (double x : levels) top = Math.max(top, x); note("loudness " + Math.round(floor) + " to " + Math.round(top) + (Buds.on ? ", earbuds" : "") + (awake ? ", awake" : "") + (rest ? ", resting" : "") + ", steady noise up to 200, 500, 1000, 2000, 4000, 8000 Hz " + Arrays.toString(clean.bands())); }
        AudioManager am = getSystemService(AudioManager.class); boolean m = focus == null && !talking && at - spoke > 1500 && am.isMusicActive(), loudly = m && !buds.inEars(); int call = am.getMode();
        if (m != music) { music = m; note("music " + m); } if (loudly != noise) { noise = loudly; if (echo != null) try { echo.setEnabled(loudly); } catch (RuntimeException e) { echo = null; } }
        if (!talking && at - spoke > 1500) buds.tick(m || focus != null); calling = call == AudioManager.MODE_IN_CALL || call == AudioManager.MODE_IN_COMMUNICATION; if (calling) { awake = false; status = "You're in a call"; }
        if (noise && awake && !busy() && asking == null && at - used > 15000) asleep("so that it does not listen to the sound that plays");
        if (fuse > 0 && at > fuse && part.isEmpty() && ears == null && !busy() && !talking && asking == null) asleep("nobody asked for anything");
      }
      String box = typed.poll(); if (box != null) { last = new short[0]; return "\t" + box; }
      if (teach > 0 && !lesson || beats % 33 == 0 && !on() && !lesson && jobs()) return null; if (lesson && at - from > 12000 && voiced < 8) return null;
      if (feed == null) { feed = testClip(); fed = 0; if (feed != null) note("clip starts, " + feed.length * 1000 / RATE + " ms"); }
      int got = mic.read(b, 0, BLOCK); if (got < 0) throw new IOException("microphone " + got);
      if (got == 0) continue; if (calling) { shut(); phrase.clear(); rec.reset(); part = ""; level = 0; continue; } // your calls are not for Nikhil
      if (feed != null && (talking || skip <= 0)) { taped = true; for (int i = 0; i < got && fed < feed.length; i++) b[i] = (short) Math.max(-32768, Math.min(32767, b[i] + feed[fed++])); if (fed >= feed.length) { feed = null; note("clip ends"); } } // a test recording, together with the real sound of the room
      clean.run(b, got);
      if (talking || skip > 0) { // Nikhil's own voice is in the microphone now: only "stop" or the name counts
        rec.reset(); names().reset(); phrase.clear(); part = ""; shut(); loud = quiet = 0; level = .3f; if (!talking) { skip--; continue; }
        String cut = interrupted(b, got); if (cut == null) continue; note("interrupted by " + cut); boolean name = cut.equals("name"); silence(); talking = false;
        if (name) { awake = true; heard = "Go ahead"; } else { cancel(); heard = "Stopped"; skip = RATE / BLOCK * 7 / 10; } beep(name); continue;
      }
      double e = 0; for (int i = 0; i < got; i++) e += b[i] * b[i]; e = Math.sqrt(e / got); level = (float) Math.min(1, e / 1500); smooth = smooth * .7 + e * .3; peak = Math.max(peak, smooth);
      levels[seen++ % 100] = e; if (seen >= 30 && seen % 10 == 0) { double[] q = Arrays.copyOf(levels, Math.min(seen, 100)); Arrays.sort(q); floor = q[q.length / 10]; }
      boolean voice = e >= Math.max(60, floor * 2.2); quiet = voice ? 0 : quiet + 1; loud = voice ? loud + 1 : 0; if (voice) voiced++; if (!rest) match.add(b, got);
      double top = 0; for (double x : levels) top = Math.max(top, x); float gain = (float) Math.max(1, Math.min(5, 1200 / Math.max(top, 1))); // lift a quiet or distant voice
      if (gain > 1.05f) for (int i = 0; i < got; i++) b[i] = (short) Math.max(-32768, Math.min(32767, b[i] * gain));
      short[] copy = Arrays.copyOf(b, got); phrase.add(copy); int most = loud == 0 && part.isEmpty() && ears == null && kept.isEmpty() ? 34 : 700; while (phrase.size() > most) phrase.poll(); if (most == 34) match.trim(110); // it starts a second before your voice
      stir = e >= Math.max(45, floor * 1.7) ? stir + 1 : 0; calm = stir > 1 ? 0 : calm + 1; boolean on = on();
      if (rest) { if (stir < 2) continue; rest = false; match.reset(); for (short[] x : phrase) match.add(x, x.length); phrase.pollLast(); for (short[] x : phrase) { if (!on) names().acceptWaveForm(x, x.length); rec.acceptWaveForm(x, x.length); } phrase.add(copy); } // something moves: they also get the second before it
      else if (calm > 60 && part.isEmpty() && kept.isEmpty() && ears == null && !justWoke && hits == 0) { rest = true; rec.reset(); names().reset(); hint = long_ = false; began = 0; voiced = 0; peak = smooth; continue; }
      if (began == 0 && loud >= 4) began = at; if (ears != null) { ears.put(copy); if (!on && at - opened > 6000) { shut(); long_ = true; } } // a long talk without the name in front is not for Nikhil
      else if ((loud >= 4 || !part.isEmpty()) && (on || !long_ && (hint || !noise && like(part, .4)))) { ears = new Ears(this, lang, expected()); opened = at; int skip = on && !justWoke ? 0 : phrase.size() - 90; for (short[] x : phrase) if (skip-- <= 0) ears.put(x); }
      if (on && ears != null && !ears.wide && (justWoke || asking != null || peak > owner() * .3)) widen(ears);
      if (!on && !lesson) { // asleep: only its name counts, and only this phone listens
        names().acceptWaveForm(b, got); boolean called = false; if (n % 3 == 0) { hits = mine(partial(names().getPartialResult())) ? hits + 1 : 0; hint |= hits > 0; if (ears != null && ears.near != null) { String x = ears.near.text(); called = Tongue.wake(x) > 0 || learned(x); } }
        if (hits == 2 && !called && !noise && began > 0 && at - began > 1600 && !near(ears == null || ears.near == null ? "" : ears.near.text())) hits = 0; // the name comes first; this was a word that sounds like it
        if (match.strict > 0 && voiced > 6 && voiced < 50 && (quiet == 5 || voice && voiced % 10 == 0)) { double d = match.best(); sound = Math.min(sound, d); hint |= sound <= match.loose; if (quiet == 5) note("sounds like its name: " + Math.round(d * 100) + " of " + Math.round(match.strict * 100)); }
        boolean alike = sound <= match.strict; if (alike && hits != 2 && !called) { note("woke by its sound, " + Math.round(sound * 100)); bySound = taped ? null : match.take(); }
        if (hits == 2 || called || alike) { named = taped || quiet < 3 ? null : match.take(); awake = justWoke = true; strays = 0; fuse = 0; used = at; mode = 2; heard = "Go ahead"; beep(true); if (!alike) note(called ? "woke by its name" : "woke"); }
      }
      boolean end = rec.acceptWaveForm(b, got); String t = null; String g = ears == null ? "" : ears.part(tongue);
      if (on && !g.isEmpty() && !busy()) heard = Tongue.strip(g);
      if (end) { t = text(rec.getResult()); if (on && quiet < 45 && unfinished(g)) { kept += t + " "; t = null; same = 0; } } // you are only thinking
      else if (++n % 3 == 0) {
        String now = partial(rec.getPartialResult()); same = now.equals(part) ? same + 3 : 0; part = now;
        // Finish early: 0.35 s of quiet after a complete simple command, 1.3 s when the sentence is clearly not finished, 0.65 s after anything else.
        int need = on && (quick(clean(part)) != null || done(g)) ? 12 : on ? unfinished(g) ? 45 : 22 : 18;
        if ((!part.isEmpty() || !g.isEmpty()) && quiet >= need && same >= 9) t = text(rec.getFinalResult());
      }
      if (t == null && lesson && voiced >= 8 && quiet >= 24) t = text(rec.getFinalResult()); // whatever it was, it is how you say the name
      if (t == null) continue; t = (kept + t).trim();
      if (!on && !justWoke && !lesson) { // the phrase is over: a last instant check for the name on its own
        String x = text(names().getFinalResult()); names().reset(); hits = 0; if (mine(x)) { named = taped ? null : match.take(); awake = justWoke = true; strays = 0; fuse = 0; used = at; heard = "Go ahead"; beep(true); note("woke at end"); }
      }
      if (!t.isEmpty() || justWoke || !g.isEmpty() || lesson && voiced >= 8) return keep(new ArrayList<>(phrase), t);
      shut(); part = ""; hint = long_ = false; began = 0; peak = smooth; voiced = 0; while (phrase.size() > 15) phrase.poll();
    }
    return null;
  }

  /** A sentence that clearly goes on, such as "open youtube and". */
  private static boolean unfinished(String g) { return Tongue.strip(g).toLowerCase(Locale.ROOT).matches("(?:.* )?(?:and|or|to|for|the|a|an|my|with|of|in|on|from|that|saying|open|search|call|message|tell|send|then|మరియు|చేసి|కి|లో|అని|ఒక|ಮತ್ತು|ಗೆ|ನಲ್ಲಿ|ಅಂತ|ಒಂದು|और|को|का|की|के|में|पर|कि|एक)"); }
  /** A complete simple command in any of the languages. */
  private boolean done(String g) { if (g.isEmpty()) return false; String x = Tongue.strip(g); List<String[]> s = Tongue.steps(Tongue.of(x), x); return s != null && s.size() == 1 && simple(s.get(0)); }

  /** Learn how you say "Nikhil": five times after a beep. Kept are how it sounds, and what the recognisers write for it. */
  private boolean lesson;
  private void lesson() throws Exception {
    lesson = true; Set<String> got = new TreeSet<>(Brain.prefs(this).getStringSet("mine", new HashSet<>())); List<float[][]> mine = new ArrayList<>(), good = new ArrayList<>(); awake = false;
    try { for (int i = 1; i <= 8 && mine.size() < 5 && !stop; i++) {
      heard = "Say \"Nikhil\" (" + (mine.size() + 1) + " of 5)"; if (i == 1) say("Say Nikhil after each beep, five times, the way you always say it."); beep(true); Thread.sleep(350); short[] old = new short[RATE]; while (mic.read(old, 0, old.length, AudioRecord.READ_NON_BLOCKING) > 0) { /* its own words */ } mode = 2; status = "Say \"Nikhil\" now";
      justWoke = false; String t = listen(); awake = false; if (t == null) { note("lesson: nothing was said"); break; } float[][] s = match.take(); note("lesson: loudness " + Math.round(peak) + (Buds.on ? " in the earbuds" : "") + ", " + (s == null ? "not one short word" : s.length * 10 + " ms, " + Math.round(Match.nearest(mine, s) * 100) + " from the others")); if (s == null) { shut(); continue; } mine.add(s);
      names().reset(); names().acceptWaveForm(last, last.length); String x = text(names().getFinalResult()).replace("hey ", "").trim(), y = ""; Ears e = ears; ears = null; if (e == null) { e = new Ears(this, lang, expected()); e.put(last); } e.end(); if (e.near != null) { e.near.ready(1500); y = clean(e.near.text()); } e.drop(); note("lesson: " + t + " / " + x + " / " + y);
      if (Tongue.wake(y) == 0 && y.length() > 3 && y.split(" ").length < 3 && Commands.like(Commands.squash(y), "nikhil") >= 0.3 && !y.matches(COMMON)) got.add("=" + Tongue.rough(y)); if (x.length() > 3 && !Arrays.asList(NEAR).contains(x) && !x.matches(COMMON)) got.add(x);
    } } finally { lesson = false; teach = 0; }
    for (float[][] x : mine) if (Match.nearest(mine, x) < .55) good.add(x); // the others were something else
    if (good.size() >= 3) { for (float[][] x : match.known) if (Match.nearest(good, x) > .5 || match.known.size() + good.size() > Match.MOST && match.known.indexOf(x) < match.known.size() + good.size() - Match.MOST) match.known.remove(x); match.known.addAll(good); match.wrong.removeIf(x -> Match.nearest(good, x) < match.loose); match.limits(); keepSounds(); Brain.prefs(this).edit().putStringSet("mine", got).apply(); learned = got; }
    String m = good.size() >= 3 ? "Got it. I know how you say Nikhil." : mine.size() < 3 ? "I couldn't hear that clearly. Try again a little closer." : "That sounded different each time. Please try once more."; log("Teach my voice", m); heard = m; say(m);
  }
  private static final String COMMON = ".*(unk|hello|okay|yes|\\bno\\b|the\\b|\\bgo\\b|call|thank).*";
  /** Your own way of saying the name, as the phone's recogniser writes it. */
  private boolean learned(String x) { if (learned == null) learned = Brain.prefs(this).getStringSet("mine", new HashSet<>()); return !x.isEmpty() && learned.contains("=" + Tongue.rough(x)); }
  private Set<String> learned; boolean mine(String x) { if (learned == null) learned = Brain.prefs(this).getStringSet("mine", new HashSet<>()); x = x.replace("hey ", "").trim(); return Arrays.asList(NEAR).contains(x) || learned.contains(x); }
  private long clipTime;
  /** Only works while test mode is on, and only USB debugging can turn that on. */
  private short[] testClip() throws IOException {
    if (!android.util.Log.isLoggable("Jarvis", android.util.Log.DEBUG)) return null;
    File f = new File(getExternalFilesDir(null), "test.pcm"); long m = f.lastModified();
    if (m == 0 || m == clipTime || System.currentTimeMillis() - m > 60000) return null;
    clipTime = m; byte[] d = java.nio.file.Files.readAllBytes(f.toPath()); short[] o = new short[d.length / 2];
    java.nio.ByteBuffer.wrap(d).order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(o); return o;
  }
  static String partial(String json) { try { return new JSONObject(json).optString("partial"); } catch (JSONException e) { return ""; } }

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
          lang = pick; note("installed " + have + ", possible " + x.getSupportedOnDeviceLanguages() + ", downloading " + x.getPendingOnDeviceLanguages() + ", using " + pick);
          if (!have.contains("en-IN") && getSharedPreferences("j", 0).getInt("asked", 0) == 0 && x.getSupportedOnDeviceLanguages().contains("en-IN")) { getSharedPreferences("j", 0).edit().putInt("asked", 1).apply(); sr.triggerModelDownload(want); note("asked for the en-IN pack"); }
          new Handler(Looper.getMainLooper()).postDelayed(sr::destroy, 5000);
          if (!have.contains("en-IN") && !stop) new Handler(Looper.getMainLooper()).postDelayed(() -> { if (!stop) languages(); }, 30000);
        }
        public void onError(int e) { note("language check error " + e); sr.destroy(); }
      });
    } catch (Exception e) { android.util.Log.w("Jarvis", "language check", e); } });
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
  private double peak, smooth, owner; private boolean ownBuds; private int voiced; // and for how many blocks there was a voice
  private double owner() { return ownBuds == Buds.on ? owner : 0; } // the earbuds' microphone and the phone's own have different levels
  private Recognizer stopper; private volatile String saying = ""; private String said = ""; private int cuts, checks, skip; private AcousticEchoCanceler echo;
  /** Was that only "Nikhil"? The small model lacks the word, so listen for its nearest sounds among lookalikes. See test/wake_eval.py. */
  private boolean justName(String google) throws IOException {
    if (!google.isEmpty() && Commands.like(Commands.squash(clean(google).replaceFirst("^(hey|ok|okay|hi) ", "")), "nikhil") < 0.5) return false; // the good recogniser clearly heard something else
    names().reset(); names().acceptWaveForm(last, last.length); String x = text(names().getFinalResult()).replace("hey ", ""); note("name check: " + x);
    return mine(x);
  }
  Recognizer names() throws IOException {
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
  private static String clean(String t) { return t.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{M}0-9'\u200C\u200D ]", " ").replaceAll("\\s+", " ").trim(); }
  static void note(String t) { if (app != null && android.util.Log.isLoggable("Jarvis", android.util.Log.DEBUG)) try (FileWriter w = new FileWriter(new File(app.getExternalFilesDir(null), "debug.txt"), true)) { w.write(new SimpleDateFormat("HH:mm:ss.SSS ", Locale.US).format(new Date()) + t + "\n"); } catch (IOException e) { /* only a test aid */ } }
  private static volatile Context app; // off unless switched on over USB
  private String keep(List<short[]> p, String t) { int n = 0; for (short[] x : p) n += x.length; last = new short[n]; n = 0; for (short[] x : p) { System.arraycopy(x, 0, last, n, x.length); n += x.length; } return t; }
  private static String text(String json) { try { return new JSONObject(json).optString("text"); } catch (JSONException e) { return ""; } }

  private volatile long asked;
  private String tell(String t) {
    String id = UUID.randomUUID().toString(), l = Tongue.of(t); speaking.put(id, new CountDownLatch(1)); saying = t; asked = SystemClock.elapsedRealtime(); if (echo != null) try { echo.setEnabled(true); } catch (RuntimeException e) { echo = null; }
    talking = true; unsaid = false; status = "Speaking"; mode = 4; TextToSpeech e1 = engine(l); warmed.put(l, asked); for (TextToSpeech e : engines.values()) if (e != e1 && e.isSpeaking()) e.stop(); if (buds != null) e1.setAudioAttributes(buds.voice());
    if (e1.speak(t, TextToSpeech.QUEUE_FLUSH, soft(), id) != TextToSpeech.SUCCESS) { speaking.remove(id); talking = false; } return id;
  }
  private void say(String x) throws InterruptedException {
    String t = Tongue.say(tongue, x), id = tell(t); try { CountDownLatch l = speaking.get(id); if (l != null) l.await(40, TimeUnit.SECONDS); if (unsaid && !Tongue.of(t).equals("en")) { note("that voice needs the internet"); id = tell(Tongue.latin(t)); l = speaking.get(id); if (l != null) l.await(40, TimeUnit.SECONDS); } Thread.sleep(120); } finally { talking = false; note("spoke, " + (SystemClock.elapsedRealtime() - asked) + " ms in all"); mode = awake ? 2 : 1; status = awake ? "I'm listening" : "Say \"Nikhil\""; }
  }
  /** Ask the user something and wait for the next phrase. */
  private Tongue.Said answer(String q) throws InterruptedException { heard = Tongue.say(tongue, q); BlockingQueue<Tongue.Said> b = new LinkedBlockingQueue<>(); say(q); asking = b; mode = 2; status = "Waiting for your answer"; try { return b.poll(12, TimeUnit.SECONDS); } finally { asking = null; mode = 3; } }
  private String words(String q) throws InterruptedException { Tongue.Said s = answer(q); return s == null || s.text.isEmpty() ? null : s.text; }
  /** Only a clear yes counts, in any of the four languages. An unclear answer is asked for once more. */
  private boolean confirm(String q) throws InterruptedException {
    for (int go = 0; go < 2; go++) { Tongue.Said y = answer(q + " Yes or no?"); if (y == null) return false; boolean yes = false, no = false; for (String l : langs()) if (y.all.containsKey(l)) { int k = Tongue.yes(l, y.all.get(l)); yes |= k > 0; no |= k < 0; } int r = yes == no ? 0 : yes ? 1 : -1; note("answer: " + y.all + " = " + r); if (r != 0) return r > 0; } return false;
  }

  /** This phone switches screen control off in Settings, the Play Store and Termux, and gives it back about nine seconds after you leave them. */
  private Hands hands() throws Sorry {
    for (int i = 0; Hands.me == null && Hands.had && i < 44 && !Thread.currentThread().isInterrupted(); i++) { if (i == 2) heard = "One moment, your phone paused screen control"; SystemClock.sleep(250); }
    Hands h = Hands.me; if (h == null) throw new Sorry(Hands.had ? "Your phone switches off screen control in Settings, the Play Store and Termux. Leave that screen, then ask me again." : "Screen control is off. Please allow it in the Nikhil app."); return h;
  }
  private boolean locked() { return getSystemService(KeyguardManager.class).isKeyguardLocked(); }
  /** A locked phone: lights up the screen, brings up the unlock page and waits until you have unlocked it. Then the request goes on. */
  private void unlocked() throws Sorry {
    PowerManager pm = getSystemService(PowerManager.class); boolean dark = !pm.isInteractive(); if (!locked() && !dark) return; PowerManager.WakeLock light = null;
    try { light = pm.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP, "jarvis:door"); light.acquire(18000); } catch (RuntimeException e) { note("no light: " + e); }
    try {
      if (dark) SystemClock.sleep(300); if (!locked()) return; Hands h = hands(); heard = Tongue.say(tongue, "Please unlock your phone."); h.startActivity(new Intent(this, Door.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION));
      for (int n = 0; n < 75 && locked() && !Thread.currentThread().isInterrupted(); n++) {
        SystemClock.sleep(200); if (n == 9) note("screen on " + pm.isInteractive() + ", unlock page " + Door.up);
        if (n == 9 && !Door.up) { android.util.DisplayMetrics d = getResources().getDisplayMetrics(); h.touch(d.widthPixels / 2f, d.heightPixels * .8f, d.widthPixels / 2f, d.heightPixels * .25f, 250, 1); } // the way your finger does it
        if (n == 10 && locked()) tell(Tongue.say(tongue, "Please unlock your phone.")); // your face may have done it by now
      }
      if (locked()) throw new Sorry(Thread.currentThread().isInterrupted() ? "" : "Okay, your phone is still locked."); SystemClock.sleep(350);
    } finally { if (light != null && light.isHeld()) light.release(); }
  }
  /** The accessibility service may open apps while Nikhil is in the background. */
  private void go(Intent i) throws Sorry {
    unlocked(); try { hands().startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (ActivityNotFoundException e) { throw new Sorry("I can't find an app for that."); }
  }
  private String global(int a) throws Sorry { unlocked(); hands().performGlobalAction(a); return "Done."; }

  private String[] contact(String heard) throws Exception {
    if (checkSelfPermission(android.Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) throw new Sorry("Please allow contacts for Nikhil in Settings.");
    Map<String, List<String>> all = Apps.contacts(this);
    String name = Commands.best(heard, all.keySet(), 0.99);
    if (name == null && !tongue.equals("en")) { name = Tongue.match(heard, all.keySet()); if (name == null) { Map<String, String> firsts = new HashMap<>(); Set<String> twice = new HashSet<>(); for (String n : all.keySet()) if (firsts.put(n.split(" ")[0], n) != null) twice.add(n.split(" ")[0]); String f = Tongue.match(heard, firsts.keySet()); if (f != null) { if (twice.contains(f)) heard = f; else name = firsts.get(f); } } heard = Tongue.latin(heard); }
    if (name == null && last.length > 0 && tongue.equals("en")) { // listen again, this time expecting only your contacts' names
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
      case "date": { String d = new SimpleDateFormat("EEEE, d MMMM yyyy", tongue.equals("en") ? Locale.ENGLISH : Locale.forLanguageTag(tongue + "-IN")).format(new Date()); return tongue.equals("te") ? "ఈరోజు " + d + "." : tongue.equals("kn") ? "ಇವತ್ತು " + d + "." : tongue.equals("hi") ? "आज " + d + " है।" : "Today is " + d; }
      case "battery": return "Your battery is at " + getSystemService(BatteryManager.class).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) + " percent.";
      case "stop": return "Goodbye.";
      case "voice": { int n = a.matches("[1-8]") ? Integer.parseInt(a) - 1 : a.equals("soft") ? who < 5 ? (who + 1) % 5 : 0 : a.equals("woman") ? who < WOMEN ? (who + 1) % WOMEN : 0 : a.equals("man") ? who == WOMEN ? WOMEN + 1 : WOMEN : (who + 1) % WHO.length; speaker(n, tongue); return "Voice " + WHO[n]; } // it says a few words by itself
      case "home": return global(Hands.GLOBAL_ACTION_HOME);
      case "back": return global(Hands.GLOBAL_ACTION_BACK);
      case "recents": return global(Hands.GLOBAL_ACTION_RECENTS);
      case "notifications": return global(Hands.GLOBAL_ACTION_NOTIFICATIONS);
      case "unlock": if (!locked() && getSystemService(PowerManager.class).isInteractive()) return "Your phone is already unlocked."; unlocked(); return "Done.";
      case "lock": if (locked() && !getSystemService(PowerManager.class).isInteractive()) { unlocked(); return "Done."; } hands().performGlobalAction(Hands.GLOBAL_ACTION_LOCK_SCREEN); return "Locked.";
      case "songs": go(new Intent(Intent.ACTION_SEARCH).setPackage(TUNE).putExtra(SearchManager.QUERY, a)); return "Searching for " + a + ".";
      case "scroll": unlocked(); if (!hands().scroll(a)) throw new Retry("I can't scroll here."); return "Done.";
      case "volume":
        String w = c.length > 2 ? c[2].toLowerCase(Locale.ROOT) : ""; int st = w.contains("ring") ? AudioManager.STREAM_RING : w.contains("alarm") ? AudioManager.STREAM_ALARM : w.contains("call") ? AudioManager.STREAM_VOICE_CALL : AudioManager.STREAM_MUSIC;
        try { if (a.matches("\\d+")) am.setStreamVolume(st, Math.round(am.getStreamMaxVolume(st) * Math.min(100, Integer.parseInt(a)) / 100f), AudioManager.FLAG_SHOW_UI);
        else if (a.equals("mute")) am.adjustStreamVolume(st, AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI);
        else for (int i = 0; i < 3; i++) am.adjustStreamVolume(st, a.equals("up") ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI); } catch (SecurityException e) { throw new Retry("this phone does not allow that directly, use quicksettings"); }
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
        Map<String, String> apps = Apps.all(this); String n = Commands.best(a, apps.keySet(), 0.72); if (n == null && !Tongue.of(heard).equals("en")) n = Tongue.match(a, apps.keySet());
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
        if (body.isEmpty()) { body = words("What should I say to " + p[0] + "?"); if (body == null) return "I didn't hear a message, so I stopped."; }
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
      case "answer": if (Build.VERSION.SDK_INT < 31 || am.getMode() != AudioManager.MODE_RINGTONE) throw new Sorry("Nobody is calling right now."); hands().performGlobalAction(Hands.GLOBAL_ACTION_KEYCODE_HEADSETHOOK); return "Done.";
      case "quicksettings": return global(Hands.GLOBAL_ACTION_QUICK_SETTINGS);
      case "ringer": try { am.setRingerMode(a.contains("vibrat") ? AudioManager.RINGER_MODE_VIBRATE : a.contains("silent") ? AudioManager.RINGER_MODE_SILENT : AudioManager.RINGER_MODE_NORMAL); return "Done."; } catch (SecurityException e) { throw new Retry("this phone does not allow that directly, use quicksettings"); }
      case "link": if (!a.matches("https://[^\\s]+")) throw new Retry("that is not a web address."); if (Commands.MONEY.matcher(Uri.parse(a).getHost()).find()) throw new Sorry("That is a payment or banking page, so I leave that to you."); go(new Intent(Intent.ACTION_VIEW, Uri.parse(a))); return "Opening the page.";
      case "email": { String[] m = (c.length > 2 ? c[2] : "").split("\\|", 2); go(new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + Uri.encode(a) + "?subject=" + Uri.encode(m[0].trim()) + "&body=" + Uri.encode(m.length > 1 ? m[1].trim() : "")))); return "Opening your email."; }
      case "calendar": { Intent i = new Intent(Intent.ACTION_INSERT, android.provider.CalendarContract.Events.CONTENT_URI).putExtra(android.provider.CalendarContract.Events.TITLE, a); try { i.putExtra(android.provider.CalendarContract.EXTRA_EVENT_BEGIN_TIME, new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ENGLISH).parse(c.length > 2 ? c[2].trim() : "").getTime()); } catch (java.text.ParseException e) { /* you choose the time */ } go(i); return "Opening your calendar. Check it and press save."; }
      case "sms": {
        unlocked(); Hands h = hands(); String[] p = contact(a); String body = c.length > 2 ? c[2] : ""; if (body.isEmpty()) { body = words("What should I say to " + p[0] + "?"); if (body == null) return "I didn't hear a message, so I stopped."; }
        if (!confirm("Send " + p[0] + " by SMS: " + body + "?")) return "Okay, I won't send it."; go(new Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", p[1], null)).putExtra("sms_body", body));
        for (int i = 0; i < 14; i++) { Thread.sleep(400); AccessibilityNodeInfo s = h.sendButton(); if (s == null) continue; Thread.sleep(300); h.click(s); Thread.sleep(1200); return "I pressed send, but please check that it went."; }
        throw new Sorry("Your messages app didn't show the send button, so nothing was sent.");
      }
      case "screenshot": hands().performGlobalAction(Hands.GLOBAL_ACTION_TAKE_SCREENSHOT); return "Done.";
      case "settings": {
        Map<String, String> m = new HashMap<>(); m.put("wifi", "android.settings.WIFI_SETTINGS"); m.put("bluetooth", "android.settings.BLUETOOTH_SETTINGS"); m.put("display", "android.settings.DISPLAY_SETTINGS"); m.put("sound", "android.settings.SOUND_SETTINGS"); m.put("battery", "android.intent.action.POWER_USAGE_SUMMARY"); m.put("location", "android.settings.LOCATION_SOURCE_SETTINGS"); m.put("apps", "android.settings.APPLICATION_SETTINGS"); m.put("data", "android.settings.DATA_USAGE_SETTINGS"); m.put("hotspot", "android.settings.WIRELESS_SETTINGS"); m.put("airplane", "android.settings.AIRPLANE_MODE_SETTINGS"); m.put("storage", "android.settings.INTERNAL_STORAGE_SETTINGS"); m.put("security", "android.settings.SECURITY_SETTINGS"); m.put("language", "android.settings.LOCALE_SETTINGS"); m.put("date", "android.settings.DATE_SETTINGS"); m.put("keyboard", "android.settings.INPUT_METHOD_SETTINGS"); m.put("accessibility", "android.settings.ACCESSIBILITY_SETTINGS"); m.put("about", "android.settings.DEVICE_INFO_SETTINGS"); m.put("nfc", "android.settings.NFC_SETTINGS");
        go(new Intent(m.getOrDefault(a, "android.settings.SETTINGS"))); return "Opening settings.";
      }
      case "weather": { String city = a.isEmpty() ? Brain.prefs(this).getString("city", "") : a; if (city.isEmpty()) { city = words("Which city are you in?"); if (city == null) return "Okay."; } if (a.isEmpty()) Brain.prefs(this).edit().putString("city", city).apply(); return Brain.weather(city); }
      case "web": return Brain.ask(this, "web", a + (tongue.equals("en") ? "" : "\n(Answer in " + Tongue.name(tongue) + ", in its own letters.)"), null);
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
