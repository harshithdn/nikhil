package com.jarvis.phone;
import java.util.*;
import java.util.concurrent.*;

/** Knows your voice. A small network on this phone turns a bit more than half a second of sound into 192 numbers that are alike for the same person, whatever is said. So Nikhil can ignore a TV and other people, and notices that you have finished although they go on. Only the average of a few examples is kept, never a recording, and nothing leaves the phone. */
final class Who implements AutoCloseable {
  static final int SIZE = 192, LEN = 9600; private static final int ROWS = 58, MEL = 80;
  /** From here on it is you; below that it is somebody else, a TV or no voice at all. Your quietest words in loud rain reached .37, 134 other voices at most .27. */
  static final double YOU = .33, OTHER = .26;
  private final Net net; private Net.Block[] in; private final float[] rows = new float[ROWS * MEL];
  Who(byte[] model) { net = new Net(model, new String[]{"x"}, new String[]{"embedding"}); in = new Net.Block[]{new Net.Block(false, 1, ROWS, MEL)}; }
  /** Without the network, only to test the comparing. */
  Who() { net = null; }
  /** The voice in LEN samples, as the microphone gives them. */
  synchronized float[] print(short[] a) {
    short[] w = new short[Wake.WIN]; for (int r = 0; r < ROWS; r++) { System.arraycopy(a, r * 160, w, 0, Wake.WIN); Wake.line(w, rows, r * MEL); } // the loudness of each band does not count, only how it changes
    for (int b = 0; b < MEL; b++) { float m = 0; for (int r = 0; r < ROWS; r++) m += rows[r * MEL + b]; m /= ROWS; for (int r = 0; r < ROWS; r++) rows[r * MEL + b] -= m; } in[0].m.write(0, rows, 0, rows.length); return one(net.step(in, SIZE));
  }
  static float[] one(float[] v) { double s = 1e-9; for (float x : v) s += x * x; float g = (float) (1 / Math.sqrt(s)); for (int i = 0; i < v.length; i++) v[i] *= g; return v; }
  static double like(float[] a, float[] b) { double s = 0; for (int i = 0; i < SIZE; i++) s += a[i] * b[i]; return s; }

  // ---- your voice ----
  private volatile float[] phone, buds, phone2, buds2; private int nPhone, nBuds; // the earbuds' microphone changes a voice, so it has its own example. The second ones come from using Nikhil: you on another day, or further away
  boolean knows(boolean b) { return (b ? buds : phone) != null || (b ? buds2 : phone2) != null; }
  /** How much it is you, from 0 to 1. */
  double score(float[] p, boolean b) { float[] r = b ? buds : phone, s = b ? buds2 : phone2; return r == null && s == null ? 0 : r == null ? like(p, s) : s == null ? like(p, r) : Math.max(like(p, r), like(p, s)); }
  /** How much it is the voice you taught, without what came from using Nikhil. Only this one may count for the lock. */
  double taught(float[] p, boolean b) { float[] r = b ? buds : phone; return p == null || r == null ? 0 : like(p, r); }
  /** Learns from recordings of you alone in a quiet room. Returns how many were good. */
  synchronized int learn(List<short[]> l, boolean b) {
    List<float[]> all = new ArrayList<>(); for (short[] a : l) { int[] v = Wake.voice(a); if (v == null) continue; List<float[]> of = new ArrayList<>(); int len = v[1] - v[0], n = Math.max(1, Math.min(4, len / LEN)); float[] m = new float[SIZE]; for (int k = 0; k < n; k++) { int mid = v[0] + (int) (len * (k + .5) / n), at = Math.max(0, mid - LEN / 2); float[] p = print(Arrays.copyOfRange(a, at, at + LEN)); for (int i = 0; i < SIZE; i++) m[i] += p[i]; } all.add(one(m)); }
    return keep(all, b);
  }
  int keep(List<float[]> all, boolean b) {
    if (all.size() < 3) return all.size(); float[] m = mean(all); all.removeIf(p -> like(p, m) < .4); if (all.size() < 3) return all.size(); // one that is unlike the others was something else
    if (b) { buds = mean(all); buds2 = null; nBuds = all.size(); } else { phone = mean(all); phone2 = null; nPhone = all.size(); } return all.size();
  }
  private static float[] mean(List<float[]> l) { float[] m = new float[SIZE]; for (float[] p : l) for (int i = 0; i < SIZE; i++) m[i] += p[i]; return one(m); }
  /** A request that was surely yours: the example follows your voice slowly, for a cold or another phone case. */
  synchronized void follow(float[] p, boolean b) { float[] r = b ? buds : phone; if (r == null || p == null || like(p, r) < .5) return; int n = Math.min(60, Math.max(8, b ? nBuds : nPhone)); float[] m = new float[SIZE]; for (int i = 0; i < SIZE; i++) m[i] = r[i] * n + p[i]; one(m); if (b) { buds = m; nBuds++; } else { phone = m; nPhone++; } }
  synchronized void forget() { phone = buds = phone2 = buds2 = null; nPhone = nBuds = 0; lately.clear(); latelyBuds.clear(); forgetKeys(); }
  private static String pack(float[] v, int n) { if (v == null) return ""; java.nio.ByteBuffer b = java.nio.ByteBuffer.allocate(SIZE * 2); for (float x : v) b.putShort((short) Math.round(x * 32767)); return n + ":" + Base64.getEncoder().encodeToString(b.array()); }
  private static float[] unpack(String s) { if (s.isEmpty()) return null; java.nio.ByteBuffer b = java.nio.ByteBuffer.wrap(Base64.getDecoder().decode(s.substring(s.indexOf(':') + 1))); float[] v = new float[SIZE]; for (int i = 0; i < SIZE; i++) v[i] = b.getShort(); return one(v); }
  String pack() { return pack(phone, nPhone) + ";" + pack(buds, nBuds) + ";" + pack(phone2, 1) + ";" + pack(buds2, 1); }
  void unpackAll(String s) { String[] p = (s + ";;;;").split(";", -1); try { phone = unpack(p[0]); buds = unpack(p[1]); phone2 = unpack(p[2]); buds2 = unpack(p[3]); if (phone != null) nPhone = Integer.parseInt(p[0].substring(0, p[0].indexOf(':'))); if (buds != null) nBuds = Integer.parseInt(p[1].substring(0, p[1].indexOf(':'))); } catch (RuntimeException e) { forget(); } }

  // ---- learning while you use it ----
  private final List<float[]> lately = new ArrayList<>(), latelyBuds = new ArrayList<>(), keyPhone = new ArrayList<>(), keyBuds = new ArrayList<>();
  /** Where to look in a recording: every half second that is nearly as loud as the loudest one, at most seven. */
  static List<Integer> places(short[] a) {
    int hop = 2400, n = a.length < LEN ? 0 : (a.length - LEN) / hop + 1; double[] e = new double[n]; double top = 0; List<Integer> l = new ArrayList<>(), o = new ArrayList<>(); for (int k = 0; k < n; k++) { double s = 0; for (int i = k * hop; i < k * hop + LEN; i += 2) s += (double) a[i] * a[i]; e[k] = Math.sqrt(s * 2 / LEN); top = Math.max(top, e[k]); }
    for (int k = 0; k < n; k++) if (e[k] > 0 && e[k] >= top * .6) l.add(k); l.sort((x, y) -> Double.compare(e[y], e[x])); for (int k = 0; k < l.size() && k < 7; k++) o.add(l.get(k) * hop); return o;
  }
  /** One print of all these recordings together, much surer than one moment of them. Null when there is nothing in them. */
  float[] whole(short[]... parts) { float[] m = new float[SIZE]; int n = 0; for (short[] a : parts) for (int at : places(a)) { float[] p = print(Arrays.copyOfRange(a, at, at + LEN)); for (int i = 0; i < SIZE; i++) m[i] += p[i]; n++; } return n == 0 ? null : one(m); }
  /** A sentence that was something to do. Four times the same voice, and a bit like yours: that is you on another day, further away or in the earbuds, and becomes one more example. True when it did. */
  synchronized boolean offer(float[] p, boolean b) {
    if (p == null || phone == null || score(p, b) >= .5 || like(p, phone) < .18) return false; List<float[]> l = b ? latelyBuds : lately, g = new ArrayList<>(); l.add(p); if (l.size() > 10) l.remove(0);
    for (float[] x : l) if (like(x, p) >= .5) g.add(x); if (g.size() < 4) return false; float[] m = mean(g); if (like(m, phone) < .25) return false;
    if (b) buds2 = m; else phone2 = m; l.clear(); return true;
  }
  /** What it takes to open the phone by your voice alone. Of 431 other voices the best reached .32, the user's own sentences .54 to .75. */
  static final double OPEN = .45;
  synchronized int keys(boolean b) { return (b ? keyBuds : keyPhone).size(); }
  /** Not sure, but a bit like you: you with a cold, far away, or while others talk. Other people next to the phone are mostly below. */
  static final double BIT = .33;
  /** Somebody asked for the lock and the voice check was not sure. before: what this returned for the last try, 0 when that was more than half a minute ago. 1: nothing happens, 2: it beeps and listens on, 3: the lock page comes up for your finger. So other people talking next to the phone do not light it up, and you still get in when you say it again. */
  static int doubt(double near, int before) { return Math.min(3, before + (near >= BIT ? 2 : 1)); }
  /** How much this sentence is like the two nearest of those after which you opened the phone yourself. 0 before there are two. */
  synchronized double key(float[] p, boolean b) { List<float[]> l = b ? keyBuds : keyPhone; if (p == null || l.size() < 2) return 0; double x = -1, y = -1; for (float[] k : l) { double v = like(p, k); if (v > x) { y = x; x = v; } else if (v > y) y = v; } return (x + y) / 2; }
  /** You opened the phone yourself right after this sentence, so it was yours. It must also be a bit like the voice you taught or like the others here, so that somebody next to you does not become a key. After the lesson it has to be more like you than before. */
  synchronized boolean remember(float[] p, boolean b) { if (p == null || phone == null) return false; List<float[]> l = b ? keyBuds : keyPhone; boolean fits = like(p, phone) >= (l.size() < 4 ? .22 : BIT) || b && buds != null && like(p, buds) >= .4; for (float[] k : l) fits |= like(p, k) >= .5; if (!fits) return false; l.add(p); while (l.size() > 8) l.remove(0); return true; }
  /** Sentences said right after the phone itself had asked for your finger or PIN. Those that are the same voice become keys at once. Returns how many. */
  synchronized int trust(List<float[]> l, boolean b) {
    List<float[]> good = new ArrayList<>(), k = b ? keyBuds : keyPhone; for (float[] x : l) { double s = 0; int n = 0; for (float[] y : l) if (x != y) { s += like(x, y); n++; } if (n > 1 && s / n >= .4) good.add(x); }
    if (good.size() < 3) return 0; for (float[] x : good) { k.add(x); while (k.size() > 8) k.remove(0); } return good.size();
  }
  synchronized void forgetKeys() { keyPhone.clear(); keyBuds.clear(); }
  synchronized String packKeys() { StringBuilder s = new StringBuilder(); for (float[] k : keyPhone) s.append('p').append(pack(k, 1)).append(';'); for (float[] k : keyBuds) s.append('b').append(pack(k, 1)).append(';'); return s.toString(); }
  synchronized void unpackKeys(String s) { forgetKeys(); try { for (String x : s.split(";")) if (x.length() > 9) (x.charAt(0) == 'b' ? keyBuds : keyPhone).add(unpack(x.substring(1))); } catch (RuntimeException e) { forgetKeys(); } }

  // ---- while a phrase comes in ----
  private final short[] ring = new short[LEN]; private int at; private long told; private final ExecutorService one = Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r, "voice"); t.setPriority(6); return t; }); private volatile Future<?> work; private volatile int round;
  /** top: the best moment of this phrase. now: the last look. first, last: when you were heard, in ms. low: since when you are not heard any more, 0 while you are. */
  volatile double top, now; volatile int looks, strange; volatile long first, last, low; volatile float[] best;
  /** Takes every sound from the microphone. */
  void hear(short[] b, int n) { for (int i = 0; i < n; i++) { ring[at] = b[i]; if (++at == LEN) at = 0; } told += n; }
  /** A new phrase begins. */
  void fresh() { round++; top = now = 0; looks = strange = 0; first = last = low = 0; best = null; }
  private short[] tail() { short[] x = new short[LEN]; System.arraycopy(ring, at, x, 0, LEN - at); System.arraycopy(ring, 0, x, LEN - at, at); return x; }
  /** The last half second, at once: how much is that you? */
  double quick(boolean buds) { return score(print(tail()), buds); }
  /** The same look for earbuds whose voice only the unlock lesson taught: its keys are the example. Through the earbuds all sounds are a bit alike (the room .17 to .45, the user .47 to .76), so .17 less counts. -1: nobody knows. */
  synchronized double nearKeys(float[] p) { return p == null || keyBuds.size() < 3 ? -1 : Math.max(0, like(p, mean(keyBuds)) - .17); }
  double quickKeys() { synchronized (this) { if (keyBuds.size() < 3) return -1; } return nearKeys(print(tail())); }
  /** Looks at the last half second, beside the listening. Does nothing when the last look is not finished. */
  void look(boolean buds, long time) {
    Future<?> w = work; if (w != null && !w.isDone() || !knows(buds)) return; short[] x = tail(); int r = round;
    work = one.submit(() -> { try { float[] p = print(x); double v = score(p, buds); if (r != round) return; now = v; looks++; if (v > top) { top = v; best = p; } if (v >= YOU) { if (first == 0) first = time; last = time; low = 0; } else if (v < OTHER) { if (first == 0) strange++; if (low == 0) low = time; } } catch (RuntimeException e) { /* the next look will do */ } });
  }
  /** Something that can wait, beside the listening. */
  void later(Runnable r) { try { one.submit(() -> { try { r.run(); } catch (RuntimeException e) { /* the next sentence will do */ } }); } catch (RejectedExecutionException e) { /* it is closing */ } }
  /** Waits a moment for the look that is going on. */
  void settle(long ms) { Future<?> w = work; if (w != null) try { w.get(ms, TimeUnit.MILLISECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } catch (ExecutionException | TimeoutException e) { /* without it */ } }
  @Override public void close() { one.shutdownNow(); try { one.awaitTermination(500, TimeUnit.MILLISECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } synchronized (this) { if (net != null) net.close(); } }
}
