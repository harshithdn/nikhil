package com.jarvis.phone;
import java.util.*;

/** Takes the steady noise of the room out of the sound: a fan, an air conditioner, a motor. It learns the noise from the quiet moments, for each pitch on its own, all the time. The sound comes out 16 ms later. */
final class Clean {
  private static final int N = 512, HOP = 256, K = N / 2 + 1; private static final double[] W = new double[N], C = new double[N / 2], S = new double[N / 2];
  static { for (int i = 0; i < N; i++) W[i] = Math.sin(Math.PI * (i + .5) / N); for (int i = 0; i < N / 2; i++) { C[i] = Math.cos(2 * Math.PI * i / N); S[i] = Math.sin(2 * Math.PI * i / N); } }
  static double OVER = 1.5, KEEP = .96; // how strictly leftovers of the noise are taken out
  private final double over, keep;
  private final double least; private final double[] in = new double[N], out = new double[N], re = new double[N], im = new double[N], soft = new double[K], low = new double[K], next = new double[K], noise = new double[K], was = new double[K]; private final short[] ready = new short[HOP * 8]; private int have = N - HOP, from, to, t;
  /** least: how much of the noise stays, .1 is a tenth. */
  Clean(double least) { this(least, OVER, KEEP); }
  Clean(double least, double over, double keep) { this.least = least; this.over = over; this.keep = keep; to = HOP; }
  /** Cleans the first n samples in place. */
  void run(short[] b, int n) {
    for (int i = 0; i < n; i++) { in[have++] = b[i]; if (have == N) { step(); System.arraycopy(in, HOP, in, 0, N - HOP); have = N - HOP; } b[i] = from == to ? 0 : ready[from]; if (from != to) from = (from + 1) % ready.length; }
  }
  private void step() {
    for (int i = 0; i < N; i++) { re[i] = in[i] * W[i]; im[i] = 0; } fft(re, im, false); boolean turn = ++t % 60 == 0; // about every second
    for (int k = 0; k < K; k++) {
      double p = re[k] * re[k] + im[k] * im[k]; if (t <= 12) { noise[k] += (p - noise[k]) / t; soft[k] = low[k] = next[k] = noise[k]; } soft[k] = .8 * soft[k] + .2 * p; low[k] = Math.min(low[k], soft[k]); next[k] = Math.min(next[k], soft[k]); if (turn) { low[k] = next[k]; next[k] = soft[k]; }
      if (t > 12 && soft[k] < 5 * low[k] + 1) noise[k] += .05 * (p - noise[k]); else if (noise[k] < low[k]) noise[k] = low[k]; // only noise here now
      double y = p / (noise[k] * over + 1), x = Math.max(keep * was[k] + (1 - keep) * Math.max(0, y - 1), .001), g = x / (1 + x); was[k] = Math.min(1e4, g * g * y); g = Math.max(least, g); re[k] *= g; im[k] *= g; if (k > 0 && k < N / 2) { re[N - k] = re[k]; im[N - k] = -im[k]; }
    }
    fft(re, im, true); for (int i = 0; i < N; i++) out[i] += re[i] * W[i] / N; for (int i = 0; i < HOP; i++) { ready[to] = (short) Math.max(-32768, Math.min(32767, Math.round(out[i]))); to = (to + 1) % ready.length; } System.arraycopy(out, HOP, out, 0, N - HOP); Arrays.fill(out, N - HOP, N, 0);
  }
  /** How loud the steady noise is, in bands: up to 200, 500, 1000, 2000, 4000 and 8000 Hz. */
  int[] bands() { int[] o = new int[6]; double p = 0; int b = 0; int[] top = {200, 500, 1000, 2000, 4000, 8001}; for (int k = 1; k < K; k++) { if (k * 16000 / N >= top[b]) { o[b++] = (int) Math.sqrt(p); p = 0; } p += noise[k] * 4 / N / N; } o[b] = (int) Math.sqrt(p); return o; }
  private static void fft(double[] re, double[] im, boolean back) {
    for (int i = 1, j = 0; i < N; i++) { int bit = N >> 1; for (; (j & bit) != 0; bit >>= 1) j ^= bit; j ^= bit; if (i < j) { double x = re[i]; re[i] = re[j]; re[j] = x; x = im[i]; im[i] = im[j]; im[j] = x; } }
    for (int len = 2; len <= N; len <<= 1) for (int i = 0, st = N / len; i < N; i += len) for (int k = 0; k < len / 2; k++) { double c = C[k * st], s = back ? S[k * st] : -S[k * st]; int p = i + k, q = p + len / 2; double r = re[q] * c - im[q] * s, m = re[q] * s + im[q] * c; re[q] = re[p] - r; im[q] = im[p] - m; re[p] += r; im[p] += m; }
  }
}
