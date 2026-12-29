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
  /** Listens in these languages too, from the start of the phrase. */
  void widen(List<String> langs, ArrayList<String> hints) { if (wide) return; wide = true; this.hints = hints; queue.addAll(langs); more(); }
  private void more() { if (queue.isEmpty()) return; int n = 0; for (Ear e : far.values()) if (!e.over()) n++; for (; n < ROOM && !queue.isEmpty(); n++) { String l = queue.poll(); far.put(l, new Ear(c, sound, l + "-IN", false, hints, null)); } }
  private boolean clear(String l, Ear e, Collection<String> names, int least) { String t = Tongue.bare(e.text()); return letters(t) >= least && Tongue.fit(l, t, names, true) >= .9; }
  /** It has not answered at all, and neither has any other of Google's for a while: the internet is slow, so nobody is sent away for being silent. */
  private boolean slow(Ear e) { if (!e.dumb()) return false; long now = SystemClock.elapsedRealtime(); for (Ear x : far.values()) if (x != e && !x.dumb() && now - Math.max(x.alive, e.opened) > 700 && e.opened > 0) return false; return true; }
  /** While you still talk: a language whose words make no sense gives its place to the next one, which hears everything from the start. Tested with the user's own sentences: the right language makes sense of .7 and more, the wrong ones mostly of less than .5. */
  void swap(Collection<String> names) { swap(names, 0); }
  /** spoken: after the end, how many seconds you talked. Somebody who wrote only a few letters for all that does not know the language. */
  private void swap(Collection<String> names, double spoken) {
    if (queue.isEmpty()) return; String bad = null; double worst = 9; boolean sure = false; int read = 0;
    for (String l : far.keySet()) { Ear e = far.get(l); if (e.over()) continue; String t = Tongue.bare(e.text()); int n = letters(t); if (spoken > 1 && n < spoken * 3.5 && SystemClock.elapsedRealtime() - e.born > 500 && n / 100. < worst && !slow(e)) { worst = n / 100.; bad = l; continue; } if (n < 6) continue; read++; double f = Tongue.fit(l, t, names); if (f >= .9 && n >= 8 && Tongue.fit(l, t, names, true) >= .7 || Tongue.steps(l, t) != null) { sure = true; continue; } if (f < (n >= 10 ? .75 : .5) && f < worst && (f < .62 || other() > f - .3)) { worst = f; bad = l; } }
    if (near != null && queue.contains("en") && clear("en", near, names, 8)) { queue.remove("en"); queue.addFirst("en"); } if (bad == null || sure) return;
    guess(); JarvisService.note("instead of " + bad + " (" + Math.round(worst * 100) + ", " + far.get(bad).text() + ") now " + queue.peek()); far.remove(bad).drop(); more();
  }
  /** How well the best of the waiting languages fits what was written so far. When none does, nobody who writes fairly good words is sent away. */
  private double other() { double v = 0; for (String l : queue) if (!l.equals("en")) for (Ear e : all()) { String t = Tongue.bare(e.text()); if (letters(t) > 3) v = Math.max(v, Tongue.fit(l, t, Collections.emptyList())); } return v; }
  /** Only a thing in English, and less of it than you said: "notification" was the beginning of "notification odu". */
  static boolean thin(Tongue.Said s, double spoken) { return s.lang.equals("en") && letters(s.text) < spoken * 8.5 && !Tongue.ends(s.text) && !s.text.toLowerCase(Locale.ROOT).matches(".*\\b(?:open|close|play|pause|stop|start|show|turn|switch|read|go|take|put|make|set|call|send|tell|what|what's|how|when|where|who|which|is|are|increase|decrease|raise|lower|next|previous|back|home|scroll|search|find|lock|unlock|enable|disable|change|cancel|delete|skip|resume|settings|kholo|chalao|karo|madu|cheyyi)\\b.*"); }
  /** Which of the waiting languages do the words so far sound like? "varthalu" is Telugu, no matter who writes it down. That one comes next. */
  private void guess() {
    if (queue.size() < 2) return; String best = null; double top = 0, first = 0; for (String l : queue) { double v = 0; if (!l.equals("en")) for (Ear e : all()) { String t = Tongue.bare(e.text()); if (letters(t) > 3) v = Math.max(v, Tongue.fit(l, t, Collections.emptyList())); } if (l.equals(queue.peek())) first = v; if (v > top) { top = v; best = l; } }
    if (best != null && top > first + .1) { queue.remove(best); queue.addFirst(best); }
  }
  /** Does the sentence clearly go on, in the language that makes sense? */
  boolean goesOn() {
    double top = .6; int most = 0; for (Ear e : all()) most = Math.max(most, letters(e.text())); boolean goes = false, any = false; for (Ear e : all()) { String t = Tongue.strip(e.text()); if (letters(t) < 2 || letters(e.text()) < most * .5) continue; boolean g = Tongue.goesOn(t); any |= g; double f = Tongue.fit(e.lang.substring(0, 2), t, Collections.emptyList()); if (f > top + .001) { top = f; goes = g; } else if (Math.abs(f - top) <= .001) goes |= g; } return top > .6 ? goes : any;
  }
  private List<Ear> all() { List<Ear> l = new ArrayList<>(far.values()); if (near != null) l.add(near); return l; }
  /** What it sounds like so far, to show it while you talk. */
  String part(String now) {
    String best = near == null ? "" : near.text(); double top = best.isEmpty() ? 0 : letters(best) * (.3 + Tongue.fit("en", best, Collections.emptyList()));
    for (String l : far.keySet()) { String t = far.get(l).text(); double v = t.isEmpty() ? 0 : letters(t) * (.3 + Tongue.fit(l, t, Collections.emptyList())) * (l.equals(now) ? 1.2 : 1.05); if (v > top) { top = v; best = t; } } return best;
  }
  /** The best guesses in each language so far. */
  Map<String, List<String>> heard() {
    Map<String, List<String>> m = new LinkedHashMap<>(); List<String> en = new ArrayList<>(); Ear f = far.get("en"); List<String> a = f == null ? en : f.heard(), b = near == null ? en : near.heard(); if (f != null && !f.sure(calm) && !b.isEmpty() && (a.isEmpty() || letters(b.get(0)) > letters(a.get(0)))) { List<String> x = a; a = b; b = x; } // Google's is better, but later: until it is sure, the one that has written more comes first
    en.addAll(a); for (String x : b) if (!en.contains(x)) en.add(x); if (!en.isEmpty()) m.put("en", en);
    for (String l : far.keySet()) if (!l.equals("en")) { List<String> h = far.get(l).heard(); if (!h.isEmpty()) m.put(l, h); } return m;
  }
  /** When each one was ready, counted from t0. Only for the test log. */
  String times(long t0) { StringBuilder b = new StringBuilder(near == null ? "" : "near " + (near.at == 0 ? "-" : near.at - t0)); for (String l : far.keySet()) b.append(", ").append(l).append(' ').append(far.get(l).at == 0 ? "-" : far.get(l).at - t0); return b.toString(); }
  /** The recording begins with your "Nikhil": it is neither counted nor compared. */
  boolean first;
  private String words(String t) { return first ? Tongue.bare(t) : t; }
  private double time(double spoken) { return first ? Math.max(.2, spoken - .45) : spoken; }
  private static int letters(String t) { return Tongue.rough(t).replace(" ", "").length(); }
  /** Do two languages write the same sounds, and does it make sense in one of them? Then the others would only write them once more. English words come back this way in every alphabet. */
  private boolean agree(Map<String, List<String>> m, double spoken) {
    List<String> b = new ArrayList<>(); List<Double> f = new ArrayList<>(); List<Boolean> much = new ArrayList<>(); for (String l : m.keySet()) { String x = words(m.get(l).get(0)); if (letters(x) < time(spoken) * 5) continue; StringBuilder s = new StringBuilder(); for (String w : x.trim().split("\\s+")) s.append(Tongue.bones(w)); if (s.length() > 2) { b.add(s.toString()); f.add(Tongue.fit(l, x, Collections.emptyList(), true)); boolean known = x.trim().split("\\s+").length > 3 || Tongue.steps(l, x) != null; for (String o : m.get(l)) if (!known && Commands.like(Tongue.rough(o), Tongue.rough(x)) >= .85) known = Tongue.steps(l, words(o)) != null; much.add(known); } } // two or three words that are no command may still be one in a language that has not been asked
    for (int x = 0; x < b.size(); x++) for (int y = 0; y < x; y++) if (Commands.like(b.get(x), b.get(y)) >= 0.78 && Math.max(f.get(x), f.get(y)) >= 0.9 && (queue.isEmpty() || much.get(f.get(x) > f.get(y) ? x : y))) return true; return false;
  }
  /** Do the two that know English write nearly the same, and is it English? Then nobody else has to be asked. */
  private boolean both(double spoken) { Ear e = far.get("en"); if (near == null || e == null || !e.sure(calm)) return false; String x = words(e.text()), y = words(near.text()); return letters(x) >= time(spoken) * 6 && Commands.like(Tongue.rough(x), Tongue.rough(y)) >= .75 && Tongue.fit("en", x, Collections.emptyList()) >= .6 && !Tongue.foreign(x); }
  /** Has one language finished, with words that make sense and cover all you said? */
  private boolean strong(double spoken) { if (both(spoken)) return true; for (String l : far.keySet()) if (sense(far.get(l), l, spoken)) return true; return near != null && sense(near, "en", spoken); }
  private boolean sense(Ear e, String l, double spoken) { if (!e.sure(calm)) return false; List<String> h = e.heard(); if (h.isEmpty()) return false; String x = words(h.get(0)).trim(); return letters(x) >= time(spoken) * 7 && Tongue.fit(l, x, Collections.emptyList(), true) >= 0.9 && (x.split("\\s+").length > 2 || Tongue.steps(l, x) != null); } // the Hindi one also makes nearly good Hindi out of Telugu, so nearly is not enough, and two words that are no command are too few to be sure
  /** Does somebody have words for all the time you talked? called: the name in front does not count. */
  static boolean whole(Map<String, List<String>> m, double spoken, boolean called) { for (List<String> l : m.values()) if (letters(called ? Tongue.bare(l.get(0)) : l.get(0)) >= spoken * 6) return true; return false; }
  /** True when the good recognisers were there and heard no words at all, so it was a noise or a voice far away. */
  boolean nothing() { int n = 0; List<Ear> all = new ArrayList<>(far.values()); if (near != null) all.add(near); for (Ear e : all) { if (!e.heard().isEmpty()) return false; if (e.blank(calm) || e.over() && (e.error == SpeechRecognizer.ERROR_NO_MATCH || e.error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)) n++; } return n > 1 || n == 1 && far.isEmpty(); }
  /** Was it only "Nikhil"? */
  private static boolean name(Map<String, List<String>> m) { boolean yes = false; for (List<String> l : m.values()) { String x = l.get(0).trim(); if (Tongue.wake(x) > 0) { if (!Tongue.strip(x).isEmpty()) return false; yes = true; } else if (x.indexOf(' ') > 0) return false; } return yes; }
  private final long born = SystemClock.elapsedRealtime(); private long late; private int pads; // late: how much of the sound was there before anybody could listen. You said it while Nikhil was still busy with the sentence before, and the one on this phone needs about as long as you talked
  private long t0, calm; private Map<String, List<String>> was; private int same, ready = -1; private boolean sense;
  /** You are quiet now, but perhaps you go on. A second of silence at once makes the recognisers write down the words they still hold back, about 0.2 s sooner, and nothing is lost. */
  void pause() { if (calm > 0) return; calm = SystemClock.elapsedRealtime(); late = Math.max(0, Math.min(2500, sound.ms() - 1000L * pads++ - (calm - born) - 1100)); sound.put(new short[Ear.RATE]); if (!queue.isEmpty()) for (Ear e : far.values()) if (e.text().isEmpty() && calm - e.born > 500 && !slow(e)) e.finish(); } // who wrote nothing at all makes room for the next language
  void resume() { calm = 0; for (String l : new ArrayList<>(far.keySet())) if (far.get(l).enough || far.get(l).gave) { far.remove(l).drop(); queue.add(l); } more(); } // who was sent away too early hears it from the start
  boolean paused() { return calm > 0; }
  void end() { sound.end(); }
  /** In the silence: a language that wrote nothing makes room for the next one. */
  void hurry(Collection<String> names, double spoken) {
    long now = SystemClock.elapsedRealtime(), t = now - calm; if (calm == 0 || queue.isEmpty()) { more(); return; } free();
    for (Ear e : far.values()) if (!e.over() && !e.enough && e.text().isEmpty() && now - Math.max(e.born, calm) > 300 && !slow(e)) e.finish(); if (t > 240) swap(names, t > 300 ? spoken : 0); more();
  }
  /** Who said that it understood nothing makes room at once. */
  private void free() { if (calm > 0 && !queue.isEmpty()) for (Ear e : far.values()) if (!e.over() && !e.gave && e.text().isEmpty() && e.blank(calm)) e.give(); }
  /** Has somebody already written more than this, with another end? "Remind me to call Amma tomorrow", while another one has "... tomorrow 10": then the last words are still on their way to the one who understands them. */
  boolean more(String text) {
    String x = Tongue.rough(text).replace(" ", ""); if (x.length() < 4) return false; boolean longer = false;
    for (Ear e : all()) { String y = Tongue.rough(words(e.text())).replace(" ", ""); if (y.length() < x.length() + 2) { if (e.sure(calm) && Commands.like(x, y) >= .85) return false; continue; } longer |= Commands.like(x.substring(x.length() - 4), y.substring(y.length() - 4)) < .5; } return longer;
  }
  /** Has everybody written all they heard and is nobody left to ask, or is one of them quite sure? */
  boolean settled(double spoken) { if (calm > 0 && strong(spoken)) return true; if (calm == 0 || !queue.isEmpty() || far.isEmpty()) return false; boolean any = false; for (Ear e : far.values()) { if (!e.sure(calm)) return false; any |= !e.text().isEmpty(); } return any; }
  /** The sound is over: waits until everyone has finished, or until there is no doubt. clear: is this a known command? spoken: how many seconds you talked. */
  Map<String, List<String>> finish(long max, double spoken, Predicate<Map<String, List<String>>> clear, Collection<String> names) throws InterruptedException {
    if (t0 == 0) t0 = SystemClock.elapsedRealtime(); sound.end(); Map<String, List<String>> m; while ((m = look(max, spoken, clear, names)) == null) Thread.sleep(25); return m;
  }
  private boolean loose;
  /** Could more words belong to this? "Search for a new Kannada" may go on with "song on YouTube". Then somebody has to have finished first, which costs a tenth of a second. */
  static boolean loose(Map<String, List<String>> m, Collection<String> names) {
    Tongue.Said s = Tongue.choose(m, "en", names); if (s.steps == null) return true; String[] c = s.steps.get(s.steps.size() - 1);
    return c.length > 1 && !c[1].isEmpty() && c[0].matches("search|web|watch|site|message|remind|list|type|write|play|songs|translate|meaning|about|routine|fix|navigate|route|near|weather|clock|alarm|call|dial|talk|open");
  }
  /** Who has finished is asked before the words are read: the last words often come in between. */
  private Map<String, List<String>> look(long max, double spoken, Predicate<Map<String, List<String>>> clear, Collection<String> names) {
    free(); more(); long t = SystemClock.elapsedRealtime() - t0; Ear en = far.get("en"); boolean n = near == null || near.sure(calm), f = queue.isEmpty(), google = en != null && en.sure(calm); int over = near != null && n ? 1 : 0, open = 0; for (Ear e : far.values()) if (e.sure(calm)) over++; else { open++; f = false; }
    Map<String, List<String>> m = heard(); boolean whole = !m.isEmpty() && whole(m, time(spoken), first);
    same = m.equals(was) ? same + 1 : 0; was = m; if (same == 0 || over != ready) { ready = over; sense = !m.isEmpty() && (agree(m, spoken) || whole && clear.test(m) || strong(spoken)); loose = sense && over == 0 && loose(m, names); }
    if (sense && !(loose && t < 700) && (same >= 3 || open == 0 && !far.isEmpty())) return m; // what was written at the end does not change any more
    if (f && (n || google && m.containsKey("en"))) return m;
    long more = n ? 0 : late; boolean fits = false; if (t > max + more && whole) for (String l : m.keySet()) fits |= Tongue.fit(l, m.get(l).get(0), names) >= (f ? .6 : .85); // while a language has not answered yet, nearly good is not good enough
    if (t > max + more && (fits || t > max * 3 / 2 + more)) return m; // half a sentence is worth a little more patience
    if (spoken < 1.2 && same >= 4 && name(m)) return m;
    if (m.isEmpty() && t > (spoken < .8 ? 900 : open > 0 && !Ear.cut() ? max : 1500) + more) return m; // nobody heard a word: a noise. While Google has not answered at all it is only slow, and asking again would make it refuse everything for seconds
    if (same % 4 == 3) swap(names, t > 250 ? spoken : 0);
    boolean silent = !far.isEmpty(), cut = Ear.cut(); for (Ear e : far.values()) silent &= (cut || !e.over()) && e.text().isEmpty();
    if (t > 1200 + more && same > 6 && !m.isEmpty() && clear.test(m)) return m; // something Nikhil can do, and nobody has written more for a while
    if (t > 1200 && n && google && same > 6 && !m.isEmpty() && (over > 2 && t > 1400 || Tongue.choose(m, "en", names).steps != null)) return m; // three have finished, and the last one asked writes nothing more: it would only cost seconds
    if (t > (cut ? 250 : 1300) && silent && n && same > (cut ? 2 : 6) && m.containsKey("en") && (sense || Tongue.fit("en", m.get("en").get(0), Collections.emptyList()) >= 0.75)) return m; // Google does not answer now, so what this phone heard has to do
    return t > 900 + more && (open == 0 || t > 1600) && nothing() ? m : null;
  }
  /** Always call this at the end: a recogniser that stays open, or still waits for more sound, blocks all the next ones. */
  void drop() { sound.end(); queue.clear(); if (near != null) near.drop(); for (Ear e : far.values()) e.drop(); }
}
