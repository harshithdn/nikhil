package com.jarvis.phone;
import java.util.*;

/** Compares sound with sound: is this how you say the name? It needs no words and no model, so it also works when no recogniser can write your "Nikhil" down. It keeps a coarse picture of the sound of a few examples, never a recording, and nothing leaves the phone. */
final class Match {
  static final int HOP = 160, WIN = 400, N = 512, BANDS = 26, COEF = 12, MOST = 12; private static final float DEEP = 4.6f; // 10 ms steps; everything 20 dB below the loudest moment counts as silence
  private static final double[] HAM = new double[WIN], COS = new double[N / 2], SIN = new double[N / 2]; private static final double[][] MEL = new double[BANDS][N / 2 + 1]; private static final float[][] DCT = new float[COEF][BANDS];
  static {
    for (int i = 0; i < WIN; i++) HAM[i] = .54 - .46 * Math.cos(2 * Math.PI * i / (WIN - 1)); for (int i = 0; i < N / 2; i++) { COS[i] = Math.cos(2 * Math.PI * i / N); SIN[i] = Math.sin(2 * Math.PI * i / N); }
    double lo = mel(120), hi = mel(3700); double[] f = new double[BANDS + 2]; for (int i = 0; i < f.length; i++) f[i] = 700 * (Math.pow(10, (lo + (hi - lo) * i / (BANDS + 1)) / 2595) - 1) * N / 16000; // up to 3700 Hz: earbuds often carry no more
    for (int b = 0; b < BANDS; b++) for (int k = 0; k <= N / 2; k++) MEL[b][k] = Math.max(0, Math.min((k - f[b]) / (f[b + 1] - f[b]), (f[b + 2] - k) / (f[b + 2] - f[b + 1]))); for (int c = 0; c < COEF; c++) for (int b = 0; b < BANDS; b++) DCT[c][b] = (float) (Math.cos(Math.PI * (c + 1) * (b + .5) / BANDS) / 3);
  }
  private static double mel(double f) { return 2595 * Math.log10(1 + f / 700); }

  /** Your own examples, the newest last. One row for every 10 ms: how strong each pitch is. wrong: sounds that woke it by mistake. */
  final List<float[][]> known = new java.util.concurrent.CopyOnWriteArrayList<>(), wrong = new java.util.concurrent.CopyOnWriteArrayList<>();
  /** Up to strict it is the name. Up to loose it is the name when no recogniser heard another word. Both come from how much your own examples differ. */
  volatile double strict, loose;
  synchronized void limits() { int n = known.size(); if (n < 3) { strict = loose = 0; return; } double own = 0; for (float[][] x : known) own += Math.min(.5, nearest(known, x)) / n; strict = Math.max(.2, Math.min(.42, own * 1.4)); loose = Math.max(.28, Math.min(.5, own * 2)); }
  static double nearest(List<float[][]> l, float[][] x) { double d = 9; for (float[][] o : l) if (o != x) d = Math.min(d, apart(o, Arrays.asList(x), 0, x.length)); return d; }
  synchronized void learn(float[][] x) { known.add(x); while (known.size() > MOST) known.remove(0); limits(); }
  /** This woke it, and nobody wanted anything. */
  synchronized void mistake(float[][] x) { if (nearest(known, x) < strict * .7) return; wrong.add(x); while (wrong.size() > MOST) wrong.remove(0); }
  static String pack(List<float[][]> l) { StringBuilder s = new StringBuilder(); for (float[][] x : l) { float top = -99; for (float[] r : x) for (float v : r) top = Math.max(top, v); byte[] b = new byte[x.length * BANDS]; for (int i = 0; i < b.length; i++) b[i] = (byte) Math.round(Math.max(0, x[i / BANDS][i % BANDS] - top + 6) * 42.5f); s.append(s.length() > 0 ? "," : "").append(Base64.getEncoder().encodeToString(b)); } return s.toString(); }
  static List<float[][]> unpack(String s) { List<float[][]> l = new ArrayList<>(); if (!s.isEmpty()) for (String p : s.split(",")) { byte[] b = Base64.getDecoder().decode(p); float[][] x = new float[b.length / BANDS][BANDS]; for (int i = 0; i < x.length * BANDS; i++) x[i / BANDS][i % BANDS] = (b[i] & 255) / 42.5f; l.add(x); } return l; }

  // ---- the phrase that is being said now ----
  private final short[] left = new short[WIN]; private int have; private final ArrayList<float[]> rows = new ArrayList<>(); private final ArrayList<Float> loud = new ArrayList<>();
  void reset() { have = 0; rows.clear(); loud.clear(); }
  void add(short[] b, int n) { for (int i = 0; i < n; i++) { left[have++] = b[i]; if (have == WIN) { row(); System.arraycopy(left, HOP, left, 0, WIN - HOP); have = WIN - HOP; } } if (rows.size() > 700) { rows.subList(0, 200).clear(); loud.subList(0, 200).clear(); } }
  /** Nobody talks: only the last n steps are of interest. */
  void trim(int n) { if (rows.size() > n + 30) { rows.subList(0, rows.size() - n).clear(); loud.subList(0, loud.size() - n).clear(); } }
  private void row() {
    double[] re = new double[N], im = new double[N]; double e = 0, mean = 0; for (short x : left) mean += x; mean /= WIN; for (int i = 0; i < WIN; i++) { double x = left[i] - mean; e += x * x; re[i] = (x - (i > 0 ? .97 * (left[i - 1] - mean) : 0)) * HAM[i]; }
    for (int i = 1, j = 0; i < N; i++) { int bit = N >> 1; for (; (j & bit) != 0; bit >>= 1) j ^= bit; j ^= bit; if (i < j) { double t = re[i]; re[i] = re[j]; re[j] = t; } }
    for (int len = 2; len <= N; len <<= 1) for (int i = 0, st = N / len; i < N; i += len) for (int k = 0; k < len / 2; k++) { double c = COS[k * st], s = -SIN[k * st]; int p = i + k, q = p + len / 2; double r = re[q] * c - im[q] * s, m = re[q] * s + im[q] * c; re[q] = re[p] - r; im[q] = im[p] - m; re[p] += r; im[p] += m; }
    float[] o = new float[BANDS]; for (int b = 0; b < BANDS; b++) { double p = 0; for (int k = 0; k <= N / 2; k++) if (MEL[b][k] > 0) p += MEL[b][k] * (re[k] * re[k] + im[k] * im[k]); o[b] = (float) Math.log(p + 1); } rows.add(o); loud.add((float) (10 * Math.log10(e / WIN + 1)));
  }
  /** Where the speech starts and ends, or null. */
  private int[] speech() {
    int n = loud.size(); if (n < 20) return null; float[] q = new float[n]; for (int i = 0; i < n; i++) q[i] = loud.get(i); Arrays.sort(q); float at = Math.max(q[n / 10] + 7, q[n - 1 - n / 50] - 26); int from = -1, to = -1, run = 0;
    for (int i = 0; i < n; i++) { run = loud.get(i) > at ? run + 1 : 0; if (run >= 4) { if (from < 0) from = Math.max(0, i - 5); to = i + 1; } } return from < 0 ? null : new int[]{from, to};
  }
  /** The phrase as an example, when it is one short word. */
  float[][] take() { int[] s = speech(); if (s == null || s[1] - s[0] < 25 || s[1] - s[0] > 120) return null; float[][] o = new float[s[1] - s[0]][]; for (int i = 0; i < o.length; i++) o[i] = rows.get(s[0] + i).clone(); return o; }
  /** How far the start of the phrase is from the nearest example: 0 is the same sound, 9 cannot be compared. */
  double best() { int[] s = speech(); if (s == null) return 9; double b = 9; for (float[][] t : known) b = Math.min(b, apart(t, rows, s[0], s[1])); if (b <= loose) for (float[][] t : wrong) if (apart(t, rows, s[0], s[1]) < b * .8) return 9; return b; }

  // ---- how alike ----
  static double apart(float[][] t, List<float[]> r, int from, int to) {
    int n = t.length; float[][] a = shape(Arrays.asList(t), 0, n, n); double best = 9;
    for (int s = Math.max(0, from - 8); s <= from + 8; s += 4) best = Math.min(best, at(a, r, s, to, n));
    for (int s = Math.max(from + 12, to - n * 5 / 4); s <= to - n * 4 / 5; s += 4) best = Math.min(best, at(a, r, s, to, n)); return best; // "hey Nikhil", or a click before it
  }
  private static double at(float[][] a, List<float[]> r, int s, int to, int n) { int m = Math.min(to - s, n * 17 / 10); return m < n * 11 / 20 ? 9 : path(a, shape(r, s, m, Math.min(n, m)), n, m); }
  /** Rows from..from+m as shapes of the sound and how they change, made equal in loudness and colour over the first `over` rows. */
  private static float[][] shape(List<float[]> r, int from, int m, int over) {
    float top = -99; for (int i = 0; i < over; i++) for (float v : r.get(from + i)) top = Math.max(top, v); float[][] c = new float[m][COEF], o = new float[m][2 * COEF];
    for (int i = 0; i < m; i++) { float[] v = r.get(from + i); for (int b = 0; b < BANDS; b++) { float x = Math.max(0, v[b] - top + DEEP); for (int k = 0; k < COEF; k++) c[i][k] += x * DCT[k][b]; } }
    for (int i = 0; i < m; i++) for (int k = 0; k < COEF; k++) { o[i][k] = c[i][k]; o[i][COEF + k] = .3f * (c[Math.min(m - 1, i + 1)][k] - c[Math.max(0, i - 1)][k]) + .6f * (c[Math.min(m - 1, i + 2)][k] - c[Math.max(0, i - 2)][k]); }
    for (int k = 0; k < 2 * COEF; k++) { float mean = 0, wide = 0; for (int i = 0; i < over; i++) mean += o[i][k] / over; for (int i = 0; i < over; i++) wide += (o[i][k] - mean) * (o[i][k] - mean) / over; wide = (float) Math.sqrt(wide) + .3f; for (int i = 0; i < m; i++) o[i][k] = (o[i][k] - mean) / wide; }
    for (float[] x : o) { float s = 0; for (float v : x) s += v * v; s = (float) Math.sqrt(s + 1e-9f); for (int k = 0; k < x.length; k++) x[k] /= s; } return o;
  }
  /** The cheapest way to stretch one sound onto the other. The second may go on after the first has ended. */
  private static double path(float[][] a, float[][] b, int n, int m) {
    float[] was = new float[m], len = new float[m]; int side = Math.max(10, n * 35 / 100);
    for (int i = 0; i < n; i++) { float[] now = new float[m], l = new float[m]; Arrays.fill(now, 1e9f);
      for (int j = Math.max(0, i - side); j < Math.min(m, i + n * 7 / 10); j++) { float d = 1; float[] x = a[i], y = b[j]; for (int k = 0; k < x.length; k++) d -= x[k] * y[k]; float c = 1e9f, w = 1;
        if (i == 0 && j == 0) { c = 2 * d; w = 2; } if (i > 0 && j > 0 && was[j - 1] + 2 * d < c) { c = was[j - 1] + 2 * d; w = len[j - 1] + 2; } if (i > 0 && was[j] + 1.3f * d < c) { c = was[j] + 1.3f * d; w = len[j] + 1; } if (j > 0 && now[j - 1] + 1.3f * d < c) { c = now[j - 1] + 1.3f * d; w = l[j - 1] + 1; } now[j] = c; l[j] = w; }
      was = now; len = l; }
    double best = 9; for (int j = n * 11 / 20; j < m; j++) if (was[j] < 1e8) best = Math.min(best, was[j] / len[j]); return best;
  }
}
