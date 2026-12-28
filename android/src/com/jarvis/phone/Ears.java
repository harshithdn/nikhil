package com.jarvis.phone;
import android.content.Context;
import android.os.SystemClock;
import android.speech.SpeechRecognizer;
import java.util.*;
import java.util.function.Predicate;

/** Everything that listens to one phrase: English on this phone and, only while Nikhil is awake, Google's recogniser once for each language you speak. */
final class Ears {
  private static final int ROOM = 2; // the phone runs two of Google's at a time and refuses a third (tested); the next ones follow at once with the same sound
  private final Context c; private final Ear.Sound sound = new Ear.Sound(); private final Map<String, Ear> far = new LinkedHashMap<>(); private final ArrayDeque<String> queue = new ArrayDeque<>(); private ArrayList<String> hints; final Ear near; boolean wide;

  Ears(Context c, String local, ArrayList<String> hints) { this.c = c; near = local.isEmpty() ? null : new Ear(c, sound, local, true, hints, null); }
  void put(short[] x) { sound.put(x); more(); }
  void end() { sound.end(); }
  /** Listens in these languages too, from the start of the phrase. */
  void widen(List<String> langs, ArrayList<String> hints) { if (wide) return; wide = true; this.hints = hints; queue.addAll(langs); more(); }
  private void more() { if (queue.isEmpty()) return; int n = 0; for (Ear e : far.values()) if (!e.over()) n++; for (; n < ROOM && !queue.isEmpty(); n++) { String l = queue.poll(); far.put(l, new Ear(c, sound, l + "-IN", false, hints, null)); } }
  private boolean clear(String l, Ear e, Collection<String> names, int least) { String t = Tongue.strip(e.text()); return letters(t) >= least && Tongue.fit(l, t, names) >= .9; }
  /** While you still talk: a language whose words make no sense gives its place to the next one, which hears everything from the start. Tested with the user's own sentences: the right language makes sense of .7 and more, the wrong ones mostly of less than .5. */
  void swap(Collection<String> names) { swap(names, 0); }
  /** spoken: after the end, how many seconds you talked. Somebody who wrote only a few letters for all that does not know the language. */
  private void swap(Collection<String> names, double spoken) {
    if (queue.isEmpty()) return; String bad = null; double worst = 9; boolean sure = false; int read = 0;
    for (String l : far.keySet()) { Ear e = far.get(l); if (e.over()) continue; String t = Tongue.strip(e.text()); int n = letters(t); if (spoken > 1 && n < spoken * 3.5 && n / 100. < worst) { worst = n / 100.; bad = l; continue; } if (n < 6) continue; read++; double f = Tongue.fit(l, t, names); if (f >= .9 && n >= 8) sure = true; if (f < (n >= 10 ? .75 : .5) && f < worst) { worst = f; bad = l; } }
    if (near != null && queue.contains("en") && clear("en", near, names, 8)) { queue.remove("en"); queue.addFirst("en"); } if (bad == null || sure) return;
    JarvisService.note("instead of " + bad + " (" + Math.round(worst * 100) + ", " + far.get(bad).text() + ") now " + queue.peek()); far.remove(bad).drop(); more();
  }
  /** Does the sentence clearly go on, in the language that makes sense? */
  boolean goesOn() { if (near != null && Tongue.goesOn(near.text())) return true; for (Ear e : far.values()) if (Tongue.goesOn(e.text())) return true; return false; }
  /** What it sounds like so far, to show it while you talk. */
  String part(String now) {
    String best = near == null ? "" : near.text(); double top = best.isEmpty() ? 0 : letters(best) * (.3 + Tongue.fit("en", best, Collections.emptyList()));
    for (String l : far.keySet()) { String t = far.get(l).text(); double v = t.isEmpty() ? 0 : letters(t) * (.3 + Tongue.fit(l, t, Collections.emptyList())) * (l.equals(now) ? 1.2 : 1.05); if (v > top) { top = v; best = t; } } return best;
  }
  /** The best guesses in each language so far. */
  Map<String, List<String>> heard() {
    Map<String, List<String>> m = new LinkedHashMap<>(); List<String> en = new ArrayList<>(); Ear f = far.get("en"); if (f != null) en.addAll(f.heard()); if (near != null) for (String x : near.heard()) if (!en.contains(x)) en.add(x); if (!en.isEmpty()) m.put("en", en);
    for (String l : far.keySet()) if (!l.equals("en")) { List<String> h = far.get(l).heard(); if (!h.isEmpty()) m.put(l, h); } return m;
  }
  /** When each one was ready, counted from t0. Only for the test log. */
  String times(long t0) { StringBuilder b = new StringBuilder(near == null ? "" : "near " + (near.at == 0 ? "-" : near.at - t0)); for (String l : far.keySet()) b.append(", ").append(l).append(' ').append(far.get(l).at == 0 ? "-" : far.get(l).at - t0); return b.toString(); }
  private static int letters(String t) { return Tongue.rough(t).replace(" ", "").length(); }
  /** Do two languages write the same sounds, and does it make sense in one of them? Then the others would only write them once more. English words come back this way in every alphabet. */
  private static boolean agree(Map<String, List<String>> m, double spoken) {
    List<String> b = new ArrayList<>(); List<Double> f = new ArrayList<>(); for (String l : m.keySet()) { String x = m.get(l).get(0); if (letters(x) < spoken * 5) continue; StringBuilder s = new StringBuilder(); for (String w : x.trim().split("\\s+")) s.append(Tongue.bones(w)); if (s.length() > 2) { b.add(s.toString()); f.add(Tongue.fit(l, x, Collections.emptyList())); } }
    for (int x = 0; x < b.size(); x++) for (int y = 0; y < x; y++) if (Commands.like(b.get(x), b.get(y)) >= 0.78 && Math.max(f.get(x), f.get(y)) >= 0.9) return true; return false;
  }
  /** Has one language finished, with words that make sense and cover all you said? */
  private boolean strong(double spoken) { for (String l : far.keySet()) if (sense(far.get(l), l, spoken)) return true; return near != null && sense(near, "en", spoken); }
  private static boolean sense(Ear e, String l, double spoken) { if (!e.over()) return false; List<String> h = e.heard(); return !h.isEmpty() && letters(h.get(0)) >= spoken * 7 && Tongue.fit(l, h.get(0), Collections.emptyList()) >= 0.9; } // the Hindi one also makes nearly good Hindi out of Telugu, so nearly is not enough
  static boolean whole(Map<String, List<String>> m, double spoken) { for (List<String> l : m.values()) if (letters(l.get(0)) >= spoken * 6) return true; return false; }
  /** True when the good recognisers were there and heard no words at all, so it was a noise or a voice far away. */
  boolean nothing() { int n = 0; List<Ear> all = new ArrayList<>(far.values()); if (near != null) all.add(near); for (Ear e : all) { if (!e.heard().isEmpty()) return false; if (e.over() && (e.error == SpeechRecognizer.ERROR_NO_MATCH || e.error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)) n++; } return n > 1 || n == 1 && far.isEmpty(); }
  /** Was it only "Nikhil"? */
  private static boolean name(Map<String, List<String>> m) { boolean yes = false; for (List<String> l : m.values()) { String x = l.get(0).trim(); if (Tongue.wake(x) > 0) { if (!Tongue.strip(x).isEmpty()) return false; yes = true; } else if (x.indexOf(' ') > 0) return false; } return yes; }
  /** Waits until everyone has finished, or until there is no doubt. clear: is this a known command? spoken: how many seconds you talked. */
  Map<String, List<String>> finish(long max, double spoken, Predicate<Map<String, List<String>>> clear, Collection<String> names) throws InterruptedException {
    sound.end(); long t0 = SystemClock.elapsedRealtime(); Map<String, List<String>> was = null; int same = 0; Ear en = far.get("en");
    while (true) {
      more(); boolean n = near == null || near.over(), f = queue.isEmpty(); for (Ear e : far.values()) f &= e.over(); Map<String, List<String>> m = heard(); long t = SystemClock.elapsedRealtime() - t0; same = m.equals(was) ? same + 1 : 0; was = m;
      if (f && (n || en != null && en.over() && !en.heard().isEmpty())) return m; boolean whole = !m.isEmpty() && whole(m, spoken), sense = false; if (t > max && whole) for (String l : m.keySet()) sense |= Tongue.fit(l, m.get(l).get(0), names) >= (f ? .6 : .85); // while a language has not answered yet, nearly good is not good enough if (t > max && (sense || t > max * 3 / 2)) return m; // half a sentence is worth a little more patience
      if (spoken < 1.2 && same >= 4 && name(m)) return m; if (m.isEmpty() && t > (spoken < .8 ? 700 : 1500)) return m; if (same % 4 == 3) swap(names, t > 450 ? spoken : 0); // nobody heard a word: a noise
      boolean silent = !far.isEmpty(); for (Ear e : far.values()) silent &= !e.over() && e.text().isEmpty(); if (t > 1300 && silent && same > 6 && m.containsKey("en") && (clear.test(m) || Tongue.fit("en", m.get("en").get(0), Collections.emptyList()) >= 0.75)) return m; // Google does not answer now, so what this phone heard has to do
      if (same >= 3 && !m.isEmpty() && (agree(m, spoken) || whole && clear.test(m) || strong(spoken))) return m; if (t > 900 && nothing()) return m; Thread.sleep(35);
    }
  }
  /** Always call this at the end: a recogniser that stays open, or still waits for more sound, blocks all the next ones. */
  void drop() { sound.end(); queue.clear(); if (near != null) near.drop(); for (Ear e : far.values()) e.drop(); }
}
