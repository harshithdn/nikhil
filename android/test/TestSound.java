package com.jarvis.phone;
import java.util.*;

/** Checks the noise remover and the sound comparison with made-up speech in the noise of a fan. No recordings needed. */
public class TestSound {
  static int bad; static void ok(String what, boolean good) { if (!good) { bad++; System.out.println("FAIL sound: " + what); } }
  /** A word made of pieces {ms, three formants in Hz, 1 when it is only breath}. */
  static double[] word(double[][] parts, double speed, double pitch, Random r) {
    int n = 0; for (double[] p : parts) n += p[0] * speed * 16; double[] o = new double[n]; double[] f = parts[0].clone(), ph = new double[40]; int at = 0;
    for (double[] p : parts) for (int i = 0, m = (int) (p[0] * speed * 16); i < m && at < n; i++, at++) { for (int k = 1; k < 4; k++) f[k] += (p[k] - f[k]) * .004; double x = 0, edge = Math.min(1, Math.min(at, n - at) / 400.0); if (p[4] == 1) x = r.nextGaussian() * .5; else for (int h = 1; h < 40; h++) { double hz = h * pitch; if (hz > 3800) break; double g = 0; for (int k = 1; k < 4; k++) g += Math.exp(-Math.pow((hz - f[k]) / 130, 2)) / k; ph[h] += 2 * Math.PI * hz / 16000; x += (g + .01) * Math.sin(ph[h]); } o[at] = x * edge; } return o;
  }
  static final double[][] NAME = {{90, 260, 1300, 2300, 0}, {90, 320, 2250, 2900, 0}, {80, 400, 1900, 2700, 1}, {120, 350, 2150, 2800, 0}, {110, 380, 950, 2600, 0}}, OTHER = {{90, 250, 950, 2200, 0}, {160, 720, 1200, 2500, 0}, {60, 400, 1500, 2500, 0}, {190, 500, 1350, 1700, 0}};
  static double[] levels(short[] x) { double[] l = new double[x.length / 480]; for (int i = 0; i < l.length; i++) { double e = 0; for (int k = 0; k < 480; k++) e += x[i * 480 + k] * x[i * 480 + k]; l[i] = Math.sqrt(e / 480); } return l; }
  /** Five seconds of fan, then the word at this loudness, then fan. */
  static short[] room(double[] w, double loud, Random r) { double top = 0, a = 0, b = 0, p = 0; for (int i = 0; i + 480 <= w.length; i += 480) { double e = 0; for (int k = 0; k < 480; k++) e += w[i + k] * w[i + k]; top = Math.max(top, Math.sqrt(e / 480)); } double[] f = new double[80000 + w.length + 12000]; for (int i = 0; i < f.length; i++) { double g = r.nextGaussian(); a = .97 * a + g; b = .75 * b + g; f[i] = a + .5 * b; p += f[i] * f[i]; } p = Math.sqrt(p / f.length); short[] o = new short[f.length]; for (int i = 0; i < o.length; i++) o[i] = (short) Math.round(f[i] / p * 240 + (i >= 80000 && i < 80000 + w.length ? w[i - 80000] / top * loud : 0)); return o; }
  static short[] clean(short[] x) { Clean c = new Clean(.1); short[] y = x.clone(), b = new short[480]; for (int i = 0; i + 480 <= y.length; i += 480) { System.arraycopy(y, i, b, 0, 480); c.run(b, 480); System.arraycopy(b, 0, y, i, 480); } return y; }
  static Match hear(double[][] w, double speed, double pitch, double loud, int seed) { Random r = new Random(seed); short[] x = clean(room(word(w, speed, pitch, r), loud, r)), b = new short[480]; Match m = new Match(); for (int i = 64800; i + 480 <= x.length; i += 480) { System.arraycopy(x, i, b, 0, 480); m.add(b, 480); } return m; }
  public static void main(String[] a) {
    Random r = new Random(1); double[] w = word(NAME, 1, 190, r); short[] raw = room(w, 420, r); double[] before = levels(raw), after = levels(clean(raw)); double noise = 0, word = 0; for (int i = 110; i < 165; i++) noise = Math.max(noise, after[i]); for (int i = 166; i < after.length - 20; i++) word = Math.max(word, after[i]);
    ok("the fan gets quiet, " + Math.round(noise), noise < 80); ok("the word stays, " + Math.round(word), word > 230); ok("before, the word was hardly louder than the fan", before[120] * 2.2 > 420);
    short[] silent = new short[48000]; ok("silence stays silence", Arrays.stream(levels(clean(silent))).max().getAsDouble() < 1);
    Match m = new Match(); double[][] said = {{1, 190, 600}, {1.1, 180, 480}, {.92, 205, 700}, {1.05, 196, 520}, {.96, 186, 640}}; for (int i = 0; i < said.length; i++) { float[][] x = hear(NAME, said[i][0], said[i][1], said[i][2], 10 + i).take(); ok("example " + i + " is one word", x != null); if (x != null) m.learn(x); }
    int name = 0, other = 0; for (int i = 0; i < 6; i++) { Match q = hear(NAME, .9 + .04 * i, 180 + 5 * i, 400 + 60 * i, 50 + i), o = hear(OTHER, .9 + .04 * i, 180 + 5 * i, 400 + 60 * i, 80 + i); q.known.addAll(m.known); o.known.addAll(m.known); if (q.best() <= m.strict) name++; if (o.best() <= m.loose) other++; }
    ok("caught " + name + " of 6 names", name >= 5); ok("took " + other + " of 6 other words for the name", other == 0);
    List<float[][]> back = Match.unpack(Match.pack(m.known)); ok("examples survive being kept", back.size() == 5 && Match.apart(back.get(2), Arrays.asList(m.known.get(2)), 0, m.known.get(2).length) < .03); ok("nothing kept is nothing", Match.unpack(Match.pack(new ArrayList<>())).isEmpty());
    for (int i = 0; i < 20; i++) m.learn(m.known.get(0)); ok("not too many examples", m.known.size() == Match.MOST); Match two = new Match(); two.learn(back.get(0)); two.learn(back.get(1)); ok("two examples are not enough", two.strict == 0);
    Match z = new Match(); for (float[][] x : back) z.learn(x); Match o = hear(OTHER, 1, 190, 600, 99); float[][] x = o.take(); z.mistake(x); ok("a mistake is remembered", z.wrong.size() == 1); z.mistake(back.get(0)); ok("the name is never a mistake", z.wrong.size() == 1);
    System.out.println(bad == 0 ? "sound tests passed" : bad + " sound tests failed"); if (bad > 0) System.exit(1);
  }
}
