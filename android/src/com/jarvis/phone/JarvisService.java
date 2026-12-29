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

/** Listens, understands and acts. The sound stays in memory and is thrown away. */
public class JarvisService extends Service {
  static volatile boolean running; static volatile String status = ""; static volatile int mode, turns; static volatile float level;
  static final LinkedList<String[]> history = new LinkedList<>(); // newest first, for this talk only. Past keeps what Activity shows
  static final BlockingQueue<String> typed = new LinkedBlockingQueue<>();
  private static final int RATE = 16000, BLOCK = 480;
  private volatile boolean stop; private Thread worker; private TextToSpeech tts; private PowerManager.WakeLock wake;
  private final CountDownLatch ttsReady = new CountDownLatch(1);
  private final Map<String, CountDownLatch> speaking = new ConcurrentHashMap<>();
  private AudioRecord mic; private Model model; private short[] last = new short[0]; private volatile String lang = ""; private final ArrayList<String> hints = new ArrayList<>(); final ArrayList<String> open = new ArrayList<>(); // open: words that may leave the phone, only app names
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
  TextToSpeech engine(String l) { TextToSpeech e = engines.get(l); if (e != null) return e; synchronized (engines) { return load(l); } }
  private TextToSpeech load(String l) {
    TextToSpeech e = engines.get(l); if (e != null) return e; CountDownLatch up = new CountDownLatch(1); e = new TextToSpeech(this, k -> up.countDown()); try { up.await(4, TimeUnit.SECONDS); } catch (InterruptedException x) { Thread.currentThread().interrupt(); }
    e.setOnUtteranceProgressListener(talker); voice(e, l); engines.put(l, e); return e;
  }
  /** Who speaks. Each one has a voice in all four languages, made from the voices that are stored on the phone: those answer at once, the ones from the internet take three seconds. English and Hindi have two women, Telugu and Kannada one. */
  static final String[] WHO = {"1.  Soft and warm", "2.  Soft and slow", "3.  Soft and sweet", "4.  Soft and low", "5.  Soft and light", "6.  Clear woman", "7.  Clear man", "8.  Deep man"}; static final int WOMEN = 6; static volatile int who = 5;
  private static final String[][] CODE = {{"ena", "tee", "knc", "hia"}, {"enc", "tee", "knc", "hic"}, {"end", "teg", "knd", "hid"}, {"ene", "teg", "knd", "hie"}}; // languages as in Tongue.ALL
  private static final float[][] TONE = {{1, .94f, .95f, 1}, {0, .97f, .84f, 1}, {0, 1.12f, .92f, 1}, {1, .84f, .92f, 1}, {1, 1.03f, 1, 1}, {0, 1, 1, 0}, {2, 1, 1, 0}, {3, .9f, .96f, 0}}; // which of these, pitch, speed, and 1 for less sharpness
  static volatile float rate = 1; static volatile boolean quietly; static volatile double room = 40; // how fast it speaks, no beep after its name, and how loud the room is
  static void pace(int k) { rate = k == 0 ? .84f : k == 2 ? 1.18f : 1; }
  /** What you chose under Settings. */
  private void choices() { SharedPreferences p = Brain.prefs(this); pace(p.getInt("pace", 1)); quietly = !p.getBoolean("beep", true); Wake.sense(p.getInt("sense", 1)); only = p.getBoolean("only", true); Buds.may = p.getBoolean("budmic", true); }
  /** How many examples of your voice it has. */
  static int examples(Context c) { JarvisService s = me; return s != null && s.wakes != null ? s.wakes.known.size() : Wake.unpack(Brain.prefs(c).getString("ways2", "")).size(); }
  static void voice(TextToSpeech e, String l) {
    Voice v = null, now = null; boolean found = false; Locale at = Locale.forLanguageTag(l + "-IN"); float[] k = TONE[who]; String want = "-x-" + CODE[(int) k[0]][Math.max(0, Arrays.asList(Tongue.ALL).indexOf(l))] + "-";
    try { now = e.getVoice(); for (Voice x : e.getVoices()) if (!found && x.getLocale().equals(at) && !x.isNetworkConnectionRequired() && !x.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) && x.getName().endsWith("-local")) { found = x.getName().contains(want); if (found || v == null || x.getName().compareTo(v.getName()) < 0) v = x; } } catch (RuntimeException x) { /* the usual one then */ }
    if (v == null || (now == null || !now.getName().equals(v.getName())) && e.setVoice(v) != TextToSpeech.SUCCESS) e.setLanguage(at); e.setPitch(k[1]); e.setSpeechRate(k[2] * rate);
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
  private static boolean torch;
  private void silence() { for (TextToSpeech e : engines.values()) e.stop(); }
  @Override public int onStartCommand(Intent i, int f, int id) {
    if (i != null && "stop".equals(i.getAction())) { stopSelf(); return START_NOT_STICKY; }
    String act = i == null ? null : i.getAction(); if ("do".equals(act)) { String x = String.valueOf(i.getStringExtra("words")); if (x.equals("Torch")) { torch = !torch; x = torch ? "Torch on" : "Torch off"; } String y = x; new Handler(Looper.getMainLooper()).postDelayed(() -> typed.offer(y), running ? 0 : 1500); } else if ("talk".equals(act) && me != null) tapped(); // from the widget or the message
    if (running) return START_NOT_STICKY;
    getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("on", "Nikhil is listening", NotificationManager.IMPORTANCE_LOW));
    PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
    PendingIntent end = PendingIntent.getService(this, 0, new Intent(this, JarvisService.class).setAction("stop"), PendingIntent.FLAG_IMMUTABLE);
    startForeground(1, new Notification.Builder(this, "on").setSmallIcon(getResources().getIdentifier("i_voice", "drawable", getPackageName())).setColor(0xFFFF4FA8).setContentTitle("Nikhil is listening")
        .setContentIntent(open).addAction(new Notification.Action.Builder(null, "Talk", PendingIntent.getService(this, 1, new Intent(this, JarvisService.class).setAction("talk"), PendingIntent.FLAG_IMMUTABLE)).build()).addAction(new Notification.Action.Builder(null, "Stop", end).build()).build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
    app = getApplicationContext(); running = true; status = "Starting..."; typed.clear(); Widget.renew(this); Tile.renew(this);
    wake = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "jarvis:listen"); wake.acquire();
    Plan.renew(this); tts = new TextToSpeech(this, s -> ttsReady.countDown()); tts.setOnUtteranceProgressListener(talker); engines.put("en", tts);
    worker = new Thread(this::loop, "jarvis"); worker.start(); new Thread(() -> { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND); long t = SystemClock.elapsedRealtime(); while (!stop && hints.size() < 2) SystemClock.sleep(300); List<String> names = new ArrayList<>(this.open); int n = Guess.prepare(names); long t1 = SystemClock.elapsedRealtime(); for (int j = 0; j < 40 && !stop; j++) Guess.find(Collections.singletonMap("en", Arrays.asList("just some words " + j, "nothing that it knows")), names); note(n + " sentences to compare with, " + (t1 - t) + " ms, then " + (SystemClock.elapsedRealtime() - t1) / 40 + " ms each time"); }, "book").start(); // used often, it becomes fast
    return START_NOT_STICKY;
  }
  @Override public void onDestroy() {
    Ear.hold(this, false, false); stop = true; running = false; awake = false; hush(false); me = null; Widget.renew(this); Tile.renew(this); cancel(); hand.shutdownNow(); if (worker != null) worker.interrupt(); loader.shutdownNow(); for (TextToSpeech e : engines.values()) e.shutdown(); if (eq != null) eq.release(); if (wake != null && wake.isHeld()) wake.release();
    super.onDestroy();
  }

  private void loop() {
    try {
      File dir = new File(getFilesDir(), "model"), ok = new File(getFilesDir(), "model.ok");
      if (!ok.exists()) { status = "Setting up speech. This happens once."; copy("model", dir); ok.createNewFile(); }
      model = new Model(dir.getPath()); choices();
      voice = new Talk(asset("ear/voice.onnx")); wakes = new Wake(asset("ear/name.onnx"), asset("ear/look.bin")); wakes.known.addAll(Wake.unpack(Brain.prefs(this).getString("ways2", ""))); wakes.ready();
      loader.execute(() -> { String s = Brain.prefs(this).getString("unlocks", ""); if (!s.isEmpty()) try { unlockWays(Wake.unpack(s)); note("knows your unlock: " + wholeOnes(false) + ", in the earbuds " + wholeOnes(true)); } catch (IOException | RuntimeException | LinkageError e) { note("no examples of your unlock: " + e); } });
      loader.execute(() -> { try { long t = SystemClock.elapsedRealtime(); Who w = new Who(asset("ear/who.onnx")); w.unpackAll(Brain.prefs(this).getString("voice", "")); w.unpackKeys(Brain.prefs(this).getString("keys", "")); whose = w; note("voice check ready, " + (SystemClock.elapsedRealtime() - t) + " ms, knows you: " + w.knows(false) + ", in the earbuds: " + w.knows(true) + ", for the lock: " + w.keys(false) + " and " + w.keys(true)); } catch (IOException | RuntimeException | LinkageError e) { note("no voice check: " + e); } });
      mic = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, RATE * 16);
      ttsReady.await(8, TimeUnit.SECONDS); int old = Brain.prefs(this).getInt("who", 0); who = Math.min(WHO.length - 1, Brain.prefs(this).getInt("speaker", old == 1 ? 0 : old > 1 ? old + 4 : 5)); Tongue.woman = who < WOMEN; tongue = Brain.prefs(this).getString("tongue", "en"); recent = Brain.prefs(this).getString("recent", tongue + ",en,te,kn,hi"); voice(tts, "en"); for (String x : langs()) if (!x.equals("en")) { warm(x); break; }
      open.add("Nikhil"); open.addAll(Apps.all(this).keySet()); hints.addAll(open); exactly.clear();
      if (checkSelfPermission(android.Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) for (String n : Apps.contacts(this).keySet()) if (hints.size() < 400) hints.add(n);
      hand.submit(() -> Brain.start(this)); if (AcousticEchoCanceler.isAvailable()) echo = AcousticEchoCanceler.create(mic.getAudioSessionId()); note("echo canceller " + (echo != null)); mic.startRecording(); if (mic.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) throw new IOException("microphone did not start");
      Ear.hold(this, false, true); languages(); buds = new Buds(this, mic); me = this; loader.execute(() -> tell(Tongue.say(tongue, "Nikhil is ready."))); // it listens already while it says so
      int slips = 0; long slipped = 0; while (!stop) try {
        if (teach > 0) { if (teach > 1) unlocking(teach == 3); else lesson(); continue; } if (jobs()) { File r = new File(getExternalFilesDir(null), "read.txt"); if (r.exists()) { reading(r); continue; } File f = new File(getExternalFilesDir(null), "probe.txt"); String one = new String(java.nio.file.Files.readAllBytes(f.toPath()), "UTF-8").trim(); if (one.startsWith("type|")) { f.delete(); typed.offer(one.substring(5)); continue; } if (one.startsWith("trace|")) { f.delete(); Ear.trace = one.endsWith("1"); note("trace " + Ear.trace); continue; } if (one.startsWith("cloud|")) { f.delete(); Brain.prefs(this).edit().putBoolean("cloud", one.endsWith("1")).apply(); note("Google helps: " + cloud(this) + ", " + langs()); continue; } if (one.startsWith("unset|")) { f.delete(); Brain.prefs(this).edit().remove(one.substring(6)).apply(); note("unset " + one.substring(6)); continue; } short[] air = new short[RATE * 6]; mic.read(air, 0, air.length); try { Probe.run(this, tts, speaking, f, air); } finally { f.delete(); } continue; }
        if (!busy()) { status = awake ? "I'm listening" : "Say \"Nikhil\""; mode = awake ? 2 : 1; }
        justWoke = false; String t = listen(); if (stop) break; if (t == null) continue;
        hear(t);
      } catch (RuntimeException e) { // one odd thing must not switch Nikhil off
        android.util.Log.e("Jarvis", "slipped", e); note("slipped: " + e); long now = SystemClock.elapsedRealtime(); slips = now - slipped > 60000 ? 1 : slips + 1; slipped = now; if (stop || slips > 6) throw e; shut(); held = null; Thread.sleep(150);
      }
    } catch (InterruptedException e) { // stopped
    } catch (Exception | LinkageError e) { android.util.Log.e("Jarvis", "stopped", e); stopSelf(); }
    finally { cancel(); shut(); if (buds != null) buds.close(); if (mic != null) mic.release(); if (wakes != null) wakes.close(); if (voice != null) voice.close(); Who w = whose; whose = null; if (w != null) w.close(); if (names != null) names.close(); if (stopper != null) stopper.close(); if (echo != null) echo.release(); if (model != null) model.close(); tones.release(); if (inCall != null) inCall.release(); }
  }
  static volatile boolean awake; static volatile String heard = ""; static volatile int teach /* 1: its name, 2: your "unlock", 3: the same right after the phone itself asked for your finger or PIN */; static volatile JarvisService me;
  private volatile boolean talking; private boolean justWoke; private final ToneGenerator tones = new ToneGenerator(AudioManager.STREAM_MUSIC, 80); private short[] feed; private int fed;
  private final double[] levels = new double[100]; private int seen; private double floor = 40; private Ears ears; private volatile boolean noise, calling; private volatile long used; private ToneGenerator inCall; // noise: sound from the phone's own speaker
  private final ExecutorService hand = Executors.newSingleThreadExecutor(); private volatile Future<?> task; private volatile BlockingQueue<Tongue.Said> asking; private final BlockingQueue<String> steer = new LinkedBlockingQueue<>();
  private void beep(boolean wake) { if (wake) hush(true); if (wake && quietly && !lesson) return; if (Buds.on && inCall == null) inCall = new ToneGenerator(AudioManager.STREAM_VOICE_CALL, 80); rang = SystemClock.elapsedRealtime(); (Buds.on ? inCall : tones).startTone(wake ? ToneGenerator.TONE_PROP_BEEP2 : ToneGenerator.TONE_PROP_ACK, 150); }
  private static final String TUNE = "app.vitune.android"; private AudioFocusRequest focus; private volatile boolean music; private volatile long idle, spoke, rang; private int beats; // rang: its own last beep
  /** Holds the music while you talk to Nikhil and lets it carry on afterwards. */
  private synchronized void hush(boolean on) {
    AudioManager am = getSystemService(AudioManager.class);
    if (!on) { if (focus != null) { if (buds != null) buds.song(); am.abandonAudioFocusRequest(focus); focus = null; note("music let go"); } return; }
    if (focus != null || talking || SystemClock.elapsedRealtime() - spoke < 1500 || !am.isMusicActive()) return;
    focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).build()).setOnAudioFocusChangeListener(k -> { if (k == AudioManager.AUDIOFOCUS_LOSS) new Thread(() -> { note("another app plays now"); hush(false); }, "focus").start(); }).build(); am.requestAudioFocus(focus); idle = SystemClock.elapsedRealtime(); note("music held");
  }
  private void key(int k) { AudioManager am = getSystemService(AudioManager.class); am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, k)); am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, k)); }
  /** ViTune's own signals: play, pause, next, previous, like, loop. */
  void tune(String what) { sendBroadcast(new Intent(TUNE + "." + what).setPackage(TUNE)); }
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
  private final Clean clean = new Clean(.1); private Wake wakes; private Talk voice; private boolean taped, rung, tuned; private int deaf; private float lift = 1; private long blocks, almost; private volatile float[][] missed; private volatile long missedAt; private Map<String, List<String>> ready; // wakes: knows how you say the name. rung: it has beeped for this phrase. tuned: wakes has heard the last second. deaf: its own beep is still in the room. almost: when something nearly was its name. missed: a sound it did not react to. ready: a complete command, heard before the end. taped: a test recording is in this phrase
  /** Only in test mode: understand everything, carry out nothing. The file "sleep" sends Nikhil to sleep between two tests. */
  private volatile boolean dry; private void rehearsal() { if (!android.util.Log.isLoggable("Jarvis", android.util.Log.DEBUG)) { dry = false; return; } File d = getExternalFilesDir(null), z = new File(d, "sleep"); dry = flag(this, "dry"); if (z.exists()) { z.delete(); asleep("for the next test"); } }
  private boolean typing() { try { return new String(java.nio.file.Files.readAllBytes(new File(getExternalFilesDir(null), "probe.txt").toPath()), "UTF-8").startsWith("type|"); } catch (IOException e) { return false; } }
  private boolean jobs() { return android.util.Log.isLoggable("Jarvis", android.util.Log.DEBUG) && (new File(getExternalFilesDir(null), "probe.txt").exists() || new File(getExternalFilesDir(null), "read.txt").exists()); }
  /** Whose voice is that? whom: 0 nobody knows yet, 1 it is you, 2 somebody else called Nikhil, so everybody may talk to it. near: how much the last sound like the name was in your voice, -1 unknown. strangeAt: when somebody else talked near the phone. */
  private volatile boolean trusted; private volatile Who whose; static volatile boolean only = true; private volatile int whom; private double near = -1, nearLow = 9; private volatile long strangeAt = -99999; private int followed;
  private boolean knowsYou() { Who w = whose; return only && w != null && w.knows(Buds.on); }
  /** You want it to forget how you sound. The PIN goes too, because only your voice may use it. */
  static void forgetVoice(Context c) { JarvisService s = me; Who w = s == null ? null : s.whose; if (w != null) w.forget(); Wake u = s == null ? null : s.unlocks; if (u != null) { u.known.clear(); u.ready(); s.whole.known.clear(); s.whole.ready(); } Brain.prefs(c).edit().remove("voice").remove("keys").remove("unlocks").apply(); Latch.forget(c); }
  static void forgetKeys(Context c) { JarvisService s = me; Who w = s == null ? null : s.whose; if (w != null) w.forgetKeys(); Brain.prefs(c).edit().remove("keys").apply(); }
  /** How often you opened the phone yourself after asking for it. Two times are enough. */
  static int keys(boolean buds) { JarvisService s = me; Who w = s == null ? null : s.whose; return w == null ? 0 : w.keys(buds); }
  static boolean voiceKnown(boolean buds) { JarvisService s = me; Who w = s == null ? null : s.whose; return w != null && w.knows(buds); }
  private void freshName() { wakes.fresh(); whole.fresh(); near = -1; nearLow = 9; }
  /** Your whole "Nikhil, unlock", compared while the name is listened for, with the same steps. Only on a locked phone. */
  private final Wake whole = new Wake(); private static final double WHOLE = .4; private int voiceAt, least = 8; private int[] voiceSpan; // voiceSpan: where the voice was in the last phrase, or null. least: how long a phrase has to be in a lesson, in blocks. A shorter one is a noise, and it goes on listening without another beep
  private void also(int n) { if (n == 0 || whole.known.size() < 3 || !Tongue.locked) return; List<float[]> s = wakes.steps; for (int i = Math.max(0, s.size() - n); i < s.size(); i++) whole.hear(s.get(i)); whole.steps.clear(); }
  /** What was said lately while the phone was locked: its voice, never its sound. */
  private static final class Mark { final float[] print; final boolean buds; final long at = SystemClock.elapsedRealtime(); Mark(float[] p, boolean b) { print = p; buds = b; } }
  private final List<Mark> marks = new ArrayList<>(); private volatile boolean knowsNow; private volatile short[] nameSound = new short[0]; private volatile long nameAt = -99999; private volatile boolean nameBuds; // how you just said its name
  private double nearLock; private long wantAt; private int wants; // nearLock: how much like yours the last voice was. wants: see Who.doubt
  /** Was that you? Asked for each sentence while the phone is locked and Nikhil may type the PIN. */
  private boolean surely(Who w) {
    long t = SystemClock.elapsedRealtime(); boolean b = Buds.on, both = nameSound != last && nameSound.length > 0 && nameBuds == b && t - nameAt < 15000; float[] p = both ? w.whole(nameSound, last) : w.whole(last); double k = w.key(p, b), v = w.taught(p, b); nearLock = Math.max(k, v); synchronized (marks) { marks.removeIf(m -> t - m.at > 40000); if (p != null && !taped) marks.add(new Mark(p, b)); }
    note("your voice for the lock: " + Math.round(k * 100) + " with " + w.keys(b) + " examples" + (both ? ", with the name" : "") + ", like the one you taught " + (p == null ? "-" : Math.round(w.taught(p, false) * 100) + (b ? ", in the earbuds " + Math.round(v * 100) : "")) + ", " + (SystemClock.elapsedRealtime() - t) + " ms"); return k >= Who.OPEN || v >= Latch.SURE;
  }
  /** You opened the phone yourself right after you asked for it, so those sentences were yours. */
  private void yours() {
    Who w = whose; if (w == null || !Latch.has(this)) return; long t = SystemClock.elapsedRealtime(); int p = w.keys(false), b = w.keys(true), n = 0; synchronized (marks) { for (Mark m : marks) if (t - m.at < 40000 && w.remember(m.print, m.buds)) n++; note(n + " of " + marks.size() + " sentences were surely yours"); marks.clear(); } if (n == 0) return;
    Brain.prefs(this).edit().putString("keys", w.packKeys()).apply(); knowsNow = p < 2 && w.keys(false) > 1 || b < 2 && w.keys(true) > 1; note("knows you for the lock: " + w.keys(false) + ", in the earbuds: " + w.keys(true));
  }
  private void keepVoice() { Who w = whose; if (w != null) Brain.prefs(this).edit().putString("voice", w.pack()).apply(); }
  /** Learns whose voice it is, from the same recordings as the name, or from more. */
  String voiceOf(List<short[]> l, List<Boolean> buds) { Who w = whose; if (w == null) return "not ready"; int[] n = new int[2]; for (int k = 0; k < 2; k++) { List<short[]> x = new ArrayList<>(); for (int i = 0; i < l.size(); i++) if (buds.get(i) == (k == 1)) x.add(l.get(i)); if (x.size() > 2) n[k] = w.learn(x, k == 1); } keepVoice(); String t = "your voice from " + n[0] + " recordings, and " + n[1] + " in the earbuds"; note(t); return t; }
  /** How many seconds you talked in this phrase. Next to a fan or a TV the loudness does not tell, but your voice does. */
  private boolean unsure; // perhaps your voice, perhaps somebody else's
  private double spoken() { double t = voiced * BLOCK / (double) RATE; Who w = whose; return w != null && whom == 1 && w.first > 0 ? Math.min(t, (w.last - w.first) / 1000. + .4) : t; }
  private byte[] asset(String n) throws IOException { try (InputStream i = getAssets().open(n)) { return i.readAllBytes(); } }
  private void keepWays() { Brain.prefs(this).edit().putString("ways2", Wake.pack(wakes.known)).apply(); note("knows " + wakes.known.size() + " ways of its name"); }
  /** Something was your name for sure, but sounded a little different from the examples: one more example. */
  private void learn(float[][] x) { if (x == null || wakes.known.size() < 3) return; int own = 0; Wake.Example old = null; for (Wake.Example e : wakes.known) if (e.found) { own++; if (old == null) old = e; } if (own > 5) wakes.known.remove(old); Wake.Example e = new Wake.Example(); e.found = true; e.buds = Buds.on; e.looks.add(x); wakes.known.add(e); wakes.ready(); keepWays(); }
  /** You said something short, it did not react, and then you tapped the button: that was probably its name. */
  private void guess() { float[][] x = missed; missed = null; if (x == null || SystemClock.elapsedRealtime() - missedAt > 6000) return; note("a tap after a sound it did not know"); learn(x); }
  private void asleep(String why) { if (Hands.me != null && Hands.me.marks.on()) Hands.me.marks.hide(); whom = 0; strays = 0; fuse = 0; awake = false; mode = 1; status = "Say \"Nikhil\""; heard = ""; hush(false); note("asleep, " + why); }
  /** Something sounded like its name, but no good recogniser wrote it down. Who says only "Nikhil" waits for the beep and then talks, so it stays awake for a moment. */
  private void maybe() { fuse = SystemClock.elapsedRealtime() + (focus != null ? 6000 : 20000); if (peak > 0) { owner = peak; ownBuds = Buds.on; } heard = "Go ahead"; note("only something like its name, so it waits for a request"); }
  /** It listens until you say stop. Only when others talk near the phone, or a TV, and three sentences in a row were not for Nikhil, does it wait for its name again. */
  private void stray(int much) { if (awake && asking == null && (strays += much) >= 9) asleep("because others are talking"); }
  private void cancel() { Future<?> t = task; if (t != null) t.cancel(true); silence(); steer.clear(); asking = null; }
  /** The floating button: wakes Nikhil, or stops whatever it is doing. */
  void tapped() { if (reads) { taps++; return; } if (talking) silence(); if (busy()) { cancel(); heard = "Stopped"; beep(false); } else { awake = !awake; if (awake) loader.execute(this::guess); whom = 0; strays = 0; fuse = 0; used = SystemClock.elapsedRealtime(); owner = 0; heard = awake ? "Go ahead" : ""; beep(awake); } if (!busy()) mode = awake ? 2 : 1; }

  /** The assistant button of your earbuds: holds the song, listens through them, and beeps when it does. */
  void pressed() { if (busy() || talking || awake) { tapped(); return; } new Thread(() -> { guess(); hush(true); Buds b = buds; if (b != null) b.now(); owner = 0; whom = 0; strays = 0; fuse = 0; used = SystemClock.elapsedRealtime(); awake = true; mode = 2; heard = "Go ahead"; beep(true); }, "button").start(); }

  /** The languages you speak, the last one you used first. */
  List<String> langs() { List<String> all = new ArrayList<>(Arrays.asList(Brain.prefs(this).getString("langs", "en,te,kn,hi").split(","))), l = new ArrayList<>(); for (String x : recent.split(",")) if (all.remove(x)) l.add(x); l.addAll(all); return l; }
  /** May Google's recogniser help? Telugu, Kannada and Hindi need it. With English alone you choose, under My languages. */
  static boolean cloud(Context c) { return Brain.prefs(c).getString("langs", "en,te,kn,hi").contains(",") || Brain.prefs(c).getBoolean("cloud", false); }
  /** Only after its name was called does Nikhil also use Google's recogniser. */
  void widen(Ears e) { if (!cloud(this)) return; List<String> l = langs(); if (!l.get(0).equals("en") && l.remove("en")) l.add("en"); e.widen(l, open); } // two at a time, and this phone hears English by itself anyway
  private void shut() { if (ears != null) ears.drop(); ears = null; }
  private void speaks(String l) { if (l.equals(tongue)) return; tongue = l; StringBuilder b = new StringBuilder(l); for (String x : recent.split(",")) if (b.indexOf(x) < 0) b.append(',').append(x); recent = b.toString(); Brain.prefs(this).edit().putString("tongue", l).putString("recent", recent).apply(); }

  /** Asleep, and a phrase with something like the name is over: what does the phone's own recogniser say? */
  private boolean weak; // it only sounded like the name, nobody wrote it down
  private boolean called(Ears e) throws Exception {
    boolean brief = last.length <= RATE * 3, taught = wakes.known.size() > 2, you = near >= Who.YOU, other = near >= 0 && near < .2; double low = wakes.low, more = you ? .06 : other ? -.06 : 0; weak = false; if (Tongue.locked && brief && low <= .55 && unlockLike(last) <= .36) return true; if (e == null || e.near == null) return brief && justName("") && (!taught || low <= .5 + more);
    e.end(); long until = SystemClock.elapsedRealtime() + (brief ? 2000 : 1000); while (!e.near.ready(40) && SystemClock.elapsedRealtime() < until) { String g = e.near.text(); if (g.indexOf(' ') > 0 && !near(g)) break; } // clearly something else
    List<String> l = e.near.heard(); for (String x : l) if ((Tongue.wake(x) > 0 || learned(x)) && (!taught || low <= (x.toLowerCase(Locale.ROOT).matches(".*\\bnikh?il+\\b.*") ? .72 : .54 + more))) { if (!taped && low > .2 && low < .55) learn(wakes.take()); return true; }
    if (low <= (near >= 0 && near < .15 ? .28 : other ? .37 : you ? .5 : Math.min(.4, Wake.LOOSE)) && (voiced > 9 || low <= .3) && (l.isEmpty() ? brief : like(l.get(0), .3))) { weak = true; note("nobody heard another word, and it sounds like its name, " + Math.round(low * 100)); return true; }
    return brief && (!taught || low <= .5 + more) && justName(l.isEmpty() ? "" : l.get(0));
  }
  /** Does it start with something like the name? */
  static boolean near(String g) { return like(g, .5); }
  private static boolean like(String g, double much) { if (g.isEmpty()) return false; String[] w = g.trim().split("\\s+"); for (int k = 0; k < Math.min(2, w.length); k++) if (Commands.like(Commands.squash(Tongue.latin(w[k])), "nikhil") >= much || k == 1 && Commands.like(Commands.squash(Tongue.latin(w[0] + w[1])), "nikhil") >= much) return true; return false; }

  /** What it understood before this, or null. */
  String before() { synchronized (history) { return history.isEmpty() ? null : history.getFirst()[0]; } }
  /** Words that are written down exactly: typed, or corrected by you. */
  private Tongue.Said exact(String t) { String l = Tongue.of(t); Map<String, List<String>> m = new LinkedHashMap<>(); m.put(l, Collections.singletonList(t)); Tongue.Said s = Tongue.choose(m, l, open); s.sure = true; return s; }
  /** You corrected these words before, or you are doing it now: "no, I said open the camera". */
  private Tongue.Said corrected(Tongue.Said s, String t, boolean box) {
    String x = box ? null : Past.meant(this, t); if (!box && x == null && s.steps == null) for (String y : s.all.values()) if (x == null) x = Past.meant(this, clean(y)); if (x != null) { note("you meant: " + x); return exact(clean(x)); }
    x = Tongue.iSaid(t); if (x == null || SystemClock.elapsedRealtime() - used > 90000) return null; String old; synchronized (history) { old = history.isEmpty() ? null : history.getFirst()[0]; } if (old == null) return null;
    if (Tongue.steps(Tongue.of(old), old) == null || Commands.like(Commands.squash(Tongue.latin(old)), Commands.squash(Tongue.latin(x))) > .45) Past.fix(this, old, x); if (busy()) cancel(); return exact(x); // another wish is no correction
  }

  private long pardon, blankSince; private int blanks; // pardon: when it last asked you to say it again. blanks: phrases without a word since then
  /** Decide what one phrase was and act on it. */
  private void hear(String raw) throws Exception {
    boolean box = raw.startsWith("\t"), first = justWoke, woke = false, beeped = first && rung; String t = clean(box && raw.matches("(?is).*\\b(add|put|list|buy)\\b.*") ? raw.replaceAll(",\\s*(?:and\\s)?", " and ") : raw); Map<String, List<String>> quick = ready; ready = null; Ears e = ears; ears = null; Tongue.Said s; Map<String, List<String>> wrote = null; long t0 = SystemClock.elapsedRealtime();
    try {
      if (box) s = exact(t);
      else {
        if (!first && !on()) { if (!called(e)) { heard = ""; return; } woke = awake = beeped = true; strays = 0; fuse = 0; almost = 0; used = SystemClock.elapsedRealtime(); if (weak) fuse = used + 20000; note("its name after all"); beep(true); } // asleep: only the name counts
        if (quick == null) { if (e == null) { e = new Ears(this, lang, expected()); e.put(lifted(last, last.length)); } e.first = first; widen(e); }
        if (first) { nameSound = last; nameAt = t0; nameBuds = Buds.on; } boolean lock = asking == null && !busy() && locked(); if (lock) { if (nameSound != last && t0 - nameAt < 15000) trace(nameSound, "n"); trace(last, "u"); }
        if (quick == null && voiced < 90 && asking == null && !busy()) { boolean nothing = e.heard().isEmpty() || !known(said(e.heard(), first)); double u = lock || e.heard().isEmpty() ? unlockLike(last) : 9; if (lock && u <= .36 || nothing && (u <= .4 || lock && voiced < 70 && opens(last))) quick = unlock(); }
        Map<String, List<String>> m = quick != null ? quick : e.finish(2600, spoken(), x -> known(said(x, first)) && !Tongue.shaky(said(x, first)) && !Ears.thin(said(x, first), spoken()), open); note("heard " + m + " " + (SystemClock.elapsedRealtime() - t0) + " ms: " + (e == null ? "its sound" : e.times(t0)));
        if (m.isEmpty()) { if (!taped) trace(last, "x");
          heard = ""; long now = SystemClock.elapsedRealtime(); if (blankSince != used) { blankSince = used; blanks = 0; } if (first) { if (!beeped) beep(true); maybe(); }
          else if (asking == null && ++blanks > 3 && now - used > 60000 && !busy() && Bell.now == null) asleep("nobody could be understood for a minute"); // a street, a kitchen or people talking to each other
          else if (asking == null && whom == 1 && knowsYou() && voiced * BLOCK > RATE * 1.1 && pardon <= used && now - pardon > 30000 && !busy() && Bell.now == null) { pardon = now; note("your voice, but no words: asks again"); tell(again()); } // silence would leave you guessing
          return;
        }
        boolean named = false; for (List<String> l : m.values()) for (String x : l) named |= Tongue.wake(x) > 0 || learned(x); if (named || woke && !weak) { strays = 0; fuse = 0; used = SystemClock.elapsedRealtime(); } woke |= named; wrote = m; s = Tongue.choose(m, tongue, open, first || woke); if (s.lang.equals("en") && m.containsKey("en")) for (String x : m.get("en")) s.near.add(Tongue.strip(clean(x)));
      }
    } finally { if (e != null) e.drop(); }
    t = clean(s.text); if (asking == null && !t.isEmpty()) { Tongue.Said y = corrected(s, t, box); if (y != null) { y.near.clear(); s = y; t = clean(s.text); } else if (!box && wrote != null) { long t1 = SystemClock.elapsedRealtime(); Guess.Hit g = Guess.use(s, wrote, open, first || woke); if (g != null) { note("sounds like " + g + ", " + (SystemClock.elapsedRealtime() - t1) + " ms"); t = clean(s.text); } } } if (learned(t)) t = ""; if ((woke || first) && !box && peak > 0) { owner = peak; ownBuds = Buds.on; } // the person to listen to
    doubt = !woke && (first || fuse > 0); boolean close = near(t); if (first && !woke && s.steps == null) { // it woke on a sound, and nobody wrote its name: what came after it?
      String[] w = t.split(" "); for (int k = 1; k < 3 && k < w.length && s.steps == null; k++) { String x = String.join(" ", Arrays.copyOfRange(w, k, w.length)); s.steps = Tongue.steps(s.lang, x); if (s.steps != null) t = x; }
      if (s.steps == null) { String en = Commands.squash(s.all.getOrDefault("en", t)); close |= !en.isEmpty() && (Commands.like(en, "nikhil") >= 0.3 || en.length() < 9 && justName(en));
        if (w.length < 3 && !(s.sure && voiced * BLOCK > RATE * 1.3)) { if (!beeped) beep(true); if (!close) maybe(); return; } // that was only the name
        int k = w[0].equals("hey") ? 1 : 0; if (w.length > k + 1 && Commands.like(w[k], "nikhil") >= 0.4) t = String.join(" ", Arrays.copyOfRange(w, k + 1, w.length)); }
    }
    String half = held; held = null; if (half != null && asking == null && !t.isEmpty()) { String x = half + " " + t; List<String[]> c = Tongue.steps(s.lang, x); if (c != null || s.steps == null) { t = x; s.steps = c; s.sure = true; note("together: " + x); } }
    if (!box && asking == null && s.steps == null && !busy() && Tongue.half(t)) { held = t; heldUntil = SystemClock.elapsedRealtime() + 4000; heard = t + " \u2026"; note("waits for the rest of: " + t); if (woke || first) used = SystemClock.elapsedRealtime(); return; }
    if (t.isEmpty()) { if ((woke || first) && !beeped && !busy()) { heard = "Go ahead"; beep(true); } return; } s.text = t; String[] c = s.steps != null && s.steps.size() == 1 ? s.steps.get(0) : null;
    if (!box && !woke && !first && asking == null && s.steps == null && !(whom == 1 && knowsYou() && whose.first > 0) && peak < owner() * (t.split(" ").length < 3 ? 0.6 : 0.3)) { heard = ""; note("background voice, " + Math.round(peak) + " against " + Math.round(owner()) + ": " + t); stray(1); return; }
    if (unsure && !box && !woke && asking == null && s.steps == null) { heard = ""; strangeAt = SystemClock.elapsedRealtime(); note("not your voice, and nothing to do: " + t); return; }
    if (Bell.now != null && asking == null) { List<String> all = new ArrayList<>(s.all.values()); all.add(t); int k = Tongue.bell(all, Bell.nap()); if (k >= 0) { boolean b = belled; belled = false; Bell.stop(this, k); heard = k > 0 ? "Snoozed" : "Stopped"; beep(false); if (b) asleep("the bell is over"); return; } }
    if (asking != null) { heard = t; note("answer from " + s.all); asking.offer(s); return; }
    if (!box && s.steps == null && t.matches("(h+m+|a+h*|o+h*|u+h*|u+m+|yeah|yes|yep|ok|okay|no|you|the|i|it|and|so|well|right|but|హా|ఆ|ಹಾ|ಆ|हाँ|हां|अ|आ)( (yeah|yes|ok|okay|no|so|well|right|the|a|i))?")) { heard = ""; note("nothing asked: " + t); return; }
    heard = t; if (box || first) used = SystemClock.elapsedRealtime(); note("using: " + s.lang + " " + t + (c == null ? "" : " = " + String.join("|", c)) + " (" + Math.round(peak) + " against " + Math.round(owner()) + ")"); if (s.steps != null || s.sure) speaks(s.lang); Who w0 = whose; boolean shut = !box && (!taped || still(this)) && w0 != null && locked() && Latch.has(this); trusted = shut && surely(w0);
    if (shut && !trusted && c != null && c[0].equals("unlock") && w0.keys(Buds.on) > 1) {
      long now = SystemClock.elapsedRealtime(); wants = Who.doubt(nearLock, now - wantAt < 30000 ? wants : 0); wantAt = now; nameSound = new short[0]; note("not sure that was you, " + Math.round(nearLock * 100) + ": " + (wants > 2 ? "the lock page" : wants > 1 ? "only a beep" : "nothing"));
      if (wants < 2) { heard = ""; if (first || woke) asleep("somebody else asked for the lock"); else stray(3); return; } // others talk next to the phone: it stays dark
      if (wants < 3) { heard = "Go ahead"; used = now; fuse = now + 12000; beep(true); return; } // say it again
    }
    if (trusted) wants = 0; if (trusted && !taped && (quick == null || quick != bySound) && s.steps != null && s.steps.size() == 1 && s.steps.get(0)[0].equals("unlock") && voiceSpan != null) { short[] x = last; int[] v = voiceSpan; boolean b = Buds.on, all = first || woke; w0.later(() -> unlockMore(x, v, all, b)); } if (!box && !taped && s.steps != null && w0 != null && whom == 1 && w0.top > .5) { w0.follow(w0.best, Buds.on); if (++followed % 5 == 0) keepVoice(); } else if (!box && !taped && s.steps != null && w0 != null && last.length > 0) { short[] x = last; boolean b = Buds.on; w0.later(() -> { if (w0.offer(w0.whole(x), b)) { keepVoice(); note("one more example of your voice" + (b ? ", in the earbuds" : "")); } }); } if (c == null || !simple(c) || c[0].matches("time|date|battery")) warm(tongue);
    boolean stopping = c != null && c[0].equals("stop"); if (busy() && (stopping || c != null && c[0].equals("talk") && c[1].equals("nothing") || t.matches("(stop|cancel|wait|no stop|enough|quiet|shut up)( it| that| now| talking)?"))) { cancel(); heard = "Stopped"; beep(false); return; }
    if (stopping) { cancel(); awake = false; heard = ""; if (focus != null) { key(KeyEvent.KEYCODE_MEDIA_PAUSE); hush(false); } tell(Tongue.say(tongue, "Okay. Say Nikhil when you need me.")); return; }
    if (busy()) {
      boolean plain = c != null && simple(c), in = false; if (!plain) synchronized (steer) { if (takes) in = steer.add(t); } if (in) { note("steer"); return; } String said = t; // a simple command does not wait for Claude, and nothing waits for an answer that is only being spoken
      if (plain && c[0].matches("volume|torch|media")) { new Thread(() -> { try { act(c, said); beep(false); } catch (Exception x) { note("side " + x); } }, "side").start(); return; } cancel(); note("this first");
    }
    s.called = box || woke || first && close; used = SystemClock.elapsedRealtime(); Tongue.Said go = s; task = hand.submit(() -> run(go));
  }
  private volatile long question = -99999; // when Nikhil last asked you something
  private volatile String held; private volatile long heldUntil; // the first half of a sentence, such as "set an alarm for", until you say the rest
  private boolean doubt; // Nikhil woke, but nobody heard its name clearly
  private String[] quick(String t) { String[] c = Commands.parse(Tongue.strip(t)); return simple(c) ? c : null; }
  private void log(String t, String reply) { log(t, reply, true); }
  private void log(String t, String reply, boolean ok) { Past.add(this, t, reply, tongue, ok); note("reply: " + reply); synchronized (history) { history.addFirst(new String[]{t, reply}); if (history.size() > 20) history.removeLast(); } turns++; }

  private boolean takes; // the request that is running still looks at what you add to it
  /** The next thing you said meanwhile. When there is nothing, whatever comes from now on is a request of its own, so that no sentence gets lost. */
  private String more() { synchronized (steer) { String x = steer.poll(); if (x == null) takes = false; return x; } }
  /** One request, start to finish, on its own thread so that you can interrupt or steer it. */
  private void run(Tongue.Said s) { synchronized (steer) { takes = true; } try { run1(s); } finally { synchronized (steer) { takes = false; } } }
  private void run1(Tongue.Said s) {
    if (dry) { StringBuilder b = new StringBuilder(); if (s.steps != null) for (String[] c : s.steps) b.append(b.length() > 0 ? " + " : "").append(String.join(":", c)); fuse = strays = 0; note("dry|" + s.lang + "|" + s.text + "|" + b); beep(false); return; }
    String reply, t = s.text; boolean ok = false;
    try {
      status = "Working on it"; mode = 3; Routine routine = Routine.find(this, t);
      List<String[]> steps = routine != null ? null : here(t, s.steps);
      boolean may = routine == null && (steps == null || steps.size() == 1 && steps.get(0)[0].equals("tap")); String fast = may ? direct(s) : null;
      if (routine != null) reply = all(routine); else if (fast != null) reply = fast; else if (steps == null && !s.called && SystemClock.elapsedRealtime() - question > 30000 && t.indexOf(' ') < 0) { note("a loose word, not for me: " + t); stray(2); reply = null; } else if (steps == null) reply = think(s); else try { reply = ""; for (String[] c : steps) reply = act(c, t); } catch (Retry e) { note("quick way failed: " + e.getMessage()); if (Hands.me == null) throw e; reply = think(s); } ok = true;
    } catch (Sorry e) { if (Thread.currentThread().isInterrupted()) { note("cancelled"); return; } reply = e.getMessage(); }
    catch (InterruptedException e) { note("cancelled"); return; }
    catch (Brain.Off e) { if (e.getMessage().isEmpty() || Thread.currentThread().isInterrupted()) { note("cancelled"); return; } reply = e.getMessage(); }
    catch (IOException e) { if (Thread.currentThread().isInterrupted()) { note("cancelled"); return; } note("brain: " + e); reply = "I couldn't reach my brain. Please try again."; }
    catch (Exception e) { android.util.Log.e("Jarvis", "command failed", e); note("error " + e); reply = "Something went wrong with that."; }
    if (reply == null && steer.isEmpty()) { heard = ""; mode = awake ? 2 : 1; status = awake ? "I'm listening" : "Say \"Nikhil\""; return; } strays = 0; fuse = 0; used = SystemClock.elapsedRealtime(); String shown = reply == null ? "" : Tongue.say(tongue, reply), next = more(); if (next != null) { if (reply != null) log(t, shown, ok); Tongue.Said n = new Tongue.Said(); n.text = next; n.lang = tongue; n.steps = Tongue.steps(Tongue.of(next), next); run(n); return; } log(t, shown, ok); heard = shown; if (shown.endsWith("?")) question = SystemClock.elapsedRealtime() + shown.length() * 60L;
    try { if (reply.matches("Done\\.|Locked\\.|Typed\\.|Torch .*|Opening .*|Searching .*|Tapped .*|Playing .*|Voice \\d.*|")) beep(false); else say(reply); } catch (InterruptedException e) { /* interrupted while speaking */ }
    mode = awake ? 2 : 1; status = awake ? "I'm listening" : "Say \"Nikhil\""; used = SystemClock.elapsedRealtime(); if (awake && !shown.endsWith("?") && Brain.prefs(this).getBoolean("once", false)) asleep("one request at a time, as you chose");
  }
  /** Does all the steps of a routine, one after the other. What has an answer is spoken at the end. */
  private String all(Routine r) throws Exception {
    StringBuilder b = new StringBuilder(); note("routine " + r.name + ": " + r.steps); for (String x : r.steps) {
      if (Thread.interrupted()) throw new InterruptedException(); Tongue.Said q = exact(x); String a = ""; heard = x; try { List<String[]> c = q.steps != null ? here(x, q.steps) : null; if (c != null) for (String[] k : c) a = act(k, x); else { q.called = true; a = think(q); } } catch (Sorry e) { a = e.getMessage(); }
      if (a != null && !a.matches("Done\\.|Locked\\.|Typed\\.|Torch .*|Opening .*|Searching .*|Tapped .*|Playing .*|")) b.append(b.length() > 0 ? " " : "").append(Tongue.say(tongue, a)); Thread.sleep(300);
    } return b.length() == 0 ? "Done." : b.toString();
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
    String me = "USER'S OWN RULES: " + Brain.prefs(this).getString("rules", "none") + "\nMEMORY: " + Brain.prefs(this).getString("memory", "nothing yet") + (Brain.prefs(this).getString("name", "").isEmpty() ? "" : "\nTHE USER'S NAME: " + Brain.prefs(this).getString("name", "")) + new String[]{"\nLENGTH OF ANSWERS: as short as possible, one short sentence", "", "\nLENGTH OF ANSWERS: with more detail, up to six sentences when it helps"}[Math.max(0, Math.min(2, Brain.prefs(this).getInt("detail", 1)))] + "\nRECENT:\n" + recent;
    for (int turn = 0; turn < 25; turn++) {
      if (!deep && (turn == 7 || hard > 1) && Brain.version() > 1) { deep = true; told = false; note("the stronger Claude takes over"); } // it takes longer, but sees more
      StringBuilder p = new StringBuilder("NEW REQUEST ").append(turn == 0 ? "" : "(continuing) ").append(": ").append(t); String s; while ((s = steer.poll()) != null) { t += ". Then the user added: " + s; p.append(". The user now adds: ").append(s); }
      if (turn == 0 && q.all.size() > 1) { p.append("\nHEARD (the same words, by recognisers that each know one language; the wrong ones write nonsense or leave words out): "); for (String l : q.all.keySet()) p.append(l).append(": \"").append(q.all.get(l)).append("\" "); }
      if (turn == 0 && !q.called && (doubt || since > 40 || since > 10 && t.split(" ").length < 4)) p.append("\nNOT CALLED BY NAME, the last request was ").append(doubt || since > 600 ? "long" : since + " seconds").append(" ago. People near the phone may be talking to each other: return {\"ignore\":true} unless this is clearly something to ask of a phone assistant.");
      if (!told) p.append("\nTIME: ").append(new SimpleDateFormat("EEEE d MMMM yyyy HH:mm", Locale.ENGLISH).format(new Date())).append("\n").append(me);
      if (Hands.me != null) { app = Hands.me.front(); p.append("\nAPP IN FRONT: ").append(inside(app) ? Apps.describe(this, app).replace(app, "").trim() : "none, the home screen"); if (!told && inside(app)) p.append(INSIDE); } if (!told) p.append(MORE); told = true; String screen = "";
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
    if (k.equals("reply") && h.chat() || k.matches("like|loop") && !app.equals(TUNE)) return null; // that means the chat or the video in front of you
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

  /** What this phone can do by itself since version 8, told with every new request, so that the helper in Termux needs no update. WHEN is a short text that both sides read the same way. */
  private static final String MORE = "\nMORE ACTIONS OF THIS PHONE (use them instead of opening apps): WHEN is \"+300\" (in 300 seconds), \"6:30\" (next time it is 6:30, 24 hours), \"d1 6:30\" (tomorrow), \"daily 6:30\", \"week2 6:30\" (next Monday, 1 is Sunday), \"every2 6:30\" (every Monday) or \"2026-12-31 18:00\". "
      + "{\"do\":\"alarm\",\"text\":WHEN,\"extra\":label} {\"do\":\"countdown\",\"text\":seconds,\"extra\":label} (a timer) {\"do\":\"remind\",\"text\":what,\"extra\":WHEN} {\"do\":\"list\",\"text\":\"add milk, eggs\"|\"remove milk\"|\"read\"|\"clear\",\"extra\":\"shopping\"|\"to do\"|\"notes\"} {\"do\":\"news\",\"text\":topic or \"\"} {\"do\":\"score\"} {\"do\":\"bright\",\"text\":\"up\"|\"down\"|\"0\" to \"100\"} "
      + "{\"do\":\"switch\",\"text\":\"wifi\"|\"bluetooth\"|\"data\"|\"hotspot\"|\"airplane\"|\"dnd\"|\"rotation\"|\"location\"|\"saver\"|\"dark\"|\"eye\"|\"nfc\",\"extra\":\"on\"|\"off\"} {\"do\":\"read\",\"text\":\"\"|\"messages\"|\"calls\"|app name} (new notifications, spoken to the user) {\"do\":\"reply\",\"text\":person or \"\",\"extra\":message} (asks the user first) {\"do\":\"photo\",\"text\":\"back\"|\"front\"|\"video\"} {\"do\":\"ring\"} (find the phone) {\"do\":\"storage\"} {\"do\":\"playing\"} (which song) {\"do\":\"brief\"} (the morning summary) {\"do\":\"agenda\",\"text\":\"today\"|\"tomorrow\"|\"this week\"} (the calendar) {\"do\":\"aloud\"} (reads the page on the screen to the user). Their answer is spoken for you, so leave say empty. "
      + "{\"do\":\"near\",\"text\":kind of place} (places nearby on the map) {\"do\":\"route\",\"text\":place,\"extra\":\"driving\"|\"walking\"|\"transit\"|\"two-wheeler\"} {\"do\":\"dial\",\"text\":person,\"extra\":\"voice\"|\"video\"} (a WhatsApp call, asks the user first) {\"do\":\"edit\",\"text\":\"clear\"|\"all\"|\"copy\"|\"cut\"|\"paste\"|\"undo\"} (the text box) {\"do\":\"marks\",\"text\":\"on\"} (numbers on all buttons, so that the user can choose) {\"do\":\"lastapp\"} {\"do\":\"split\"} (split screen) {\"do\":\"power\"} (the menu to restart or switch off, the user presses there).";

  /** Commands safe to act on from the first quick listen. */
  private final Map<String, Boolean> exactly = new ConcurrentHashMap<>();
  private boolean simple(String[] c) {
    if (c == null) return false;
    if (c[0].equals("open")) return exactly.computeIfAbsent(c[1], x -> Commands.best(x, hints, 0.97) != null);
    return Arrays.asList("time", "date", "battery", "stop", "home", "back", "recents", "notifications", "lock", "unlock", "scroll", "media", "torch", "screenshot", "score", "talk", "calls", "photos", "shorts", "reels", "skip", "full", "seek", "zoom", "button", "nth", "rain", "here", "clearnotes", "wallpaper", "recall", "clock", "close", "ring", "storage", "playing", "like", "loop", "again", "reject", "answer", "photo", "brief", "sum", "marks", "mark", "edit", "aloud", "lastapp", "split", "routines", "way", "model", "pace", "tongue", "anyapp", "watch2", "dayof", "scan", "files", "lens", "state", "power", "luck", "days", "weekday", "agenda", "unit", "money").contains(c[0]) || c[0].equals("bright") || c[0].equals("switch") || c[0].equals("ringer") || c[0].equals("read") && !c[1].isEmpty() || c[0].equals("countdown") && c[1].matches("\\d+|cancel|left") && c[2].isEmpty() || c[0].equals("countdown") && c[1].matches("pause|resume|add") || c[0].equals("alarm") && c[1].matches("show|next") || c[0].equals("remind") && c[1].matches("list|cancel") && c[2].isEmpty() || c[0].equals("list") && c[1].matches("read|clear") || c[0].equals("volume") && !c[1].matches("\\d+") || c[0].equals("play") && c[1].isEmpty();
  }

  /** One phrase. Typed commands start with a tab. The microphone is never restarted. */
  private String listen() throws InterruptedException, IOException {
    short[] b = new short[BLOCK], raw = new short[BLOCK]; ArrayDeque<short[]> phrase = new ArrayDeque<>(); String was = "", g = ""; Map<String, List<String>> early = null; boolean known = false; boolean[] trail = new boolean[256]; // trail: in which of the last blocks somebody talked
    Who w = whose; if (w != null) w.fresh(); int turn = 0; boolean cut = false, bare = false; // turn: when to look whose voice it is. cut: what others said before you is cut off. bare: that was only a noise
    boolean again = before != null && !on() && !lesson; if (again) phrase.addAll(before); before = null; // asleep: the name may come right after another sound, and it is only found when the second before it is there too
    names().reset(); shut(); freshName(); voiceSpan = null; taped = rung = unsure = false; peak = smooth = 0; voiced = 0; ready = null; int n = 0, loud = 0, talk = 0, real = 0, still = 99, silent = 99, stir = 0, calm = 0, hits = 0, same = 0; boolean looked = false, begun = false, goes = false, hint = false, long_ = false, rest = false, ring = false, alone = false, sure = false; long opened = 0, began = 0, fresh = 0, ended = 0, from = SystemClock.elapsedRealtime(), start = 0;
    while (!stop) {
      long at = SystemClock.elapsedRealtime(); if (talking) spoke = at; if (busy() || talking || asking != null || begun) idle = at;
      if (focus != null && at - idle > 8000 && !lesson) { hush(false); awake = false; heard = ""; mode = 1; status = "Say \"Nikhil\""; }
      if (++beats % 33 == 0) { rehearsal(); Tongue.locked = locked();
        if ((awake || beats == 990) && beats % 330 == 0) for (String l : langs()) warm(l); // a voice that was not used yet needs up to 2.5 s for its first word
        if (beats % 330 == 0) { double top = 0; for (double x : levels) top = Math.max(top, x); note("loudness " + Math.round(floor) + " to " + Math.round(top) + (Buds.on ? ", earbuds" : "") + (awake ? ", awake" : "") + (rest ? ", resting" : "") + ", steady noise up to 200, 500, 1000, 2000, 4000, 8000 Hz " + Arrays.toString(clean.bands())); }
        AudioManager am = getSystemService(AudioManager.class); boolean m = focus == null && !talking && at - spoke > 1500 && Math.abs(at - rang) > 1200 && SystemClock.elapsedRealtime() - rang > 1200 && am.isMusicActive(), loudly = m && !buds.inEars(); int call = am.getMode();
        if (m != music) { music = m; note("music " + m); } if (loudly != noise) { noise = loudly; if (echo != null) try { echo.setEnabled(loudly); } catch (RuntimeException e) { echo = null; } }
        if (!talking && at - spoke > 1500) buds.tick(m || focus != null, !on() && !begun && ears == null && !busy() && asking == null); calling = call == AudioManager.MODE_IN_CALL || call == AudioManager.MODE_IN_COMMUNICATION; if (calling) { awake = false; status = "You're in a call"; }
        if (noise && awake && !lesson && !busy() && asking == null && at - used > 15000) asleep("so that it does not listen to the sound that plays");
        if (Bell.now != null) used = at; else if (belled) { belled = false; if (!busy() && !talking) asleep("the bell is over"); }
        if (fuse > 0 && at > fuse && !lesson && !begun && ears == null && !busy() && !talking && asking == null) asleep("nobody asked for anything");
      }
      String box = typed.poll(); if (box == null && held != null && at > heldUntil && !begun && ears == null) { box = held; held = null; note("nothing more came"); } if (box != null) { last = new short[0]; return "\t" + box; }
      if (teach > 0 && !lesson || beats % 16 == 0 && !lesson && jobs() && (!on() || typing())) return null; if (lesson && at - from > (least > 8 ? 15000 : 12000) && voiced < least) return null;
      if (feed == null) { feed = testClip(); fed = 0; if (feed != null) note("clip starts, " + feed.length * 1000 / RATE + " ms"); }
      int got = mic.read(b, 0, BLOCK); if (got < 0) throw new IOException("microphone " + got);
      if (got == 0) continue; if (calling) { shut(); phrase.clear(); begun = tuned = false; level = 0; continue; } // your calls are not for Nikhil
      if (feed != null && (talking || skip <= 0)) { taped = true; for (int i = 0; i < got && fed < feed.length; i++) b[i] = (short) Math.max(-32768, Math.min(32767, b[i] + feed[fed++])); if (fed >= feed.length) { feed = null; note("clip ends"); } } // a test recording, together with the real sound of the room
      if ((w = whose) != null) w.hear(b, got); System.arraycopy(b, 0, raw, 0, got); clean.run(b, got); // b, without the steady noise, only tells how loud a voice is. The recognisers get the sound as it is: tested, they understand it better
      if (talking || skip > 0) { // Nikhil's own voice is in the microphone now: only "stop" or the name counts
        names().reset(); phrase.clear(); begun = hint = false; shut(); loud = talk = voiced = 0; level = .3f; if (!talking) { skip--; continue; }
        String by = interrupted(b, raw, got); if (by == null) continue; note("interrupted by " + by); boolean name = by.equals("name"); silence(); talking = tuned = false;
        if (!name && Bell.now != null) Bell.stop(this, 0); if (name) { awake = true; heard = "Go ahead"; } else { cancel(); heard = "Stopped"; skip = RATE / BLOCK * 7 / 10; } beep(name); continue;
      }
      double e = 0; for (int i = 0; i < got; i++) e += b[i] * b[i]; e = Math.sqrt(e / got); level = (float) Math.min(1, e / 1500); smooth = smooth * .7 + e * .3; peak = Math.max(peak, smooth);
      levels[seen++ % 100] = e; if (seen >= 30 && seen % 10 == 0) { double[] q = Arrays.copyOf(levels, Math.min(seen, 100)); Arrays.sort(q); room = floor = q[q.length / 10]; }
      boolean strong = e >= Math.max(60, floor * 2.2), on = on(); double top = 1; for (double x : levels) top = Math.max(top, x); float g1 = (float) Math.max(1, Math.min(5, 1200 / top)); lift = g1 < lift ? g1 : lift + (g1 - lift) * .02f; // a quiet or distant voice is made louder
      short[] copy = Arrays.copyOf(raw, got); phrase.add(copy); int most = begun || ears != null ? 700 : 34; while (phrase.size() > most) phrase.poll(); // it starts a second before your voice
      stir = e >= Math.max(45, floor * 1.7) ? stir + 1 : 0; calm = stir > 1 ? 0 : calm + 1; if (deaf > 0) deaf--; if (on) tuned = false; if (Bell.now != null && talk == 4) Bell.quieter();
      if (rest) { if (stir < 2) continue; rest = tuned = false; voice.reset(); phrase.pollLast(); for (short[] x : phrase) voice.add(x, x.length, lift); phrase.add(copy); } // something moves: they also get the second before it
      else if (calm > 60 && !begun && ears == null && !justWoke) { rest = true; names().reset(); hint = long_ = false; hits = voiced = 0; peak = smooth; continue; }
      voice.add(raw, got, lift); silent = voice.on ? 0 : silent + 1; talk = voice.on ? talk + 1 : 0; still = strong ? 0 : still + 1; loud = strong ? loud + 1 : 0;
      if (!begun && (talk >= 3 || deaf <= 0 && (loud >= 5 && voice.now > .12 || loud >= 10))) { begun = true; began = fresh = at; voiced = Math.min(Math.max(loud, talk), (int) ((at - ended) / 30) + 1); voiceAt = seen - voiced; real = Math.min(talk, voiced); silent = 0; freshName(); if (w != null && !justWoke) w.fresh(); turn = 0; cut = false; } else if (begun && (voice.on || strong)) { voiced++; if (voice.on) real++; }
      int quiet = Math.max(silent == 0 ? 0 : silent + 3, Math.min(still, silent + 10)); boolean gone = false, yours = on && begun && !lesson && knowsYou(), guarded = yours && whom == 1 && !justWoke && at - strangeAt < 60000; // in a quiet room the loudness shows it first, next to a fan only the voice detector does
      if (yours) { // awake: is it you, and are you still talking? A TV that goes on does not count
        if (++turn % 5 == 3) w.look(Buds.on, at); boolean others = at - strangeAt < 60000 || w.strange > 2; gone = w.low > 0 && at - w.low >= (others ? 90 : 300); if (w.first > 0) quiet = w.low > 0 ? Math.max(quiet, (others ? 12 : 4) + (int) ((at - w.low) / 30)) : Math.min(still, silent) >= 6 ? quiet : Math.min(quiet, 10 + (int) ((at - w.last) / 30)); // in rain the voice detector sometimes hears nothing although you are still talking, but then it is not quiet either
        if (!cut && !justWoke && whom != 2 && w.first > 0 && w.strange > 2) { cut = true; note("your voice, after " + w.strange + " looks at somebody else's"); shut(); while (phrase.size() > 36) phrase.poll(); began = at; voiced = Math.min(voiced, 25); real = Math.min(real, 20); early = null; was = g = ""; same = 0; known = goes = false; }
      }
      if (!on && !lesson) { // asleep: only its name counts, and only this phone listens
        if (!tuned) { tuned = true; blocks = 0; wakes.reset(); whole.reset(); freshName(); for (short[] x : phrase) { blocks++; also(wakes.add(x, x.length)); } if (again) freshName(); again = false; /* what was looked at before does not count twice */ } else { blocks++; also(wakes.add(raw, got)); } trail[(int) (blocks & 255)] = strong && voice.on;
        if (begun && at - fresh > 3500) { fresh = at; freshName(); names().reset(); hits = 0; hint = false; } if (wakes.low < nearLow - .004 && wakes.low < .58 && only && w != null) { nearLow = wakes.low; near = w.knows(Buds.on) ? Math.max(0, w.quick(Buds.on)) : Buds.on ? w.quickKeys() : -1; } boolean called = false, taught = wakes.known.size() > 2; double d = wakes.now, limit = at - almost < 8000 && (near < 0 || near >= .2) ? .4 : begun && at - began > 1600 ? Wake.STRICT * .85 : Wake.STRICT; if (near > .2) limit = Math.min(Math.max(limit, .46), limit + Math.min(.11, (near - .2) * .44)); else if (near >= 0 && near < .15) limit = Math.min(limit, .28); // clearly somebody else: only a very clear "Nikhil". in your voice it may sound less like the examples; somebody who was not heard says it again. The name comes first: in the middle of a talk it has to be clearer
        if (begun) { short[] x = lifted(raw, got); names().acceptWaveForm(x, got); if (++n % 3 == 0) { hits = mine(partial(names().getPartialResult())) ? hits + 1 : 0; if (ears != null && ears.near != null) { String y = ears.near.text(); called = Tongue.wake(y) > 0 || learned(y); } } }
        hint |= hits > 0 || wakes.low <= Wake.LOOSE; boolean both = hits >= 2 && !noise && (taught ? wakes.low <= (near < 0 ? .5 : near < .2 ? .42 : near < Who.YOU ? .5 : .56) : at - began < 1600 || near(ears == null || ears.near == null ? "" : ears.near.text()));
        if (whole.low <= WHOLE && begun && quiet > 3 && Tongue.locked && asking == null && !busy()) { // the whole sentence was there, so nobody has to write it down
          note("your whole \"Nikhil, unlock\", " + Math.round(whole.low * 100)); shut(); whom = 0; if (w != null) w.fresh(); awake = justWoke = true; strays = 0; fuse = at + 20000; used = at; mode = 2; almost = 0; heard = "Unlocking"; ready = unlock(); return keep(new ArrayList<>(phrase), "");
        }
        if (d <= limit || called || both) {
          note("woke by its " + (d <= limit ? "sound" : called ? "name" : "sound and the first look") + ", " + Math.round(Math.min(d, wakes.low) * 100) + (near < 0 ? "" : ", your voice " + Math.round(near * 100))); whom = near < 0 ? 0 : near >= Who.YOU ? 1 : near < .2 ? 2 : 0; if (w != null) w.fresh(); turn = 1; if (called && !taped && wakes.low > .2 && wakes.low < .5) learn(wakes.take()); sure = called || d <= .26; start = Math.min(blocks, Math.max(blocks - 60, wakes.from() / BLOCK - 2)); almost = 0;
          warm(tongue); on = awake = justWoke = ring = begun = true; strays = 0; fuse = 0; used = at; mode = 2; heard = "Go ahead"; hits = 0; int want = (int) Math.max(1, Math.min(phrase.size(), blocks - start + 10)); if (ears == null || at - opened > 2600) { shut(); ears = new Ears(this, lang, expected()); opened = at; int skip = phrase.size() - want; for (short[] x : phrase) if (skip-- <= 0) ears.put(lifted(x, x.length)); } else ears.put(lifted(raw, got)); ears.first = true; widen(ears); while (phrase.size() > want) phrase.poll(); began = at; voiced = 0; for (long i = start; i <= blocks; i++) if (trail[(int) (i & 255)]) voiced++; continue;
        }
      } else if (justWoke) { blocks++; trail[(int) (blocks & 255)] = strong && voice.on; }
      if (ears != null) { ears.put(lifted(raw, got)); if (!on && at - opened > 6000) { shut(); long_ = true; } } // a long talk without the name in front is not for Nikhil
      else if (begun && (on || lesson && least < 9 || hint && (!long_ || wakes.low <= Wake.LOOSE)) && (!guarded || w.first > 0)) { ears = new Ears(this, lang, expected()); opened = at; int skip = on && !justWoke ? 0 : phrase.size() - 90; for (short[] x : phrase) if (skip-- <= 0) ears.put(lifted(x, x.length)); }
      if (on && ears != null && !ears.wide && (justWoke || asking != null || yours && w.first > 0 || peak > owner() * .3)) widen(ears);
      if (ring) { // it answers with a beep when you wait for it, and not in the middle of your sentence
        int said = 0; for (long i = Math.max(start, blocks - 250); i <= blocks; i++) if (trail[(int) (i & 255)]) said++; if (said > 21) { ring = false; hush(true); }
        else if (quiet >= 8 && said < 20) { beep(true); rung = alone = true; ring = false; note("only its name, after " + quiet * 30 + " ms"); owner = peak; ownBuds = Buds.on; if (sure) heard = "Go ahead"; else maybe(); }
      }
      if (alone) { // you called it, and perhaps you talk on after a breath: the same recognisers go on listening, so that no word is lost
        if (quiet < 3) { alone = false; note("you talk on"); }
        else if (quiet < 45) {
          if (quiet >= 9 && ears != null && !ears.paused()) ears.pause();
          if (quiet > 9 && quiet % 2 == 0 && ears != null && ears.settled(spoken())) { Map<String, List<String>> m = ears.heard(); String k = complete(m); if (!k.isEmpty() && (!k.startsWith("+") || quiet >= 20)) { note("more than its name: " + m); alone = false; ready = m; return keep(new ArrayList<>(phrase), ""); } } // a quick "Nikhil unlock" is as short as a slow "Nikhil"
          if (quiet == 12 && Tongue.locked) { short[] mine = last; keep(new ArrayList<>(phrase), ""); if (unlockLike(last) <= .4) { alone = false; ready = unlock(); return ""; } last = mine; }
          continue;
        }
        else { alone = justWoke = begun = hint = false; shut(); short[] mine = last; keep(new ArrayList<>(phrase), ""); nameSound = last; nameAt = at; nameBuds = Buds.on; last = mine; phrase.clear(); peak = smooth; voiced = same = loud = talk = 0; was = g = ""; early = null; goes = known = false; real = 0; continue; }
      }
      if (!begun) { if (quiet > 12) { peak = smooth; voiced = 0; hint = long_ = false; } continue; }
      if (on && !lesson && ears != null) { // silence at once makes the recognisers write down what they still hold back
        if (!ears.paused()) { if (quiet >= 9 && (Math.min(still, silent) >= 6 || gone)) ears.pause(); } else if (quiet < 3 || loud >= 3 && !gone) ears.resume(); }
      if (on && ears != null && ++n % 2 == 0) {
        if (ears.paused()) ears.hurry(open, spoken()); else if (n % 6 == 0) ears.swap(open); g = ears.part(tongue); goes = ears.goesOn(); if (!g.isEmpty() && !busy()) heard = Tongue.strip(g); if (quiet < 3) { same = 0; was = ""; early = null; known = false; }
        else { boolean all = ears.settled(spoken()); Map<String, List<String>> m = ears.heard(); String k = complete(m); same = !k.isEmpty() && k.equals(was) ? same + 1 : 0; was = k; boolean fast = !k.startsWith("+"), firm = same > (fast ? 0 : 2) || !k.isEmpty() && all; known = firm && !fast && !goes; early = firm && fast ? m : null; }
      }
      if (quiet < 3) looked = false; else if (on && !lesson && !looked && quiet > 7 && Tongue.locked && voiced > 5 && voiced < 90 && asking == null && !busy()) { looked = true; short[] mine = last; keep(new ArrayList<>(phrase), ""); if (unlockLike(last) <= .36) { ready = unlock(); return ""; } last = mine; }
      // Finish early: 0.25 s of quiet after a complete simple command, 1.3 s when the sentence is clearly not finished, 0.6 s after anything else.
      if (quiet < (lesson ? 24 : !on ? 14 : early != null ? 8 : known ? 13 : goes ? 45 : 20) && !(on && at - began > 20000) && !(lesson && at - began > 6000)) continue;
      if (!on && !lesson && ears == null && mine(text(names().getFinalResult())) && voiced < 60) { ears = new Ears(this, lang, expected()); opened = at; int skip = phrase.size() - 90; for (short[] x : phrase) if (skip-- <= 0) ears.put(lifted(x, x.length)); }
      if (!on && !lesson && voiced < 45) { if (wakes.low <= Wake.LOOSE && !(near >= 0 && near < .2)) almost = at; note((wakes.low <= Wake.LOOSE ? "almost" : "not") + " its name, " + Math.round(wakes.low * 100) + (near < 0 ? "" : ", your voice " + Math.round(near * 100))); if (wakes.low < .62 && !taped) { missed = wakes.take(); missedAt = at; } }
      if (yours) { if (w.first == 0) w.settle(70); if (w.first > 0 && ears == null) continue; // the last look says that it was you after all
        if (whom != 1) { if (w.first > 0 && (whom == 0 || w.top >= Latch.SURE)) { whom = 1; note("it is you, " + Math.round(w.top * 100)); } else if (whom == 0 && w.looks > 0 && w.top < Who.OTHER && voiced > 12 && real > 5 && ears != null && !ears.heard().isEmpty()) { whom = 2; note("somebody else talks to it, " + Math.round(w.top * 100)); } } // a noise is nobody, and you may still join in
        else if (whom == 1 && !justWoke && w.first == 0 && w.looks > 0 && w.top >= Who.OTHER && ears != null && (at - strangeAt > 60000 || !complete(ears.heard()).isEmpty())) note("perhaps your voice, " + Math.round(w.top * 100)); // a short sentence can miss the mark. Nobody else is talking here, or the words are something to do
        else if (whom == 1 && !justWoke && w.first == 0 && w.looks > 0 && w.top >= Who.OTHER && ears == null && voiced > 9 && voiced < 100) { note("unsure if it is you, " + Math.round(w.top * 100)); unsure = true; ears = new Ears(this, lang, expected()); opened = at; for (short[] x : phrase) ears.put(lifted(x, x.length)); }
        else if (whom == 1 && !justWoke && w.first == 0 && w.looks > 0) { if (voiced > 3) { strangeAt = at; note("not your voice, " + Math.round(w.top * 100) + ", " + voiced * 30 + " ms"); } bare = true; shut(); } }
      if (on && !justWoke && !lesson && real < 4 && voiced < 100 && ears != null && !(yours && w.first > 0) && ears.heard().isEmpty()) { bare = true; note("only a noise, " + voiced * 30 + " ms"); ears.drop(); ears = null; }
      if (voiced >= 4 && ears != null || lesson && voiced >= least && (least < 9 || seen - voiceAt - quiet > 9) || justWoke) { ready = early; note("phrase: " + voiced * 30 + " ms of voice, " + quiet * 30 + " ms of quiet" + (early == null ? "" : ", complete")); if (!on && !lesson) { List<short[]> x = new ArrayList<>(phrase); before = new ArrayList<>(x.subList(Math.max(0, x.size() - 34), x.size())); } keep(new ArrayList<>(phrase), ""); voiceSpan = new int[]{Math.max(0, last.length - (seen - voiceAt + 2) * BLOCK), Math.max(BLOCK, last.length - Math.max(0, quiet - 2) * BLOCK)}; return ""; }
      if (lesson) note("lesson: only a noise, " + voiced * 30 + " ms"); ended = at; shut(); begun = hint = long_ = false; peak = smooth; voiced = same = 0; was = g = ""; early = null; goes = known = false; real = 0; names().reset(); freshName(); while (phrase.size() > (bare ? 34 : 15)) phrase.poll(); bare = false;
    }
    return null;
  }
  private short[] lifted(short[] x, int n) { short[] y = new short[n]; for (int i = 0; i < n; i++) y[i] = (short) Math.max(-32768, Math.min(32767, x[i] * lift)); return y; }
  /** The same guesses are asked about again and again while you talk, so the last answer is kept. Only to look at. */
  private Tongue.Said said(Map<String, List<String>> m, boolean called) { String k = tongue + called + open.size() + Tongue.locked; if (k.equals(saidFor) && m.equals(saidOf)) return saidLast; saidOf = new HashMap<>(m); saidLast = Tongue.choose(m, tongue, open, called); saidFor = k; return saidLast; }
  private Map<String, List<String>> saidOf; private String saidFor = ""; private Tongue.Said saidLast;
  /** Something Nikhil can do at once. "Open" with an app that is not there does not count. */
  private boolean known(Tongue.Said s) { return s.steps != null && !Tongue.lost(s.steps, open); }
  /** What was heard when it is a complete simple command that covers all you said, else nothing. */
  private String complete(Map<String, List<String>> m) { double spoken = spoken(); if (m.isEmpty()) return ""; if (asking != null) { for (String l : m.keySet()) { int y = Tongue.yes(l, m.get(l).get(0)); if (y != 0) return "answer " + y; } return ""; } if (!Ears.whole(m, spoken - (justWoke ? .45 : 0), justWoke)) return ""; Tongue.Said s = said(m, justWoke); if (!known(s) || Tongue.shaky(s) || s.steps.size() == 1 && Tongue.goesOn(s.text) || Ears.thin(s, spoken - (justWoke ? .45 : 0)) || ears != null && ears.more(s.text)) return ""; if (s.text.trim().indexOf(' ') < 0 && (s.steps.get(0)[0].matches("play|media") && s.steps.get(0)[1].matches("|play") || s.steps.get(0)[0].matches("talk|seek|zoom|scroll|full|notifications|battery|volume|photos")) || s.text.trim().matches("(?i)help me|call me|wake me|show me|tell me")) return ""; for (String[] c : s.steps) if (!simple(c)) return "+" + s.lang + s.text; return s.lang + s.text; } // +: a known command, but more may follow. After "play" alone something surely follows


  /** Learn how you say "Nikhil": five times after a beep. Kept are how it sounds, and what the recognisers write for it. */
  private boolean lesson;
  private void lesson() throws Exception {
    lesson = true; Set<String> got = new TreeSet<>(Brain.prefs(this).getStringSet("mine", new HashSet<>())); List<short[]> mine = new ArrayList<>(); List<Boolean> ear = new ArrayList<>(); awake = false; int good = 0;
    try { for (int i = 1; i <= 8 && mine.size() < 5 && !stop; i++) {
      heard = "Say \"Nikhil\" (" + (mine.size() + 1) + " of 5)"; if (i == 1) say("Say Nikhil after each beep, five times, the way you always say it."); beep(true); Thread.sleep(350); short[] old = new short[RATE]; while (mic.read(old, 0, old.length, AudioRecord.READ_NON_BLOCKING) > 0) { /* its own words */ } mode = 2; status = "Say \"Nikhil\" now";
      justWoke = false; String t = listen(); awake = false; if (t == null) { note("lesson: nothing was said"); break; } int[] v = Wake.voice(last); int ms = v == null ? 0 : (v[1] - v[0]) / 16; note("lesson: loudness " + Math.round(peak) + (Buds.on ? " in the earbuds" : "") + ", " + ms + " ms"); if (ms < 210 || ms > 1100) { shut(); continue; } mine.add(last); ear.add(Buds.on);
      names().reset(); names().acceptWaveForm(last, last.length); String x = text(names().getFinalResult()).replace("hey ", "").trim(), y = ""; Ears e = ears; ears = null; if (e == null) { e = new Ears(this, lang, expected()); e.put(last); } e.end(); if (e.near != null) { e.near.ready(1500); y = clean(e.near.text()); } e.drop(); note("lesson: " + x + " / " + y);
      if (Tongue.wake(y) == 0 && y.length() > 3 && y.split(" ").length < 3 && Commands.like(Commands.squash(y), "nikhil") >= 0.3 && !y.matches(COMMON)) got.add("=" + Tongue.rough(y)); if (x.length() > 3 && !Arrays.asList(NEAR).contains(x) && !x.matches(COMMON)) got.add(x);
    } } finally { lesson = false; teach = 0; }
    if (mine.size() > 2) { heard = "Learning your voice"; status = "One moment"; mode = 3; good = study(mine, ear); if (good >= 3) voiceOf(mine, ear); } if (good >= 3) { Brain.prefs(this).edit().putStringSet("mine", got).apply(); learned = got; }
    String m = good >= 3 ? "Got it. I know how you say Nikhil." : mine.size() < 3 ? "I couldn't hear that clearly. Try again a little closer." : "That sounded different each time. Please try once more."; log("Teach my voice", m); heard = m; say(m);
  }
  void forget() { wakes.known.clear(); wakes.ready(); }
  /** Turns recordings of the name into examples, the recordings themselves are not kept. Returns how many sounded alike. */
  int study(List<short[]> l, List<Boolean> buds) throws IOException {
    List<Wake.Example> all = new ArrayList<>(), good = new ArrayList<>(); short[] b = new short[2560];
    try (Wake w = new Wake(asset("ear/name.onnx"), asset("ear/look.bin"))) {
      List<short[]> ok = new ArrayList<>(); for (int i = 0; i < l.size(); i++) { int[] v = Wake.voice(l.get(i)); if (v == null) continue; all.add(w.learn(l.get(i), v[0], v[1], buds.get(i))); ok.add(l.get(i)); }
      for (int i = 0; i < all.size(); i++) { w.known.clear(); w.known.addAll(all); w.known.remove(all.get(i)); w.ready(); w.reset(); short[] x = Arrays.copyOf(ok.get(i), ok.get(i).length + 6400); for (int k = 0; k + 2560 <= x.length; k += 2560) { System.arraycopy(x, k, b, 0, 2560); w.add(b, 2560); } note("example " + i + " is " + Math.round(w.low * 100) + " from the others"); if (w.low < .55) good.add(all.get(i)); }
    }
    if (good.size() < 3) return good.size(); wakes.known.addAll(good); int n = 0; for (Wake.Example e : wakes.known) if (!e.found) n++; for (Wake.Example e : new ArrayList<>(wakes.known)) if (n > Wake.MOST && !e.found) { wakes.known.remove(e); n--; } wakes.ready(); keepWays(); return good.size();
  }
  /** Voice test, only in test mode over USB: you read sentences aloud, and their sound is kept as the microphone gives it, so that everything can be tested with your real voice. Nothing you read is carried out.
   *  One line for each sentence in read.txt: name|how|words. how: show, say (Nikhil says it first, for when you are far away), tap (waits until you tap the ball, then as many seconds as the name says), buds (waits for your earbuds; names that start with b- need them). A tap goes back one sentence. */
  private volatile boolean reads; private volatile int taps;
  private void reading(File list) throws Exception {
    List<String> all = java.nio.file.Files.readAllLines(list.toPath()); list.delete(); awake = false; int of = 0; for (String x : all) if (x.contains("|show|") || x.contains("|say|")) of++; short[] b = new short[BLOCK], old = new short[RATE]; buds.song(); reads = true; // the first parts are for the phone's own microphone
    try { for (int k = 0; k < all.size() && !stop; k++) {
      String[] p = all.get(k).split("\\|", 3); if (p.length < 3 || p[0].startsWith("b-") && !Buds.on) continue; mode = 2; heard = p[2]; int n = 0; for (int i = 0; i <= k; i++) if (!all.get(i).matches("[^|]*\\|(tap|buds)\\|.*")) n++; int was = taps;
      if (p[1].equals("tap") || p[1].equals("buds")) {
        status = p[1].equals("tap") ? "Tap the ball" : "Your earbuds"; if (k > 0) say(p[2]); mode = 2; status = p[1].equals("tap") ? "Tap the ball" : "Your earbuds"; heard = p[2]; long until = SystemClock.elapsedRealtime() + (p[1].equals("buds") ? 90000 : 3600000);
        while (!stop && SystemClock.elapsedRealtime() < until && taps == was && !(p[1].equals("buds") && Buds.on)) { mic.read(b, 0, BLOCK); clean.run(b, BLOCK); if (++beats % 33 == 0 && p[1].equals("buds")) buds.tick(false, true); } if (p[1].equals("tap") && taps == was) return; if (p[1].equals("tap")) Thread.sleep(Integer.parseInt(p[0]) * 1000L); continue;
      }
      if (p[1].equals("say")) { status = "Repeat after me"; say(p[2]); mode = 2; heard = p[2]; } status = "Read aloud (" + n + " of " + of + ")"; beep(true); Thread.sleep(260); while (mic.read(old, 0, old.length, AudioRecord.READ_NON_BLOCKING) > 0) { /* the beep */ }
      ByteArrayOutputStream o = new ByteArrayOutputStream(); long t0 = SystemClock.elapsedRealtime(); int voice = 0, calm = 0; double most = 0; was = taps;
      while (!stop && taps == was) {
        int got = mic.read(b, 0, BLOCK); if (got <= 0) continue; java.nio.ByteBuffer w = java.nio.ByteBuffer.allocate(got * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN); w.asShortBuffer().put(b, 0, got); o.write(w.array()); clean.run(b, got);
        double e = 0; for (int i = 0; i < got; i++) e += b[i] * b[i]; e = Math.sqrt(e / got); level = (float) Math.min(1, e / 1500); levels[seen++ % 100] = e; if (seen >= 30 && seen % 10 == 0) { double[] q = Arrays.copyOf(levels, Math.min(seen, 100)); Arrays.sort(q); floor = q[q.length / 10]; }
        boolean v = e >= Math.max(60, floor * 2.2); calm = v ? 0 : calm + 1; if (v) { voice++; most = Math.max(most, e); } else if (calm > 20 && voice < 7) voice = 0; if (++beats % 33 == 0 && p[0].startsWith("b-")) buds.tick(false, true);
        long t = SystemClock.elapsedRealtime() - t0; if (voice >= 7 && calm >= 36 || voice < 7 && t > 20000 || t > 30000) break;
      }
      if (taps != was) { k -= 2; if (k < 0) k = 0; continue; } java.nio.file.Files.write(new File(getExternalFilesDir(null), "read-" + p[0] + ".pcm").toPath(), o.toByteArray()); note("read " + p[0] + ": " + o.size() / 32 + " ms, voice " + voice * 30 + " ms, loudness " + Math.round(most) + " over " + Math.round(floor) + (Buds.on ? ", earbuds" : ""));
    } } finally { reads = false; }
    heard = "Thank you. That was everything. Good night."; hush(false); say(heard); note("reading finished");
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
  private String interrupted(short[] b, short[] raw, int got) throws IOException {
    try { if (stopper == null) { JSONArray g = new JSONArray(); for (String x : NEAR) g.put(x);
      for (String x : "[unk],stop,stop it,please stop,top,shop,step,stock,store,story,start,spot,drop,still,stay,the,a,of,to,and,in,on,is,it,you,for,up,so,that,with,not,nice,need,neck,make,milk,little,equal,technical".split(",")) g.put(x); stopper = new Recognizer(model, RATE, g.toString()); }
    } catch (RuntimeException e) { throw new IOException(e); }
    if (!said.equals(saying)) { said = saying; stopper.reset(); cuts = 0; } if (!tuned) { tuned = true; wakes.reset(); } if (wakes.add(raw, got) > 0 && wakes.now <= Wake.STRICT && !Tongue.latin(said).matches("(?is).*\\b(ni|kni|ne)[ck]\\w*.*")) { tuned = false; stopper.reset(); return "name"; }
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
  /** Was "unlock" said? The big recognisers write "unbox", "look at" or nothing at all for this one short word, above all through earbuds. So while the phone is locked the small model listens for it, among words that sound alike and the ones that requests begin with. */
  boolean opens(short[] a) throws IOException {
    long t = SystemClock.elapsedRealtime(); String x = onlyUnlock(a); note("the small listener: " + x + ", " + (SystemClock.elapsedRealtime() - t) + " ms"); return x.matches("(?:.* )?unlock(?: it| phone| my phone| the phone| my mobile| now| please)?|(?:(?:nick|nico|nickel|nickels|nikita|niki|nicole|knee|hill|ill|kill|like|the) )*(?:(?:an|on|and|in|the) (?:luck|lucky|lock|look)|uncle|ankle|angle)");
  }
  synchronized String onlyUnlock(short[] a) throws IOException {
    try {
      if (opener == null) { JSONArray g = new JSONArray(); for (String x : NEAR) g.put(x); for (String x : ("[unk],unlock,unlock it,unlock phone,unlock my phone,unlock the phone,unlock my mobile,unlock now,unlock please,lock,lock it,lock the phone,look,look at,look at the,like,luck,lucky,block,blog,clock,o'clock,uncle,ankle,angle,online,along,alone,long,log,love,and,in,on,a,the,an,under,until,understand,unless,unit,you,you can,can,call,call me,open,open the,close,play,play the,song,music,video,stop,start,pause,next,search,search for,find,send,message,what,what is,what is the,time,date,weather,news,how,how are you,who,where,when,why,is,it,to,for,me,my,phone,turn on,turn off,the light,torch,volume,up,down,set,set an,alarm,timer,remind me,tell me,show me,read,take,photo,go,go back,home,back,yes,no,okay,hello,thank you,good morning,good night,one,two,three,five,ten,do,not,will,come,here,there,this,that,with,he,she,we,they,are,was,have,has").split(",")) g.put(x); opener = new Recognizer(model, RATE, g.toString()); }
      opener.reset(); opener.acceptWaveForm(a, a.length); return text(opener.getFinalResult()).trim();
    } catch (RuntimeException e) { throw new IOException(e); }
  }
  private Recognizer opener;
  private Wake unlocks; // your own "unlock"
  private Map<String, List<String>> bySound; private Map<String, List<String>> unlock() { Map<String, List<String>> m = new LinkedHashMap<>(); m.put("en", new ArrayList<>(Collections.singletonList("unlock"))); return bySound = m; }
  static int unlocksKnown(boolean buds) { JarvisService s = me; return s == null ? 0 : s.wholeOnes(buds); }
  private int wholeOnes(boolean buds) { Wake w = unlocks; int n = 0; if (w != null) for (Wake.Example e : w.known) if (e.buds == buds && e.found) n++; return n; }
  private synchronized void unlockWays(List<Wake.Example> l) throws IOException { if (unlocks == null) unlocks = new Wake(asset("ear/name.onnx"), asset("ear/look.bin")); unlocks.known.clear(); unlocks.known.addAll(l); unlocks.ready(); likeOf = null; whole.known.clear(); for (Wake.Example e : l) if (e.found) whole.known.add(e); whole.ready(); }
  /** One recording from its start to its end: how near does it come to the examples? */
  private static double pass(Wake w, short[] a) { w.reset(); short[] x = Arrays.copyOf(a, a.length + 6400), b = new short[2560]; for (int k = 0; k + 2560 <= x.length; k += 2560) { System.arraycopy(x, k, b, 0, 2560); w.add(b, 2560); } return w.low; }
  private short[] likeOf; private double likeWas; // the same phrase is asked about up to three times
  /** How near does this come to your own "unlock"? 9 when it was never taught. The earbuds swallow so much of the word that no recogniser can read it, but it still sounds like your examples: .15 to .31 in the tests, 181 other sounds .54 and more. */
  synchronized double unlockLike(short[] a) { if (unlocks == null || unlocks.known.size() < 2 || a.length < 4800 || a.length > RATE * 7) return 9; if (a == likeOf) return likeWas; long t = SystemClock.elapsedRealtime(); double d = pass(unlocks, a); likeOf = a; likeWas = d; note("like your unlock: " + Math.round(d * 100) + ", " + (SystemClock.elapsedRealtime() - t) + " ms"); return d; }

  /** Learn how you say "Nikhil, unlock": four times after a beep, and once more through your earbuds when they are connected. Kept are how it sounds and whose voice it is, never a recording. key: the phone itself has just asked for your finger or PIN, so this voice may open it. */
  private void unlocking(boolean key) throws Exception {
    lesson = true; least = 14; awake = false; before = null; fuse = 0; int got = 0; boolean two = buds.connected() && Buds.may, answered = true, test = rehearse; rehearse = false; made.clear(); sounds.clear(); hush(true);
    try { for (int part = 0; part < (two ? 2 : 1) && !stop; part++) {
      boolean b = part == 1; List<short[]> l = new ArrayList<>(); int none = 0; if (!buds.take(b) && b) { answered = false; note("lesson: the earbuds did not answer"); break; } say(b ? "Now the same through your earbuds. Four times, after each beep." : "Say: Nikhil, unlock. Four times, after each beep.");
      for (int i = 0; i < 14 && l.size() < 8 && !stop; i++) {
        heard = l.size() < 4 ? "Say \"Nikhil, unlock\" (" + (l.size() + 1) + " of 4)" : "Once more: \"Nikhil, unlock\""; beep(true); Thread.sleep(350); short[] old = new short[RATE]; while (mic.read(old, 0, old.length, AudioRecord.READ_NON_BLOCKING) > 0) { /* the beep */ } mode = 2; status = "Say \"Nikhil, unlock\" now"; note("lesson: listens, " + (l.size() + 1));
        justWoke = false; String t = listen(); awake = false; if (t == null) { note("lesson: nothing was said"); if (++none > 1) break; say(again()); continue; } shut(); int[] v = voiceSpan; if (v == null) continue; int ms = (v[1] - v[0]) / 16; note("lesson: " + ms + " ms from " + v[0] / 16 + " of " + last.length / 16 + ", peak " + Math.round(peak) + (Buds.on ? ", in the earbuds" : "")); if (!taped) trace(last, "l");
        if (ms > 4500 || taped && !test || Buds.on != b) continue; l.add(last); if (l.size() < 4) continue; // other sounds around the words do no harm
        heard = "Learning your unlock"; status = "One moment"; mode = 3; if (unlockFrom(l, b, key && !test) > 2) { got |= b ? 2 : 1; break; }
      }
    } } finally { lesson = false; least = 8; teach = 0; Buds.use = 0; made.clear(); sounds.clear(); hush(false); }
    String m = got == 3 ? "Got it. I know your unlock now, also through your earbuds." : got == 1 && two ? answered ? "Got it with the phone. Through the earbuds it sounded different each time. Please try that once more." : "Got it with the phone. Your earbuds didn't answer, so please try once more with them." : got == 1 ? "Got it. I know your unlock now." : got == 2 ? "Got it through your earbuds. With the phone it sounded different each time. Please try that once more." : "I couldn't learn that. Please try once more, always the same way.";
    log("Teach my unlock", m); heard = m; say(m);
  }
  static volatile boolean rehearse; // the lesson with recordings, for a test. Such a lesson never makes a key
  private final Map<short[], Wake.Example[]> made = Collections.synchronizedMap(new IdentityHashMap<>()); private final Map<short[], List<float[]>> sounds = Collections.synchronizedMap(new IdentityHashMap<>());
  private String again() { return tongue.equals("te") ? "మళ్ళీ చెప్పండి?" : tongue.equals("kn") ? "ಇನ್ನೊಮ್ಮೆ ಹೇಳಿ?" : tongue.equals("hi") ? "फिर से बोलिए?" : "Sorry, once more?"; }
  /** Two examples from one recording: the whole sentence, and "unlock" alone for when you wait for the beep after its name. v: where the voice is. */
  private Wake.Example[] pieces(short[] a, int[] v, boolean b) throws IOException {
    try (Wake w = new Wake(asset("ear/name.onnx"), asset("ear/look.bin"))) {
      w.known.addAll(wakes.known); w.ready(); double d = pass(w, a); sounds.put(a, new ArrayList<>(w.steps)); int span = v[1] - v[0], cut = (int) w.to() - 640; boolean sure = d < .62 && cut > v[0] + span / 4 && cut < v[1] - span / 4; if (!sure) cut = v[0] + span * 47 / 100; // said in one breath, the name is a little shorter than the rest
      double top = 1; for (int i = v[0]; i + 480 <= v[1]; i += 480) top = Math.max(top, loud(a, i)); while (cut + 4800 < v[1] && loud(a, cut) < top * .08) cut += 480; // a pause after the name
      note("unlock lesson: voice " + v[0] / 16 + " to " + v[1] / 16 + ", its name " + Math.round(d * 100) + " until " + cut / 16 + (sure ? "" : ", guessed")); Wake.Example all = w.learn(a, v[0], v[1], b), word = v[1] - cut < 3200 ? null : w.learn(a, cut, v[1], b); all.found = true; return new Wake.Example[]{all, word}; // found: the whole sentence
    }
  }
  /** It understood "unlock" by the words, and it was your voice: from now on it also knows how that sounds, and the next time it needs no words. all: its name was in front, in one breath. */
  private void unlockMore(short[] a, int[] v, boolean all, boolean b) {
    int ms = (v[1] - v[0]) / 16; if (v[0] < 800 && all || ms < (all ? 420 : 210) || ms > (all ? 2600 : 1100)) return;
    try (Wake w = new Wake(asset("ear/name.onnx"), asset("ear/look.bin"))) {
      if (unlocks != null) for (Wake.Example e : unlocks.known) if (e.buds == b && e.found == all) w.known.add(e); if (w.known.size() > 1) { w.ready(); if (pass(w, a) < .55 && w.to() - w.from() > (all ? 12 : 7) * 640) v = new int[]{(int) w.from(), (int) Math.min(a.length, w.to() - 2560)}; w.known.clear(); w.ready(); } // the ones it knows show where the words are
      List<Wake.Example> more = new ArrayList<>(); if (all) { Wake.Example[] p = pieces(a, v, b); more.add(p[0]); if (p[1] != null) more.add(p[1]); } else { pass(w, a); sounds.put(a, new ArrayList<>(w.steps)); more.add(w.learn(a, v[0], v[1], b)); } List<float[]> heard = sounds.remove(a);
      synchronized (this) {
        List<Wake.Example> keep = new ArrayList<>(); if (unlocks != null) keep.addAll(unlocks.known); int added = 0;
        for (Wake.Example e : more) { int n = 0, old = -1; double near = 9; for (int i = 0; i < keep.size(); i++) { Wake.Example k = keep.get(i); if (k.buds != b || k.found != e.found) continue; near = Math.min(near, Wake.apart(k, heard)); if (++n == 5) old = i; } if (n > 2 && near > .62) continue; if (n > 7) keep.remove(old); keep.add(e); added++; } // the four from the lesson stay, the oldest of the others goes
        if (added == 0) return; unlockWays(keep); Brain.prefs(this).edit().putString("unlocks", Wake.pack(keep)).apply(); note("one more example of your unlock: " + unlocksKnown(false) + ", in the earbuds " + unlocksKnown(true));
      }
    } catch (IOException x) { note("unlock not kept: " + x); }
  }
  private static double loud(short[] a, int i) { double s = 0; for (int k = i; k < i + 480; k++) s += a[k] * a[k]; return Math.sqrt(s / 480); }
  /** Turns recordings of "Nikhil, unlock" into examples. They are the words that at least three recordings have in common. Returns how many there were. */
  int unlockFrom(List<short[]> all, boolean b, boolean key) throws Exception {
    List<short[]> l = new ArrayList<>(); ExecutorService side = Executors.newFixedThreadPool(4); try {
      List<Future<?>> work = new ArrayList<>(); for (short[] a : all) if (!sounds.containsKey(a)) work.add(side.submit(() -> { try (Wake w = new Wake(asset("ear/name.onnx"), asset("ear/look.bin"))) { pass(w, a); sounds.put(a, new ArrayList<>(w.steps)); } return null; })); for (Future<?> f : work) f.get();
      List<List<float[]>> heard = new ArrayList<>(); for (short[] a : all) heard.add(sounds.get(a)); double[] fit = new double[all.size()]; int[][] at = Wake.common(all, heard, fit); StringBuilder t = new StringBuilder(); List<Integer> good = new ArrayList<>(); for (int i = 0; i < at.length; i++) { t.append(i > 0 ? ", " : " ").append(at[i] == null ? "-" : at[i][0] / 16 + " to " + at[i][1] / 16 + " (" + Math.round(fit[i] * 100) + ")"); if (at[i] != null && fit[i] < .42) good.add(i); }
      note("unlock: the same words are at" + t); good.sort(Comparator.comparingDouble(i -> fit[i])); while (good.size() > 5) good.remove(5); if (good.size() < 3) { if (!lesson) sounds.clear(); return good.size(); }
      work.clear(); for (int i : good) { short[] a = all.get(i); l.add(a); work.add(side.submit(() -> { made.put(a, pieces(a, at[i], b)); return null; })); } for (Future<?> f : work) f.get();
    } finally { side.shutdown(); }
    int many = l.size(); double[][] d = new double[many][many]; for (int i = 0; i < many; i++) for (int k = 0; k < many; k++) if (i != k) d[i][k] = Wake.apart(made.get(l.get(i))[0], sounds.get(l.get(k)));
    int[] fit = Wake.alike(d, .45, 4); StringBuilder far = new StringBuilder(); for (double[] x : d) { far.append(" /"); for (double y : x) far.append(' ').append(Math.round(y * 100)); } note("unlock: alike are " + Arrays.toString(fit) + " of" + far); if (fit.length < 3) { if (!lesson) { made.clear(); sounds.clear(); } return fit.length; }
    List<Wake.Example> keep = new ArrayList<>(), words = new ArrayList<>(); List<short[]> mine = new ArrayList<>(); for (int i : fit) { mine.add(l.get(i)); Wake.Example[] e = made.get(l.get(i)); keep.add(e[0]); if (e[1] == null) continue; double s = 0; for (int k : fit) if (k != i) s += Wake.apart(e[1], sounds.get(l.get(k))); s /= fit.length - 1; note("the word alone: " + Math.round(s * 100)); if (s < .45) words.add(e[1]); }
    if (!lesson) { made.clear(); sounds.clear(); }
    synchronized (this) { int old = 0; if (unlocks != null) for (Wake.Example e : unlocks.known) if (e.buds != b || !e.found && old++ < 4) keep.add(e); } keep.addAll(0, words); unlockWays(keep); Brain.prefs(this).edit().putString("unlocks", Wake.pack(keep)).apply(); note("knows your unlock: " + unlocksKnown(false) + ", in the earbuds " + unlocksKnown(true) + ", " + keep.size() + " examples");
    Who w = whose; if (w != null && key) { List<float[]> p = new ArrayList<>(); for (short[] a : mine) { float[] q = w.whole(a); if (q != null) p.add(q); } int n = w.trust(p, b); if (n > 0) Brain.prefs(this).edit().putString("keys", w.packKeys()).apply(); note(n + " of them are keys now: " + w.keys(false) + ", in the earbuds " + w.keys(true)); }
    return mine.size();
  }

  /** Test aid, only while it is switched on over USB: the sound of a request on a locked phone. It stays on this phone. */
  private void trace(short[] a, String what) {
    if (a.length == 0 || taped || !android.util.Log.isLoggable("Jarvis", android.util.Log.DEBUG)) return; java.nio.ByteBuffer b = java.nio.ByteBuffer.allocate(a.length * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN); b.asShortBuffer().put(a);
    try (FileOutputStream o = new FileOutputStream(new File(getExternalFilesDir(null), "try-" + new SimpleDateFormat("HHmmss", Locale.US).format(new Date()) + "-" + (Buds.on ? "b" : "p") + what + ".pcm"))) { o.write(b.array()); } catch (IOException e) { /* only a test aid */ }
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
  private List<short[]> before; // the last second of a sound that was looked at while asleep
  private String keep(List<short[]> p, String t) { int n = 0; for (short[] x : p) n += x.length; last = new short[n]; n = 0; for (short[] x : p) { System.arraycopy(x, 0, last, n, x.length); n += x.length; } return t; }
  private static String text(String json) { try { return new JSONObject(json).optString("text"); } catch (JSONException e) { return ""; } }

  String tongue() { return tongue; }
  /** What it said last, for "say that again". */
  String last() { synchronized (history) { for (String[] x : history) if (!x[1].isEmpty() && !x[1].equals("Done.")) return x[1]; } return ""; }
  /** In a test at night nothing may ring or speak by itself. */
  static boolean still(Context c) { return android.util.Log.isLoggable("Jarvis", android.util.Log.DEBUG) && (flag(c, "hush") || flag(c, "dry")); }
  /** A switch for tests, only a file. It counts for five minutes, so that a forgotten one does not keep Nikhil silent. */
  private static boolean flag(Context c, String name) { long m = new File(c.getExternalFilesDir(null), name).lastModified(); return m > 0 && Math.abs(System.currentTimeMillis() - m) < 300000; }
  private volatile boolean belled; // it listens only because something rings
  /** Something rings: now "stop" and "snooze" work without the name in front. */
  void bell() { if (!awake) belled = true; awake = true; strays = 0; fuse = 0; used = SystemClock.elapsedRealtime(); mode = 2; heard = "Say stop or snooze"; }
  /** Says something that nobody asked for, such as the words of a reminder. Not in the middle of a talk. */
  void announce(String t) { if (talking || busy() || asking != null || calling) return; try { say(t); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } }

  private volatile long asked;
  private String tell(String t) {
    String id = UUID.randomUUID().toString(), l = Tongue.of(t); speaking.put(id, new CountDownLatch(1)); saying = t; asked = SystemClock.elapsedRealtime(); if (echo != null) try { echo.setEnabled(true); } catch (RuntimeException e) { echo = null; }
    talking = true; unsaid = false; status = "Speaking"; mode = 4; TextToSpeech e1 = engine(l); warmed.put(l, asked); for (TextToSpeech e : engines.values()) if (e != e1 && e.isSpeaking()) e.stop(); if (buds != null) e1.setAudioAttributes(Bell.now != null && !still(this) ? Bell.LOUD : buds.voice());
    if (e1.speak(t, TextToSpeech.QUEUE_FLUSH, soft(), id) != TextToSpeech.SUCCESS) { speaking.remove(id); talking = false; } return id;
  }
  private void say(String x) throws InterruptedException {
    if (still(this) && flag(this, "mute")) { note("says: " + Tongue.say(tongue, x)); return; } // many tests in a row
    String t = Tongue.say(tongue, x), id = tell(t); try { CountDownLatch l = speaking.get(id); if (l != null) l.await(40, TimeUnit.SECONDS); if (unsaid && !Tongue.of(t).equals("en")) { note("that voice needs the internet"); id = tell(Tongue.latin(t)); l = speaking.get(id); if (l != null) l.await(40, TimeUnit.SECONDS); } Thread.sleep(120); } finally { talking = false; note("spoke, " + (SystemClock.elapsedRealtime() - asked) + " ms in all"); mode = awake ? 2 : 1; status = awake ? "I'm listening" : "Say \"Nikhil\""; }
  }
  /** Ask the user something and wait for the next phrase. */
  Tongue.Said answer(String q) throws InterruptedException { heard = Tongue.say(tongue, q); BlockingQueue<Tongue.Said> b = new LinkedBlockingQueue<>(); say(q); asking = b; mode = 2; status = "Waiting for your answer"; try { return b.poll(12, TimeUnit.SECONDS); } finally { asking = null; mode = 3; } }
  String words(String q) throws InterruptedException { Tongue.Said s = answer(q); if (s == null || s.text.isEmpty()) return null; String[] c = s.steps != null && s.steps.size() == 1 ? s.steps.get(0) : null; return c != null && (c[0].equals("stop") || c[0].equals("talk") && c[1].equals("nothing")) ? null : s.text; } // "never mind" is not an answer
  /** Only a clear yes counts, in any of the four languages. An unclear answer is asked for once more. */
  boolean confirm(String q) throws InterruptedException {
    for (int go = 0; go < 2; go++) { Tongue.Said y = answer(q + " Yes or no?"); if (y == null) return false; boolean yes = false, no = false; for (String l : langs()) if (y.all.containsKey(l)) { int k = Tongue.yes(l, y.all.get(l)); yes |= k > 0; no |= k < 0; } int r = yes == no ? 0 : yes ? 1 : -1; note("answer: " + y.all + " = " + r); if (r != 0) return r > 0; } return false;
  }

  /** This phone switches screen control off in Settings, the Play Store and Termux, and gives it back about nine seconds after you leave them. */
  Hands hands() throws Sorry {
    for (int i = 0; Hands.me == null && Hands.had && i < 44 && !Thread.currentThread().isInterrupted(); i++) { if (i == 2) heard = "One moment, your phone paused screen control"; SystemClock.sleep(250); }
    Hands h = Hands.me; if (h == null) throw new Sorry(Hands.had ? "Your phone doesn't let me press anything while Settings, the Play Store or Termux is open. Go to the home screen yourself, then ask me again." : "Screen control is off. Please allow it in the Nikhil app."); return h;
  }
  private boolean locked() { return getSystemService(KeyguardManager.class).isKeyguardLocked(); }
  /** A locked phone: lights up the screen, brings up the unlock page and waits until you have unlocked it. Then the request goes on. */
  void unlocked() throws Sorry {
    PowerManager pm = getSystemService(PowerManager.class); boolean dark = !pm.isInteractive(); if (!locked() && !dark) return; PowerManager.WakeLock light = null;
    try { light = pm.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP, "jarvis:door"); light.acquire(18000); } catch (RuntimeException e) { note("no light: " + e); }
    try {
      if (dark) SystemClock.sleep(300); if (!locked()) return; Hands h = hands(); boolean has = Latch.has(this), mine = trusted && has, typed = false; trusted = false; String ask = !has || mine ? "Please unlock your phone." : keys(Buds.on) < 2 ? "Please unlock it yourself this time. I'm learning your voice." : "I'm not sure that was you. Please unlock it yourself."; heard = mine ? "Unlocking" : Tongue.say(tongue, ask); h.startActivity(new Intent(this, Door.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION)); if (has && !mine) note("not sure enough whose voice that was, so the phone stays locked");
      if (mine && !still(this)) { byte[] d = Latch.open(this); if (d != null) try { int r = h.dial(d, Latch.way(this)); typed = r != 0; if (r == 1) Latch.tried(this, true); else if (r < 0 || r > 1 && !Latch.tried(this, false)) { Latch.forget(this); note("that did not open it, so it is forgotten"); throw new Sorry("Your PIN didn't open the phone, so I threw it away. Please type it in again under Settings, Voice unlock."); } } catch (InterruptedException e) { Thread.currentThread().interrupt(); } finally { Arrays.fill(d, (byte) 0); } }
      for (int n = 0; n < 75 && locked() && !Thread.currentThread().isInterrupted(); n++) {
        SystemClock.sleep(200); if (n == 5 && android.util.Log.isLoggable("Jarvis", android.util.Log.DEBUG)) note("lock page: " + h.lockPage()); if (n == 9) note("screen on " + pm.isInteractive() + ", unlock page " + Door.up);
        if (n == 9 && !Door.up) { android.util.DisplayMetrics d = getResources().getDisplayMetrics(); h.touch(d.widthPixels / 2f, d.heightPixels * .8f, d.widthPixels / 2f, d.heightPixels * .25f, 250, 1); } // the way your finger does it
        if (n == (has && !mine ? 7 : 10) && locked()) tell(Tongue.say(tongue, ask)); // your face may have done it by now
      }
      if (locked()) throw new Sorry(Thread.currentThread().isInterrupted() ? "" : "Okay, your phone is still locked."); if (typed) synchronized (marks) { marks.clear(); } else yours(); SystemClock.sleep(350);
    } finally { if (light != null && light.isHeld()) light.release(); }
  }
  /** The accessibility service may open apps while Nikhil is in the background. */
  void go(Intent i) throws Sorry {
    unlocked(); try { hands().startActivity(pick(i).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (ActivityNotFoundException e) { throw new Sorry("I can't find an app for that."); }
  }
  /** When several apps can do it, Android stops and asks which one. Nikhil takes the usual one, unless you chose one yourself. */
  private Intent pick(Intent i) {
    if (i.getPackage() != null || i.getComponent() != null || i.getSelector() != null) return i; try {
      PackageManager pm = getPackageManager(); List<ResolveInfo> l = pm.queryIntentActivities(i, PackageManager.MATCH_DEFAULT_ONLY); ResolveInfo d = pm.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY); if (l.size() < 2 || d == null) return i; for (ResolveInfo x : l) if (x.activityInfo.packageName.equals(d.activityInfo.packageName)) return i;
      String u = String.valueOf(i.getData()), want = "vnd.android.cursor.dir/calls".equals(i.getType()) ? getSystemService(android.telecom.TelecomManager.class).getDefaultDialerPackage() : u.contains("youtube.com") ? "com.google.android.youtube" : u.contains("google.com/maps") || u.startsWith("geo:") ? "com.google.android.apps.maps" : u.startsWith("mailto:") ? "com.google.android.gm" : u.startsWith("http") ? "com.android.chrome" : null;
      ResolveInfo own = null; for (ResolveInfo x : l) { if (x.activityInfo.packageName.equals(want)) { own = x; break; } if (own == null && (x.activityInfo.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0) own = x; } if (own == null) own = l.get(0); note("several apps, took " + own.activityInfo.packageName); return i.setPackage(own.activityInfo.packageName);
    } catch (RuntimeException e) { return i; }
  }
  /** Presses what you chose by its number, and asks first when that sends, pays or deletes something. */
  String press(Hands.Item e, boolean hold) throws Exception {
    Hands h = hands(); boolean same = e.n.refresh(), none = e.name.equals(Hands.NAMELESS); String l = Hands.label(e.n), name = none ? "a button without a name" : e.name.split("[,\\n]")[0]; if (!same || !l.equals(e.own) && Commands.RISKY.matcher(l).find()) throw new Sorry("The screen just changed. Please look again.");
    boolean risky = none ? h.chat() && e.box.centerY() > getResources().getDisplayMetrics().heightPixels * .45 : e.name.split("[ ,]+").length <= 4 && Commands.RISKY.matcher(e.name).find(); if (risky && !hold && !e.n.isEditable() && !confirm("Tap " + name + "?")) return "Okay, I won't."; h.ring(e.n, 500); if (!(hold ? h.hold(e.n, e.box) : h.click(e.n))) throw new Retry("I couldn't press that."); note("pressed " + (hold ? "long: " : ": ") + name); return "Tapped " + name + ".";
  }
  /** Reads something out, for texts that take longer. */
  void aloud(String t) throws InterruptedException { say(t); mode = 4; }
  private String global(int a) throws Sorry { unlocked(); hands().performGlobalAction(a); return "Done."; }

  private static final java.util.regex.Pattern NTH = java.util.regex.Pattern.compile("(?i)(.+?)(?:'s)?(?: (?:on|at|with))?(?: (?:his|her|the|their))? (first|second|third|fourth|last|other|1st|2nd|3rd|4th)(?: (?:number|one|phone))?");
  /** The contact and the number to use. With several numbers it is the one you name ("the second number"), else the one you took last time, else Nikhil asks once. The third part says how it ends, only when there is more than one. */
  private String[] contact(String heard) throws Exception {
    Map<String, List<String>> all = checkSelfPermission(android.Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED ? Apps.contacts(this) : new HashMap<>(); java.util.regex.Matcher w = NTH.matcher(heard.trim()); boolean nth = w.matches() && Commands.best(heard, all.keySet(), .99) == null;
    String name = person(nth ? w.group(1) : heard), key = "number " + name; List<String> n = all.get(name); if (n == null || n.isEmpty()) throw new Sorry(name + " has no phone number."); if (n.size() == 1) return new String[]{name, n.get(0)};
    String old = Brain.prefs(this).getString(key, ""); int k = nth ? More.which(Collections.singletonList(w.group(2)), n, old) : n.indexOf(old);
    for (int go = 0; k < 0 && go < 2; go++) {
      StringBuilder q = new StringBuilder(); for (int i = 0; i < n.size() && i < 4; i++) q.append(i > 0 ? ". " : "").append(i + 1).append(", ").append(More.end(n.get(i))); Tongue.Said y = answer(name + " has " + n.size() + " numbers: " + q + ". Which one?"); if (y == null) break;
      List<String> x = new ArrayList<>(y.all.values()); x.add(y.text); k = More.which(x, n, old); note("number " + (k + 1) + " of " + n.size()); if (k < 0 && x.stream().anyMatch(z -> z.matches("(?i)(?:.* )?(?:stop|cancel|nothing|never mind|leave it|no)(?: .*)?"))) break;
    }
    if (k < 0) throw new Sorry("I didn't hear which number, so I stopped."); Brain.prefs(this).edit().putString(key, n.get(k)).apply(); return new String[]{name, n.get(k), More.end(n.get(k))};
  }
  /** "ravi where are you": the name first, then what to tell. */
  private String[] split(String who, String text) {
    String[] w = who.trim().split("\\s+"); if (!text.isEmpty() || w.length < 2 || checkSelfPermission(android.Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return new String[]{who, text}; Set<String> all = new LinkedHashSet<>(); for (String n : Apps.contacts(this).keySet()) { all.add(n); all.add(n.split(" ")[0]); } if (Commands.best(who, all, 0.93) != null) return new String[]{who, text};
    for (int n = Math.min(4, w.length - 1); n > 0; n--) { String head = String.join(" ", Arrays.copyOf(w, n)); String hit = Commands.best(head, all, 0.93); if (hit == null && !Tongue.of(head).equals("en")) hit = Tongue.match(head, all); if (hit != null) return new String[]{head, String.join(" ", Arrays.copyOfRange(w, n, w.length)).replaceFirst("(?i)^(?:that|saying|to say) ", "")}; } return new String[]{who, text};
  }
  /** The place you named, else your own city. It asks for that once. Null when you don't say it. */
  String city(String given) throws Exception {
    if (!given.isEmpty()) return given; String c = Brain.prefs(this).getString("city", ""); for (int go = 0; c.isEmpty() && go < 2; go++) { String x = words(go == 0 ? "Which city are you in?" : "I can't find that place. Which city are you in?"); if (x == null) return null; Places p = Brain.place(x); if (p != null) Brain.prefs(this).edit().putString("city", c = p.name).apply(); } return c.isEmpty() ? null : c;
  }
  /** The contact you mean, by name. */
  String person(String heard) throws Exception {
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
    return name;
  }

  private final Deeds deeds = new Deeds(this);
  private String act(String[] c, String heard) throws Exception { String r = c == null ? null : deeds.act(c, heard); return r != null ? r : act1(c, heard); }
  String act1(String[] c, String heard) throws Exception {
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
      case "unlock": if (!locked() && getSystemService(PowerManager.class).isInteractive()) return "Your phone is already unlocked."; pardon = SystemClock.elapsedRealtime(); /* now you use it and talk to others: no "once more?" */ knowsNow = false; unlocked(); return knowsNow ? "Got it. From now on I open it when I hear you." : "Done.";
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
      case "search": { String q = Uri.encode(a), where = String.valueOf(c[2]).toLowerCase(Locale.ROOT);
        go(new Intent(Intent.ACTION_VIEW).setPackage(where.contains("play") ? "com.android.vending" : null).setData(Uri.parse(where.contains("you") ? "https://www.youtube.com/results?search_query=" + q : where.contains("play") ? "market://search?q=" + q : where.contains("map") ? "geo:0,0?q=" + q : "https://www.google.com/search?q=" + q))); if (where.contains("you")) { Thread.sleep(300); hands().results(a); } return "Searching for " + a + "."; }
      case "navigate": go(new Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=" + Uri.encode(a)))); return "Opening directions to " + a + ".";
      case "open": {
        Map<String, String> apps = Apps.all(this); String n = Commands.best(a, apps.keySet(), 0.72); if (n == null && !Tongue.of(heard).equals("en")) n = Tongue.match(a, apps.keySet());
        if (n == null) { apps = Apps.look(this); n = Commands.best(a, apps.keySet(), 0.72); } // perhaps it is brand new
        if (n == null) throw new Retry("I can't find an app called " + a + ".");
        if (Commands.MONEY.matcher(apps.get(n) + " " + n).find()) throw new Sorry(n + " is a payment or banking app, so I leave that to you.");
        go(getPackageManager().getLaunchIntentForPackage(apps.get(n))); return "Opening " + n + ".";
      }
      case "call": {
        unlocked(); String[] p = contact(a); if (!confirm("Call " + p[0] + (p.length > 2 ? ", the number ending in " + p[2] : "") + "?")) return "Okay, I won't call.";
        if (checkSelfPermission(android.Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) throw new Sorry("Please allow phone calls for Nikhil in Settings.");
        go(new Intent(Intent.ACTION_CALL, Uri.fromParts("tel", p[1], null)).putExtra("android.telecom.extra.START_CALL_WITH_SPEAKERPHONE", c.length > 2 && c[2].equals("speaker"))); return "Calling " + p[0] + ".";
      }
      case "message": {
        unlocked(); Hands h = hands(); String[] cut = split(a, c.length > 2 ? c[2] : ""), p = contact(cut[0]); String body = cut[1];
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
      case "answer": if (Build.VERSION.SDK_INT < 31 || am.getMode() != AudioManager.MODE_RINGTONE) throw new Sorry("Nobody is calling right now."); hands().performGlobalAction(Hands.GLOBAL_ACTION_KEYCODE_HEADSETHOOK); return "Done.";
      case "quicksettings": return global(Hands.GLOBAL_ACTION_QUICK_SETTINGS);
      case "ringer": try { am.setRingerMode(a.contains("vibrat") ? AudioManager.RINGER_MODE_VIBRATE : a.contains("silent") ? AudioManager.RINGER_MODE_SILENT : AudioManager.RINGER_MODE_NORMAL); return "Done."; } catch (SecurityException e) { throw new Retry("this phone does not allow that directly, use quicksettings"); }
      case "link": if (!a.matches("https://[^\\s]+")) throw new Retry("that is not a web address."); if (Commands.MONEY.matcher(Uri.parse(a).getHost()).find()) throw new Sorry("That is a payment or banking page, so I leave that to you."); go(new Intent(Intent.ACTION_VIEW, Uri.parse(a))); return "Opening the page.";
      case "email": { String[] m = (c.length > 2 ? c[2] : "").split("\\|", 2); go(new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + Uri.encode(a) + "?subject=" + Uri.encode(m[0].trim()) + "&body=" + Uri.encode(m.length > 1 ? m[1].trim() : "")))); return "Opening your email."; }
      case "calendar": { Intent i = new Intent(Intent.ACTION_INSERT, android.provider.CalendarContract.Events.CONTENT_URI).putExtra(android.provider.CalendarContract.Events.TITLE, a); try { i.putExtra(android.provider.CalendarContract.EXTRA_EVENT_BEGIN_TIME, new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ENGLISH).parse(c.length > 2 ? c[2].trim() : "").getTime()); } catch (java.text.ParseException e) { /* you choose the time */ } go(i); return "Opening your calendar. Check it and press save."; }
      case "sms": {
        unlocked(); Hands h = hands(); String[] cut = split(a, c.length > 2 ? c[2] : ""), p = contact(cut[0]); String body = cut[1]; if (body.isEmpty()) { body = words("What should I say to " + p[0] + "?"); if (body == null) return "I didn't hear a message, so I stopped."; }
        if (!confirm("Send " + p[0] + " by SMS: " + body + "?")) return "Okay, I won't send it."; go(new Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", p[1], null)).putExtra("sms_body", body));
        for (int i = 0; i < 14; i++) { Thread.sleep(400); AccessibilityNodeInfo s = h.sendButton(); if (s == null) continue; Thread.sleep(300); h.click(s); Thread.sleep(1200); return "I pressed send, but please check that it went."; }
        throw new Sorry("Your messages app didn't show the send button, so nothing was sent.");
      }
      case "screenshot": hands().performGlobalAction(Hands.GLOBAL_ACTION_TAKE_SCREENSHOT); return "Done.";
      case "settings": {
        Map<String, String> m = new HashMap<>(); m.put("wifi", "android.settings.WIFI_SETTINGS"); m.put("bluetooth", "android.settings.BLUETOOTH_SETTINGS"); m.put("display", "android.settings.DISPLAY_SETTINGS"); m.put("sound", "android.settings.SOUND_SETTINGS"); m.put("battery", "android.intent.action.POWER_USAGE_SUMMARY"); m.put("location", "android.settings.LOCATION_SOURCE_SETTINGS"); m.put("apps", "android.settings.APPLICATION_SETTINGS"); m.put("data", "android.settings.DATA_USAGE_SETTINGS"); m.put("hotspot", "android.settings.WIRELESS_SETTINGS"); m.put("airplane", "android.settings.AIRPLANE_MODE_SETTINGS"); m.put("storage", "android.settings.INTERNAL_STORAGE_SETTINGS"); m.put("security", "android.settings.SECURITY_SETTINGS"); m.put("language", "android.settings.LOCALE_SETTINGS"); m.put("date", "android.settings.DATE_SETTINGS"); m.put("keyboard", "android.settings.INPUT_METHOD_SETTINGS"); m.put("accessibility", "android.settings.ACCESSIBILITY_SETTINGS"); m.put("about", "android.settings.DEVICE_INFO_SETTINGS"); m.put("nfc", "android.settings.NFC_SETTINGS");
        go(new Intent(m.getOrDefault(a, "android.settings.SETTINGS"))); return "Opening settings.";
      }
      case "web": return Brain.ask(this, "web", a + (tongue.equals("en") ? "" : "\n(Answer in " + Tongue.name(tongue) + ", in its own letters.)"), null);
      case "remember": {
        if (a.matches("(?i).*(password|passcode|\\bpin\\b|\\botp\\b|\\bcvv\\b|card number).*|.*\\d{8,}.*")) throw new Sorry("I don't keep passwords, codes or long numbers."); String m = Brain.prefs(this).getString("memory", "");
        m = m.isEmpty() ? a : m + "; " + a; if (m.length() > 3000) m = m.substring(m.length() - 3000); Brain.prefs(this).edit().putString("memory", m).apply(); return "I'll remember that.";
      }
      case "claude": return claude(a);
      case "forget": Brain.prefs(this).edit().remove("memory").apply(); return "I've forgotten everything you asked me to remember.";
      case "routine": { Routine r = new Routine(); r.name = a; r.steps.addAll(Routine.split(c[2])); Routine.put(this, a, r); return "Saved. Say " + a + " to run it."; }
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
