package com.jarvis.phone;
import android.os.*;
import android.speech.tts.*;
import java.io.*;
import java.nio.*;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.*;
import org.vosk.Recognizer;

/** Test aid, only in test mode over USB. Makes recordings with the phone's own Indian voices, silently, and measures what Nikhil hears in them.
 *  One job per line in probe.txt: clip|name|language|voice number|words, then wake|name (is its name caught?) or hear|name (which words and language?). */
final class Probe {
  static void run(JarvisService s, TextToSpeech tts, Map<String, CountDownLatch> speaking, File jobs, short[] air) throws Exception {
    File dir = jobs.getParentFile(); for (String line : Files.readAllLines(jobs.toPath())) { String[] p = line.split("\\|"); if (p[0].equals("voices")) { voices(tts); continue; } if (p[0].equals("tree")) { if (Hands.me != null) Hands.me.tree(p[1].equals("quick"), p[2], p.length > 3 ? p[3] : "-"); continue; } if (p[0].equals("door")) { for (int i = 0; i < Integer.parseInt(p[1]) * 2; i++) { Thread.sleep(500); if (Hands.me != null && Door.up) JarvisService.note("probe lock page: " + Hands.me.lockPage()); } continue; } if (p[0].equals("type")) { JarvisService.typed.offer(p[1]); continue; } if (p[0].equals("rings")) { Plan.Item i = Plan.add(s, p[1], p.length > 3 ? p[3] : "", System.currentTimeMillis() + Long.parseLong(p[2]) * 1000, "", Long.parseLong(p[2]), p.length > 4 ? p[4] : "en"); JarvisService.note("probe planned " + i.id); continue; } if (p[0].equals("speed")) { speed(s, tts, speaking); continue; } if (p[0].equals("try")) { try { attempt(s, dir, p, air); } catch (IOException | RuntimeException e) { JarvisService.note("probe " + line + " failed: " + e); } continue; } if (p[0].equals("names")) { List<short[]> l = new ArrayList<>(); List<Boolean> b = new ArrayList<>(); for (String x : p[1].split(",")) { File r = new File(dir, "read-" + x + ".pcm"); if (r.exists()) { l.add(read(r)); b.add(x.matches("(T\\.)?b-.*")); } } s.forget(); long t0 = SystemClock.elapsedRealtime(); JarvisService.note("probe names: " + s.study(l, b) + " of " + l.size() + " alike, " + (SystemClock.elapsedRealtime() - t0) + " ms"); continue; } if (p[0].equals("voice")) { List<short[]> l = new ArrayList<>(); List<Boolean> b = new ArrayList<>(); for (String x : p[1].split(",")) { File r = new File(dir, "read-" + x + ".pcm"); if (r.exists()) { l.add(read(r)); b.add(x.matches("(T\\.)?b-.*")); } } JarvisService.note("probe voice: " + s.voiceOf(l, b)); continue; } if (p.length < 2) continue; File f = new File(dir, "clip-" + p[1] + ".pcm");
      try { if (p[0].equals("clip")) clip(s, tts, speaking, f, p); else if (f.exists() && p[0].equals("wake")) wake(s, p[1], read(f)); else if (f.exists() && p[0].equals("hear")) hear(s, p[1], read(f)); else if (f.exists() && p.length > 3 && p[0].equals("room")) room(s, p, read(f), air); } catch (IOException | RuntimeException e) { JarvisService.note("probe " + line + " failed: " + e); } }
    JarvisService.voice(tts, "en"); JarvisService.note("probe finished");
  }
  /** How long does each voice take to start: again and again, after a change, and with an engine of its own? */
  private static void speed(JarvisService s, TextToSpeech tts, Map<String, CountDownLatch> speaking) throws Exception {
    CountDownLatch up = new CountDownLatch(1); TextToSpeech two = new TextToSpeech(s, k -> up.countDown()); up.await(8, TimeUnit.SECONDS); CountDownLatch[] d = {null}; two.setOnUtteranceProgressListener(new UtteranceProgressListener() { public void onStart(String x) {} public void onDone(String x) { d[0].countDown(); } public void onError(String x) { d[0].countDown(); } });
    for (String job : "1 en-in-x-end-local,1 en-in-x-end-local,1 en-in-x-ene-local,1 en-IN-language,1 en-IN-language,1 hi-in-x-hia-local,1 en-in-x-end-local,1 hi-in-x-hia-local,1 te-in-x-tee-local,1 kn-in-x-knc-local,2 hi-in-x-hia-local,1 en-in-x-end-local,2 hi-in-x-hia-local,1 en-in-x-end-local,2 hi-in-x-hia-local".split(",")) {
      TextToSpeech e = job.startsWith("1") ? tts : two; Voice v = null; for (Voice x : tts.getVoices()) if (x.getName().equals(job.substring(2))) v = x; if (v == null) continue; long t0 = SystemClock.elapsedRealtime(); e.setVoice(v); d[0] = new CountDownLatch(1); if (e == tts) speaking.put("probe", d[0]);
      e.synthesizeToFile(job.contains("hi-") ? "ठीक है" : job.contains("te-") ? "సరే" : job.contains("kn-") ? "ಸರಿ" : "okay then", new Bundle(), new File(s.getCacheDir(), "probe.wav"), "probe"); boolean ok = d[0].await(12, TimeUnit.SECONDS); JarvisService.note("probe speed " + job + ": " + (ok ? SystemClock.elapsedRealtime() - t0 + " ms" : "no answer")); }
    two.shutdown();
  }
  private static void voices(TextToSpeech tts) { for (String l : Tongue.ALL) { StringBuilder b = new StringBuilder(); for (Voice v : tts.getVoices()) if (v.getLocale().equals(Locale.forLanguageTag(l + "-IN"))) b.append(v.getName()).append(v.isNetworkConnectionRequired() ? " online" : v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) ? " not stored" : " STORED").append("; "); JarvisService.note("probe voices " + l + ": " + b); } }
  private static void clip(JarvisService s, TextToSpeech tts, Map<String, CountDownLatch> speaking, File f, String[] p) throws Exception {
    List<Voice> l = new ArrayList<>(); for (Voice v : tts.getVoices()) if (v.getLocale().equals(Locale.forLanguageTag(p[2] + "-IN"))) l.add(v); l.sort(Comparator.comparing(Voice::getName)); if (l.isEmpty()) return; tts.setVoice(l.get(Integer.parseInt(p[3]) % l.size()));
    File w = new File(s.getCacheDir(), "probe.wav"); CountDownLatch d = new CountDownLatch(1); speaking.put("probe", d); tts.synthesizeToFile(p[4], new Bundle(), w, "probe"); boolean ok = d.await(12, TimeUnit.SECONDS); speaking.remove("probe"); if (!ok || w.length() < 100) { JarvisService.note("probe no sound for " + p[1]); return; }
    short[] a = wav(w); w.delete(); ByteBuffer b = ByteBuffer.allocate(a.length * 2 + 24000).order(ByteOrder.LITTLE_ENDIAN); b.position(8000); for (short x : a) b.putShort((short) (x / 3)); Files.write(f.toPath(), b.array());
  }
  /** room|name|wake or hear|loudness: the same in the real noise of this room, first as the microphone gives it, then cleaned. A normal voice near the phone is about 500 loud. */
  private static void room(JarvisService s, String[] p, short[] a, short[] air) throws Exception {
    double top = 0; for (int i = 0; i + 480 <= a.length; i += 480) { double e = 0; for (int k = 0; k < 480; k++) e += a[i + k] * a[i + k]; top = Math.max(top, Math.sqrt(e / 480)); } double g = Integer.parseInt(p[3]) / Math.max(1, top); int lead = 40000; short[] x = new short[lead + a.length + 9600]; for (int i = 0; i < x.length; i++) x[i] = (short) Math.max(-32768, Math.min(32767, air[i % air.length] + (i >= lead && i < lead + a.length ? a[i - lead] * g : 0)));
    short[] y = x.clone(), b = new short[480]; Clean c = new Clean(.1); for (int i = 0; i + 480 <= y.length; i += 480) { System.arraycopy(y, i, b, 0, 480); c.run(b, 480); System.arraycopy(b, 0, y, i, 480); } JarvisService.note("probe room noise by band " + Arrays.toString(c.bands()));
    for (short[] z : new short[][]{x, y}) { z = Arrays.copyOfRange(z, lead - 16000, z.length); top = 0; for (int i = 16000; i + 480 <= z.length; i += 480) { double e = 0; for (int k = 0; k < 480; k++) e += z[i + k] * z[i + k]; top = Math.max(top, Math.sqrt(e / 480)); } for (int i = 0; i < z.length; i++) z[i] = (short) Math.max(-32768, Math.min(32767, z[i] * Math.max(1, Math.min(5, 1200 / top)))); String n = p[1] + " at " + p[3] + (z.length == 0 ? "" : ""); if (p[2].equals("wake")) wake(s, n, z); else hear(s, n, z); }
  }
  /** try|name|languages|sound|loudness: what does each recogniser write for a recording of the voice test? Languages: near (the one on this phone), en, te, kn, hi. Sound: raw, lift (louder), or least_over_keep for the noise remover, with lift. loudness: 0 as it was, or how loud the voice shall be over the noise of the room, as from farther away. A sixth part plays it that many times faster. */
  private static void attempt(JarvisService s, File dir, String[] p, short[] air) throws Exception {
    short[] a = read(new File(dir, "read-" + p[1] + ".pcm")); double want = p.length > 4 ? Double.parseDouble(p[4]) : 0, top = loud(a, 0), g = want > 0 ? Math.min(1, want / top) : 1, rest = Math.sqrt(1 - g * g); int lead = 32000; short[] x = new short[lead + a.length + 8000];
    for (int i = 0; i < x.length; i++) { int j = i - lead; x[i] = (short) Math.max(-32768, Math.min(32767, j >= 0 && j < a.length ? a[j] * g + air[i % air.length] * rest : air[i % air.length])); }
    if (p[3].contains("_")) { String[] c = p[3].split("_"); Clean k = new Clean(Double.parseDouble(c[0]), Double.parseDouble(c[1]), Double.parseDouble(c[2])); short[] b = new short[480]; for (int i = 0; i + 480 <= x.length; i += 480) { System.arraycopy(x, i, b, 0, 480); k.run(b, 480); System.arraycopy(b, 0, x, i, 480); } }
    if (!p[3].equals("raw")) { double m = Math.max(1, Math.min(10, 5000 / loud(x, lead))); for (int i = 0; i < x.length; i++) x[i] = (short) Math.max(-32768, Math.min(32767, x[i] * m)); } x = Arrays.copyOfRange(x, lead - 4800, x.length);
    List<String> l = new ArrayList<>(Arrays.asList(p[2].split(","))); while (!l.isEmpty()) {
      List<String> now = new ArrayList<>(l.subList(0, Math.min(l.get(0).equals("near") ? 3 : 2, l.size()))); l.subList(0, now.size()).clear(); Ear.Sound q = new Ear.Sound(); List<Ear> e = new ArrayList<>(); for (String k : now) e.add(new Ear(s, q, k.equals("near") ? "en-IN" : k + "-IN", k.equals("near"), s.expected(), null)); long t0 = SystemClock.elapsedRealtime(); double fast = p.length > 5 ? Double.parseDouble(p[5]) : 1;
      for (int i = 0; i < x.length; i += 480) { q.put(Arrays.copyOfRange(x, i, Math.min(x.length, i + 480))); long late = t0 + (long) ((i + 480) / 16 / fast) - SystemClock.elapsedRealtime(); if (late > 0) Thread.sleep(late); } q.end(); long t1 = SystemClock.elapsedRealtime();
      for (Ear k : e) k.ready(Math.max(1, t1 + 5000 - SystemClock.elapsedRealtime())); for (int i = 0; i < e.size(); i++) { Ear k = e.get(i); JarvisService.note("try|" + p[1] + "|" + p[3] + "|" + (int) want + "|" + now.get(i) + "|" + (k.at == 0 ? "late" : k.at - t1) + "|" + String.format(Locale.ENGLISH, "%.2f", k.sure) + "|" + String.join(" / ", k.heard())); k.drop(); } Thread.sleep(120); }
  }
  private static double loud(short[] a, int from) { double top = 1; for (int i = from; i + 480 <= a.length; i += 480) { double e = 0; for (int k = 0; k < 480; k++) e += a[i + k] * a[i + k]; top = Math.max(top, Math.sqrt(e / 480)); } return top; }
  private static short[] read(File f) throws IOException { byte[] d = Files.readAllBytes(f.toPath()); short[] a = new short[d.length / 2]; ByteBuffer.wrap(d).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(a); return a; }
  /** At the speed of real speech: when does each detector notice the name? */
  private static void wake(JarvisService s, String name, short[] a) throws Exception {
    Recognizer r = s.names(); r.reset(); Ears e = new Ears(s, "en-IN", s.expected()); String quick = "", good = ""; int hits = 0; long t0 = SystemClock.elapsedRealtime(); int i = 0, n = 0; short[] none = new short[480];
    for (; i < a.length + 16000 && (good.isEmpty() || i < a.length); i += 480) { short[] x = i < a.length ? Arrays.copyOfRange(a, i, Math.min(a.length, i + 480)) : none; e.put(x); r.acceptWaveForm(x, x.length); if (++n % 3 == 0 && quick.isEmpty()) { if (i > 28000 && !JarvisService.near(e.near.text())) hits = -9; hits = s.mine(JarvisService.partial(r.getPartialResult())) ? hits + 1 : 0; if (hits == 2) quick = "yes at " + i / 16; }
      if (good.isEmpty() && Tongue.wake(e.near.text()) > 0) good = "yes at " + (SystemClock.elapsedRealtime() - t0); long late = t0 + (i + 480) / 16 - SystemClock.elapsedRealtime(); if (late > 0) Thread.sleep(late); }
    e.end(); e.near.ready(1500); JarvisService.note("probe wake " + name + ", " + a.length / 16 + " ms: quick " + (quick.isEmpty() ? "NO" : quick) + ", good " + (good.isEmpty() ? "NO" : good) + " " + e.near.heard()); e.drop(); Thread.sleep(120);
  }
  private static void hear(JarvisService s, String name, short[] a) throws Exception {
    Ears e = new Ears(s, "en-IN", s.expected()); long t0 = SystemClock.elapsedRealtime(); for (int i = 0; i < a.length; i += 480) { e.put(Arrays.copyOfRange(a, i, Math.min(a.length, i + 480))); if (i == 4800) s.widen(e); long late = t0 + (i + 480) / 16 - SystemClock.elapsedRealtime(); if (late > 0) Thread.sleep(late); }
    long t1 = SystemClock.elapsedRealtime(); Map<String, List<String>> m = e.finish(2600, (a.length - 12000) / 16000.0, x -> Tongue.choose(x, "en", s.open).steps != null, s.open); long ms = SystemClock.elapsedRealtime() - t1; Tongue.Said q = Tongue.choose(m, "en", s.open); String times = e.times(t1); e.drop();
    JarvisService.note("probe hear " + name + ": " + ms + " ms after the end, " + q.lang + (q.sure ? " sure" : " unsure") + (q.steps == null ? "" : ", command " + String.join("|", q.steps.get(0))) + ", all " + q.all + "; " + times); Thread.sleep(150);
  }
  /** A sound file from the phone's own voice, as 16 kHz mono. */
  private static short[] wav(File f) throws IOException {
    ByteBuffer b = ByteBuffer.wrap(Files.readAllBytes(f.toPath())).order(ByteOrder.LITTLE_ENDIAN); int rate = 24000, at = 12, from = 44, len = b.capacity() - 44;
    while (at + 8 <= b.capacity()) { int id = b.getInt(at), n = b.getInt(at + 4); if (id == 0x20746d66) rate = b.getInt(at + 12); if (id == 0x61746164) { from = at + 8; len = n <= 0 || n > b.capacity() - from ? b.capacity() - from : n; break; } at += 8 + n; }
    short[] a = new short[len / 2]; b.position(from); b.slice().order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(a); short[] o = new short[(int) ((long) a.length * 16000 / rate)];
    for (int i = 0; i < o.length; i++) { double q = (double) i * rate / 16000; int j = (int) q; double w = q - j; o[i] = (short) (a[j] * (1 - w) + (j + 1 < a.length ? a[j + 1] : a[j]) * w); } return o;
  }
}
