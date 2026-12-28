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
  /** What it sounds like so far, to show it while you talk. */
  String part(String now) { Ear e = far.get(now); String a = e == null ? "" : e.text(), b = near == null ? "" : near.text(); return a.length() >= b.length() * .6 ? a : b; }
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
  private static boolean whole(Map<String, List<String>> m, double spoken) { for (List<String> l : m.values()) if (letters(l.get(0)) >= spoken * 6) return true; return false; }
  /** True when the good recognisers were there and heard no words at all, so it was a noise or a voice far away. */
  boolean nothing() { int n = 0; List<Ear> all = new ArrayList<>(far.values()); if (near != null) all.add(near); for (Ear e : all) { if (!e.heard().isEmpty()) return false; if (e.over() && (e.error == SpeechRecognizer.ERROR_NO_MATCH || e.error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)) n++; } return n > 1 || n == 1 && far.isEmpty(); }
  /** Was it only "Nikhil"? */
  private static boolean name(Map<String, List<String>> m) { boolean yes = false; for (List<String> l : m.values()) { String x = l.get(0).trim(); if (Tongue.wake(x) > 0) { if (!Tongue.strip(x).isEmpty()) return false; yes = true; } else if (x.indexOf(' ') > 0) return false; } return yes; }
  /** Waits until everyone has finished, or until there is no doubt. clear: is this a known command? spoken: how many seconds you talked. */
  Map<String, List<String>> finish(long max, double spoken, Predicate<Map<String, List<String>>> clear) throws InterruptedException {
    sound.end(); long t0 = SystemClock.elapsedRealtime(); Map<String, List<String>> was = null; int same = 0; Ear en = far.get("en");
    while (true) {
      more(); boolean n = near == null || near.over(), f = queue.isEmpty(); for (Ear e : far.values()) f &= e.over(); Map<String, List<String>> m = heard(); long t = SystemClock.elapsedRealtime() - t0; same = m.equals(was) ? same + 1 : 0; was = m;
      if (f && (n || en != null && en.over() && !en.heard().isEmpty())) return m; boolean whole = !m.isEmpty() && whole(m, spoken); if (t > max && (whole || t > max * 3 / 2)) return m; // half a sentence is worth a little more patience
      if (spoken < 1.2 && same >= 4 && name(m)) return m;
      boolean silent = !far.isEmpty(); for (Ear e : far.values()) silent &= !e.over() && e.text().isEmpty(); if (t > 1300 && silent && same > 6 && m.containsKey("en") && (clear.test(m) || Tongue.fit("en", m.get("en").get(0), Collections.emptyList()) >= 0.75)) return m; // Google does not answer now, so what this phone heard has to do
      if (same >= 3 && !m.isEmpty() && (agree(m, spoken) || whole && clear.test(m) || strong(spoken))) return m; if (t > 900 && nothing()) return m; Thread.sleep(35);
    }
  }
  /** Always call this at the end: a recogniser that stays open, or still waits for more sound, blocks all the next ones. */
  void drop() { sound.end(); queue.clear(); if (near != null) near.drop(); for (Ear e : far.values()) e.drop(); }
}
