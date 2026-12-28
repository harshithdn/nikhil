package com.jarvis.phone;
import java.nio.*;
import java.util.*;

/** Knows how you say its name, also quietly, from far away or next to a fan. A small network on this phone turns sound into steps of 40 ms, each a picture of the speech sound in it, and those are compared with a few examples of your own "Nikhil". Only these pictures are kept, never a recording, and nothing leaves the phone. */
final class Wake implements AutoCloseable {
  static final int DIM = 64, MOST = 16; private static final int OUT = 320, MEL = 80, T = 29, HOP = 16, N = 512; static final int WIN = 400;
  private static final int[] LEFT = {64, 32, 16, 8, 16, 32}, KEY = {128, 128, 128, 256, 128, 128}, VAL = {48, 48, 48, 96, 48, 48};
  private static final double[] POV = new double[WIN], COS = new double[N / 2], SIN = new double[N / 2]; private static final int[] FROM = new int[MEL]; private static final float[][] BANK = new float[MEL][];
  static {
    for (int i = 0; i < WIN; i++) POV[i] = Math.pow(.5 - .5 * Math.cos(2 * Math.PI * i / (WIN - 1)), .85); for (int i = 0; i < N / 2; i++) { COS[i] = Math.cos(2 * Math.PI * i / N); SIN[i] = Math.sin(2 * Math.PI * i / N); }
    double lo = mel(20), step = (mel(7600) - lo) / (MEL + 1); for (int b = 0; b < MEL; b++) { double l = lo + b * step, c = l + step, r = c + step; int from = -1, to = 0; float[] w = new float[N / 2]; for (int k = 0; k < N / 2; k++) { double m = mel(k * 16000. / N); if (m > l && m < r) { w[k] = (float) (m <= c ? (m - l) / (c - l) : (r - m) / (r - c)); if (from < 0) from = k; to = k + 1; } } FROM[b] = Math.max(0, from); BANK[b] = Arrays.copyOfRange(w, FROM[b], Math.max(FROM[b], to)); }
  }
  private static double mel(double f) { return 1127 * Math.log(1 + f / 700); }

  private final Net net; private final Net.Block[] in; private final float[] mean = new float[OUT], view = new float[DIM * OUT];
  /** model: the network. look: which directions of its answer matter, made once from a lot of speech. */
  Wake(byte[] model, byte[] look) {
    FloatBuffer f = ByteBuffer.wrap(look).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer(); f.get(mean); f.get(view); List<String> a = new ArrayList<>(), b = new ArrayList<>(); List<Net.Block> x = new ArrayList<>(); a.add("x"); b.add("encoder_out"); x.add(new Net.Block(false, 1, T, MEL));
    for (int i = 0; i < 6; i++) { String[] n = {"cached_key_", "cached_nonlin_attn_", "cached_val1_", "cached_val2_", "cached_conv1_", "cached_conv2_"}; long[][] s = {{LEFT[i], 1, KEY[i]}, {1, 1, LEFT[i], 96}, {LEFT[i], 1, VAL[i]}, {LEFT[i], 1, VAL[i]}, {1, 128, 7}, {1, 128, 7}}; for (int k = 0; k < 6; k++) { a.add(n[k] + i); b.add("new_" + n[k] + i); x.add(new Net.Block(false, s[k])); } }
    a.add("embed_states"); b.add("new_embed_states"); x.add(new Net.Block(false, 1, 128, 3, 19)); a.add("processed_lens"); b.add("new_processed_lens"); x.add(new Net.Block(true, 1)); net = new Net(model, a.toArray(new String[0]), b.toArray(new String[0])); in = x.toArray(new Net.Block[0]);
  }
  /** Without the network, only to test the comparing. */
  Wake() { net = null; in = null; }
  @Override public void close() { net.close(); }

  // ---- from sound to steps ----
  private final short[] left = new short[WIN]; private final float[] rows = new float[T * MEL]; private int have, row;
  /** Forgets the sound so far. */
  void reset() { have = row = 0; total = 0; if (net != null) net.reset(); steps.clear(); for (Track t : tracks) t.reset(); now = 9; fresh(); }
  /** A new phrase begins: the nearest moment is looked for from here on. */
  void fresh() { low = 9; }
  final ArrayList<float[]> steps = new ArrayList<>(); private long total; // the last few seconds, and how many there were in all
  /** Takes the next sound, as the microphone gives it. Returns how many new steps there are: four for every 160 ms. */
  int add(short[] b, int n) { int made = 0; for (int i = 0; i < n; i++) { left[have++] = b[i]; if (have == WIN) { line(left, rows, row * MEL); System.arraycopy(left, 160, left, 0, WIN - 160); have = WIN - 160; if (++row == T) made += run(); } } return made; }
  private int run() {
    in[0].m.write(0, rows, 0, rows.length); System.arraycopy(rows, HOP * MEL, rows, 0, (T - HOP) * MEL); row = T - HOP; float[] o = net.step(in, 4 * OUT);
    for (int s = 0; s < 4; s++) { float[] z = new float[DIM]; double sum = 1e-9; for (int d = 0; d < DIM; d++) { float v = 0; for (int k = 0; k < OUT; k++) v += (o[s * OUT + k] - mean[k]) * view[d * OUT + k]; z[d] = v; sum += v * v; } float g = (float) (1 / Math.sqrt(sum)); for (int d = 0; d < DIM; d++) z[d] *= g; hear(z); }
    while (steps.size() > 200) steps.remove(0); return 4;
  }
  /** The next step of 40 ms. */
  void hear(float[] z) { steps.add(z); total++; for (Track t : tracks) t.next(z, total); score(); }
  /** What is in 25 ms of sound: how strong each of 80 bands is. */
  static void line(short[] left, float[] rows, int at) {
    double[] re = new double[N], im = new double[N]; double m = 0; for (short x : left) m += x; m /= WIN; double was = (left[0] - m) / 32768; for (int i = 0; i < WIN; i++) { double x = (left[i] - m) / 32768; re[i] = (x - .97 * was) * POV[i]; was = x; }
    for (int i = 1, j = 0; i < N; i++) { int bit = N >> 1; for (; (j & bit) != 0; bit >>= 1) j ^= bit; j ^= bit; if (i < j) { double t = re[i]; re[i] = re[j]; re[j] = t; } }
    for (int len = 2; len <= N; len <<= 1) for (int i = 0, st = N / len; i < N; i += len) for (int k = 0; k < len / 2; k++) { double c = COS[k * st], s = -SIN[k * st]; int p = i + k, q = p + len / 2; double r = re[q] * c - im[q] * s, h = re[q] * s + im[q] * c; re[q] = re[p] - r; im[q] = im[p] - h; re[p] += r; im[p] += h; }
    for (int b = 0; b < MEL; b++) { double p = 0; float[] w = BANK[b]; for (int k = 0; k < w.length; k++) { int i = FROM[b] + k; p += w[k] * (re[i] * re[i] + im[i] * im[i]); } rows[at + b] = (float) Math.log(Math.max(p, 1.1920929e-7)); }
  }

  // ---- your examples ----
  /** One way you said the name: as it was, quieter, and with noise. */
  static final class Example { final List<float[][]> looks = new ArrayList<>(); boolean buds, found; } // found: picked up in daily use, not from a lesson
  final List<Example> known = new java.util.concurrent.CopyOnWriteArrayList<>(); private volatile Track[] tracks = {};
  /** How far the last moment is from your nearest two examples. 0 is the same sound; from about .4 on it is something else. */
  double now = 9, low = 9; private long lowFrom, lowTo; // low: the nearest one of this phrase, and where it was
  /** What sounded most like the name in this phrase, or null. */
  float[][] take() { long first = total - steps.size(); int n = (int) (lowTo - lowFrom); return low > 1 || lowFrom < first || n < 6 || n > 32 ? null : steps.subList((int) (lowFrom - first), (int) (lowTo - first)).toArray(new float[0][]); }
  /** Where the name began, in samples since reset(). */
  long from() { return lowFrom * 640; }
  /** Below strict it is your name for sure. Up to loose it is only worth a closer look. */
  static volatile double STRICT = .32, LOOSE = .45;
  /** How easily it wakes: 0 careful, 1 normal, 2 easy. */
  static void sense(int k) { double f = k == 0 ? .84 : k == 2 ? 1.18 : 1; STRICT = .32 * f; LOOSE = .45 * f; }
  /** Call this after known has changed. */
  synchronized void ready() { List<Track> l = new ArrayList<>(); int i = 0; for (Example e : known) { for (float[][] x : e.looks) l.add(new Track(x, i)); i++; } tracks = l.toArray(new Track[0]); }
  private void score() { double[] best = new double[known.size() + 1]; Arrays.fill(best, 9); Track near = null; for (Track t : tracks) if (t.of < best.length) { best[t.of] = Math.min(best[t.of], t.now); if (near == null || t.now < near.now) near = t; } Arrays.sort(best); now = best.length < 3 ? 9 : (best[0] + best[1]) / 2; if (now < low) { low = now; lowFrom = near.since; lowTo = total; } }
  /** Stretches one example over the sound while it comes in. It may start at any moment. */
  private static final class Track {
    final float[][] x; final int of; float[] cost, len; long[] at; long since; float now = 9; Track(float[][] x, int of) { this.x = x; this.of = of; reset(); }
    void reset() { cost = new float[x.length + 1]; len = new float[x.length + 1]; at = new long[x.length + 1]; Arrays.fill(cost, 1e9f); cost[0] = 0; now = 9; }
    void next(float[] z, long t) {
      at[0] = t - 1; float a = cost[0], al = len[0]; long as = t - 1; for (int i = 1; i <= x.length; i++) { float d = 1; float[] y = x[i - 1]; for (int k = 0; k < DIM; k++) d -= y[k] * z[k]; float up = cost[i], upl = len[i], c = a, l = al; long ups = at[i], s = as; if (cost[i - 1] < c) { c = cost[i - 1]; l = len[i - 1]; s = at[i - 1]; } if (up < c) { c = up; l = upl; s = ups; } a = up; al = upl; as = ups; cost[i] = c + d; len[i] = l + 1; at[i] = s; } now = cost[x.length] / len[x.length]; since = at[x.length];
    }
  }

  /** Makes an example out of a recording. from and to: where the voice is in it, in samples. Needs a Wake of its own, because it forgets what this one hears. */
  Example learn(short[] a, int from, int to, boolean buds) {
    Example e = new Example(); e.buds = buds; double top = 1; for (int i = from; i + 480 <= to; i += 480) { double s = 0; for (int k = 0; k < 480; k++) s += a[i + k] * a[i + k]; top = Math.max(top, Math.sqrt(s / 480)); }
    int lead = 16000, pad = 8000; double[] hum = hum(lead + to - from + pad + 6400); double[][] ways = {{0, 0}, {900, 1}, {550, 1}, {1200, 2.2}, {1200, 3.6}}; if (buds) ways = new double[][]{{0, 0}, {2500, .5}, {2500, 1.6}, {1200, .5}};
    for (double[] w : ways) { double g = w[0] == 0 ? 1 : Math.min(1.5, w[0] / top), rest = w[0] == 0 ? 0 : buds ? w[1] : Math.sqrt(Math.max(0, w[1] * w[1] - g * g)); reset(); short[] x = new short[hum.length]; for (int i = 0; i < x.length; i++) { int j = from - 6400 + i - lead; boolean in = i >= lead && j >= 0 && j < a.length && i < lead + 6400 + to - from + 3200; x[i] = (short) Math.max(-32768, Math.min(32767, (in ? a[j] * g : 0) + hum[i] * (in ? rest : w[0] == 0 ? buds ? .02 : 1 : w[1]))); }
      List<float[]> all = new ArrayList<>(); short[] b = new short[2560]; for (int i = 0; i + 2560 <= x.length; i += 2560) { System.arraycopy(x, i, b, 0, 2560); int n = add(b, 2560); all.addAll(steps.subList(steps.size() - n, steps.size())); }
      int s0 = (lead + 6400) / 640, s1 = Math.min(all.size(), (lead + 6400 + to - from) / 640 + 4); e.looks.add(all.subList(s0, s1).toArray(new float[0][])); }
    reset(); return e;
  }
  /** A steady hum with the colour of a real room, as loud as one. */
  private static double[] hum(int n) { double[] band = {40, 160, 100, 82, 42, 40}, top = {60, 200, 500, 1000, 2000, 4000, 7900}, o = new double[n]; Random r = new Random(4); for (int b = 0; b < 6; b++) { double m = Math.sqrt(top[b] * top[b + 1]), w = 2 * Math.PI * m / 16000, al = Math.sin(w) * (top[b + 1] - top[b]) / m / 2, a0 = 1 + al, a1 = -2 * Math.cos(w), a2 = 1 - al, x1 = 0, x2 = 0, y1 = 0, y2 = 0, p = 0; double[] y = new double[n]; for (int i = 0; i < n; i++) { double x = r.nextGaussian(), v = (al * x - al * x2 - a1 * y1 - a2 * y2) / a0; x2 = x1; x1 = x; y2 = y1; y1 = v; y[i] = v; p += v * v; } p = Math.sqrt(p / n); for (int i = 0; i < n; i++) o[i] += y[i] / p * band[b]; } return o; }
  /** Where the voice starts and ends in a recording, or null: {from, to} in samples. */
  static int[] voice(short[] a) { int n = a.length / 480; if (n < 8) return null; double[] e = new double[n], q; for (int i = 0; i < n; i++) { double s = 0; for (int k = 0; k < 480; k++) s += a[i * 480 + k] * a[i * 480 + k]; e[i] = Math.sqrt(s / 480); } q = e.clone(); Arrays.sort(q); double floor = Math.max(12, q[n / 8]), top = q[n - 2], at = Math.max(floor * 1.75, top * .06); if (top < floor * 2.4) return null; int from = -1, to = -1, run = 0, peak = 0; for (int i = 0; i < n; i++) if (e[i] > e[peak]) peak = i;
    from = to = peak; for (int i = peak, gap = 0; i >= 0 && gap < 6; i--) if (e[i] > at) { from = i; gap = 0; } else gap++; for (int i = peak, gap = 0; i < n && gap < 6; i++) if (e[i] > at) { to = i; gap = 0; } else gap++; return new int[]{from * 480, (to + 1) * 480}; }

  static String pack(List<Example> l) { StringBuilder s = new StringBuilder(); for (Example e : l) { if (s.length() > 0) s.append(';'); s.append(e.buds ? 'b' : 'p').append(e.found ? "f" : ""); for (float[][] x : e.looks) { byte[] b = new byte[x.length * DIM]; for (int i = 0; i < b.length; i++) b[i] = (byte) Math.round(Math.max(-1, Math.min(1, x[i / DIM][i % DIM] * 1.6f)) * 127); s.append(',').append(Base64.getEncoder().encodeToString(b)); } } return s.toString(); }
  static List<Example> unpack(String s) { List<Example> l = new ArrayList<>(); if (!s.isEmpty()) for (String p : s.split(";")) { String[] q = p.split(","); Example e = new Example(); e.buds = q[0].startsWith("b"); e.found = q[0].endsWith("f"); for (int j = 1; j < q.length; j++) { byte[] b = Base64.getDecoder().decode(q[j]); float[][] x = new float[b.length / DIM][DIM]; for (float[] z : x) { int at = Arrays.asList(x).indexOf(z); double sum = 1e-9; for (int k = 0; k < DIM; k++) { z[k] = b[at * DIM + k]; sum += z[k] * z[k]; } float g = (float) (1 / Math.sqrt(sum)); for (int k = 0; k < DIM; k++) z[k] *= g; } e.looks.add(x); } l.add(e); } return l; }
}
