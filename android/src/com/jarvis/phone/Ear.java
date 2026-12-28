package com.jarvis.phone;
import android.content.*;
import android.media.AudioFormat;
import android.os.*;
import android.speech.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/** Hears one phrase in one language with a recogniser on this phone. It gets the sound while you are still talking, so it is ready when you stop. */
final class Ear {
  /** The sound of one phrase. Several ears can listen to it, and an ear that has to start again hears it from the beginning. */
  static final class Sound {
    private final ArrayList<short[]> parts = new ArrayList<>(); private boolean ended;
    synchronized void put(short[] x) { if (x.length > 0 && !ended) { parts.add(x); notifyAll(); } }
    synchronized void end() { ended = true; notifyAll(); }
    synchronized short[] get(int i) throws InterruptedException { while (i >= parts.size() && !ended) wait(); return i < parts.size() ? parts.get(i) : null; }
  }
  static final int RATE = 16000; private static final Handler MAIN = new Handler(Looper.getMainLooper());
  final String lang; final long born = SystemClock.elapsedRealtime(); volatile long at, seg; volatile String part = "", detected = ""; volatile int error; volatile float sure = -1;
  private final Context c; private final Sound sound; private final boolean local; private final ArrayList<String> hints, others;
  private final List<List<String>> segs = new ArrayList<>(); private final CountDownLatch done = new CountDownLatch(1);
  private volatile boolean dropped; volatile boolean enough; private SpeechRecognizer sr; private ParcelFileDescriptor in; private int tries; // these three only on the main thread

  /** local: the recogniser that never uses the internet. others: languages it may switch to by itself, or null. */
  Ear(Context c, Sound sound, String lang, boolean local, ArrayList<String> hints, ArrayList<String> others) {
    this.c = c; this.sound = sound; this.lang = lang; this.local = local; this.hints = hints; this.others = others; if (Build.VERSION.SDK_INT < 33) done.countDown(); else MAIN.post(this::open);
  }
  private void open() {
    if (dropped) return; int go = ++tries;
    try {
      ParcelFileDescriptor[] pipe = ParcelFileDescriptor.createPipe(); in = pipe[0]; sr = local ? SpeechRecognizer.createOnDeviceSpeechRecognizer(c) : SpeechRecognizer.createSpeechRecognizer(c);
      sr.setRecognitionListener(new RecognitionListener() {
        private void add(Bundle r) { List<String> l = r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION); float[] f = r.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES); if (l != null && !l.isEmpty() && !l.get(0).trim().isEmpty()) { if (!local) lost = 0; synchronized (segs) { segs.add(l); } seg = SystemClock.elapsedRealtime(); JarvisService.note("sure " + (local ? "near" : lang.substring(0, 2)) + ": " + l); if (f != null && f.length > 0) sure = f[0]; part = ""; } }
        public void onResults(Bundle r) { if (go != tries) return; add(r); over1(); } public void onSegmentResults(Bundle r) { if (go == tries) add(r); } public void onEndOfSegmentedSession() { if (go == tries) over1(); }
        public void onError(int e) { if (go == tries) failed(e); }
        public void onPartialResults(Bundle r) { List<String> l = r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION); if (go == tries && l != null && !l.isEmpty() && !l.get(0).trim().isEmpty()) { if (!local) lost = 0; if (!part.equals(l.get(0))) JarvisService.note("so far " + (local ? "near" : lang.substring(0, 2)) + ": " + l.get(0)); part = l.get(0); } }
        public void onLanguageDetection(Bundle r) { detected = r.getString(SpeechRecognizer.DETECTED_LANGUAGE) + " " + r.getInt(SpeechRecognizer.LANGUAGE_DETECTION_CONFIDENCE_LEVEL); }
        public void onReadyForSpeech(Bundle x) {} public void onBeginningOfSpeech() {} public void onRmsChanged(float x) {} public void onBufferReceived(byte[] x) {} public void onEndOfSpeech() {} public void onEvent(int a, Bundle x) {}
      });
      Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
          .putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang).putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5).putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
          .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, in).putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
          .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT).putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, RATE)
          .putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, RecognizerIntent.EXTRA_AUDIO_SOURCE); // without this, supplied audio comes back blank
      if (hints != null) i.putStringArrayListExtra(RecognizerIntent.EXTRA_BIASING_STRINGS, hints);
      if (others != null && Build.VERSION.SDK_INT >= 34) i.putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION, true).putStringArrayListExtra(RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES, others)
          .putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_SWITCH, RecognizerIntent.LANGUAGE_SWITCH_QUICK_RESPONSE).putStringArrayListExtra(RecognizerIntent.EXTRA_LANGUAGE_SWITCH_ALLOWED_LANGUAGES, others);
      sr.startListening(i);
      new Thread(() -> { try (OutputStream o = new ParcelFileDescriptor.AutoCloseOutputStream(pipe[1])) {
        short[] x; for (int n = 0; !dropped && !enough && go == tries && (x = sound.get(n)) != null; n++) write(o, x); if (!dropped) write(o, new short[RATE]);
      } catch (IOException | InterruptedException e) { /* the recogniser stopped reading early */ } }, "ear").start();
    } catch (Exception e) { android.util.Log.w("Jarvis", "recogniser", e); error = -1; shut(); done.countDown(); }
  }
  /** The phone allows one recogniser at a time. When it is still busy or fell over, try again with the same sound. */
  private void failed(int e) {
    error = e; if (!local && (e == SpeechRecognizer.ERROR_NETWORK || e == SpeechRecognizer.ERROR_NETWORK_TIMEOUT)) lost = SystemClock.elapsedRealtime(); JarvisService.note("recogniser " + lang + " error " + e + ", try " + tries); shut();
    if (!dropped && tries < 9 && (e == SpeechRecognizer.ERROR_RECOGNIZER_BUSY || e == SpeechRecognizer.ERROR_SERVER_DISCONNECTED || e == SpeechRecognizer.ERROR_CLIENT || e == SpeechRecognizer.ERROR_TOO_MANY_REQUESTS)) MAIN.postDelayed(this::open, Math.min(80L * tries, 250)); else over1();
  }
  private void shut() { if (sr != null) try { sr.destroy(); } catch (RuntimeException e) { /* already gone */ } sr = null; if (in != null) try { in.close(); } catch (IOException e) { /* already closed */ } in = null; }
  private static void write(OutputStream o, short[] x) throws IOException { java.nio.ByteBuffer b = java.nio.ByteBuffer.allocate(x.length * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN); b.asShortBuffer().put(x); o.write(b.array()); }
  private void over1() { at = SystemClock.elapsedRealtime(); done.countDown(); }
  boolean over() { return done.getCount() == 0; }
  /** Has it written down everything since then? With silence behind the words it does that without an end. */
  boolean sure(long since) { return over() || since > 0 && seg > since && part.isEmpty(); }
  /** No more sound for this one: it finishes and makes room for the next language. */
  void finish() { enough = true; }
  /** The words so far. */
  String text() { synchronized (segs) { StringBuilder b = new StringBuilder(); for (List<String> l : segs) b.append(l.get(0)).append(' '); return over() && b.length() > 0 ? b.toString().trim() : b.append(part).toString().trim(); } }
  boolean ready(long ms) throws InterruptedException { return done.await(ms, TimeUnit.MILLISECONDS); }
  /** What it heard, best guess first. Empty when it heard nothing. */
  List<String> heard() {
    synchronized (segs) {
      if (segs.size() == 1) return new ArrayList<>(segs.get(0)); StringBuilder b = new StringBuilder(); for (List<String> l : segs) b.append(l.get(0)).append(' ');
      return b.length() > 0 ? new ArrayList<>(Collections.singletonList(b.toString().trim())) : part.isEmpty() ? new ArrayList<>() : new ArrayList<>(Collections.singletonList(part));
    }
  }
  private static volatile long lost; // when Google was last out of reach
  /** No internet a moment ago, and nothing has come from Google since. */
  static boolean cut() { return lost > 0 && SystemClock.elapsedRealtime() - lost < 60000; }
  /** Always call this when you are done with an ear: one that stays open blocks all the next ones. */
  void drop() { dropped = true; MAIN.post(() -> { shut(); done.countDown(); }); }
}
