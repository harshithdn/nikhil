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
  private volatile float[] phone, buds; private int nPhone, nBuds; // the earbuds' microphone changes a voice, so it has its own example
  boolean knows(boolean b) { return (b ? buds : phone) != null; }
  /** How much it is you, from 0 to 1. */
  double score(float[] p, boolean b) { float[] r = b ? buds : phone; return r == null ? 0 : like(p, r); }
  /** Learns from recordings of you alone in a quiet room. Returns how many were good. */
  synchronized int learn(List<short[]> l, boolean b) {
    List<float[]> all = new ArrayList<>(); for (short[] a : l) { int[] v = Wake.voice(a); if (v == null) continue; List<float[]> of = new ArrayList<>(); int len = v[1] - v[0], n = Math.max(1, Math.min(4, len / LEN)); float[] m = new float[SIZE]; for (int k = 0; k < n; k++) { int mid = v[0] + (int) (len * (k + .5) / n), at = Math.max(0, mid - LEN / 2); float[] p = print(Arrays.copyOfRange(a, at, at + LEN)); for (int i = 0; i < SIZE; i++) m[i] += p[i]; } all.add(one(m)); }
    return keep(all, b);
  }
  int keep(List<float[]> all, boolean b) {
    if (all.size() < 3) return all.size(); float[] m = mean(all); all.removeIf(p -> like(p, m) < .4); if (all.size() < 3) return all.size(); // one that is unlike the others was something else
    if (b) { buds = mean(all); nBuds = all.size(); } else { phone = mean(all); nPhone = all.size(); } return all.size();
  }
  private static float[] mean(List<float[]> l) { float[] m = new float[SIZE]; for (float[] p : l) for (int i = 0; i < SIZE; i++) m[i] += p[i]; return one(m); }
  /** A request that was surely yours: the example follows your voice slowly, for a cold or another phone case. */
  synchronized void follow(float[] p, boolean b) { float[] r = b ? buds : phone; if (r == null || p == null || like(p, r) < .5) return; int n = Math.min(60, Math.max(8, b ? nBuds : nPhone)); float[] m = new float[SIZE]; for (int i = 0; i < SIZE; i++) m[i] = r[i] * n + p[i]; one(m); if (b) { buds = m; nBuds++; } else { phone = m; nPhone++; } }
  void forget() { phone = buds = null; nPhone = nBuds = 0; }
  private static String pack(float[] v, int n) { if (v == null) return ""; java.nio.ByteBuffer b = java.nio.ByteBuffer.allocate(SIZE * 2); for (float x : v) b.putShort((short) Math.round(x * 32767)); return n + ":" + Base64.getEncoder().encodeToString(b.array()); }
  private static float[] unpack(String s) { if (s.isEmpty()) return null; java.nio.ByteBuffer b = java.nio.ByteBuffer.wrap(Base64.getDecoder().decode(s.substring(s.indexOf(':') + 1))); float[] v = new float[SIZE]; for (int i = 0; i < SIZE; i++) v[i] = b.getShort(); return one(v); }
  String pack() { return pack(phone, nPhone) + ";" + pack(buds, nBuds); }
  void unpackAll(String s) { String[] p = (s + ";").split(";", -1); try { phone = unpack(p[0]); buds = unpack(p[1]); if (phone != null) nPhone = Integer.parseInt(p[0].substring(0, p[0].indexOf(':'))); if (buds != null) nBuds = Integer.parseInt(p[1].substring(0, p[1].indexOf(':'))); } catch (RuntimeException e) { forget(); } }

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
  /** Looks at the last half second, beside the listening. Does nothing when the last look is not finished. */
  void look(boolean buds, long time) {
    Future<?> w = work; if (w != null && !w.isDone() || !knows(buds)) return; short[] x = tail(); int r = round;
    work = one.submit(() -> { try { float[] p = print(x); double v = score(p, buds); if (r != round) return; now = v; looks++; if (v > top) { top = v; best = p; } if (v >= YOU) { if (first == 0) first = time; last = time; low = 0; } else if (v < OTHER) { if (first == 0) strange++; if (low == 0) low = time; } } catch (RuntimeException e) { /* the next look will do */ } });
  }
  /** Waits a moment for the look that is going on. */
  void settle(long ms) { Future<?> w = work; if (w != null) try { w.get(ms, TimeUnit.MILLISECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } catch (ExecutionException | TimeoutException e) { /* without it */ } }
  @Override public void close() { one.shutdownNow(); try { one.awaitTermination(500, TimeUnit.MILLISECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } synchronized (this) { if (net != null) net.close(); } }
}
