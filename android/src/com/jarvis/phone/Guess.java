package com.jarvis.phone;
import java.util.*;

/** When nobody wrote a sentence Nikhil knows, this compares the sound of everything they wrote with things people often say to it. "Sankalpa kadime maadu" is nearly "sound swalpa kadime maadu", so it means: a little quieter. Only for harmless things; calls, messages, alarms and everything with a number are never guessed. Plain Java, tested on the PC. */
final class Guess {
  static final class Hit { String[] step; String text, lang, heard; double score, second; boolean two; String from; public String toString() { return String.format(Locale.ROOT, "%.2f/%.2f %s = %s (%s)", score, second, text, String.join(":", step), heard); } }
  /** (a|b) is a choice, [a] can be left out, @ is one of the usual apps. */
  private static final String[][] SAY = {
    {"en", "what is the time|what time is it|what's the time now|what's the date today|what is the date|(what's|what is) the weather [today|like]|how is the weather [today]|(increase|raise|turn up|decrease|reduce|turn down|lower) the (volume|sound) [a little]|show [the] numbers|hide [the] numbers|make it (louder|quieter)|volume (up|down)|play [the] next song|play the previous song|next song please|(pause|stop) the (music|song)|play (some|a|good) (music|song)|play a good song|play (telugu|kannada|hindi|new) songs|go back please|go to the home screen|scroll down|scroll up|take a screenshot|(turn|switch) (on|off) the (torch|flashlight)|how much battery is left|(what is the|tell me the|show the) cricket score|(give|tell) me the news|what's the news today|show [my] notifications|change your voice|say that again|(increase|reduce) the brightness|what song is this|read my shopping list|open @|please open @"},
    {"te", "[ippudu] time entha [ayindi]|sound [koncham] (penchu|thagginchu)|volume [koncham] (penchu|thagginchu)|[manchi|oka|oka manchi] pata pettu|[manchi|telugu] patalu pettu|[manchi] telugu patalu pettu|tharvatha pata [pettu]|pata aapu|venakki vellu|home ki vellu|(kindaki|paiki) scroll chey|battery entha undi|screenshot theeyi|torch (on|off) chey|[eeroju|ivala] vathavaranam ela undi|varthalu cheppu|cricket score (cheppu|entha)|gonthu marchu|malli cheppu|brightness (penchu|thagginchu)|idi em pata|nambarlu (chupinchu|pettu|teesey)|shopping list chaduvu|@ open (chey|cheyyi|cheyi)"},
    {"kn", "[eega] time eshtu [aaytu]|sound [swalpa] (jaasti|kadime) maadu|volume [swalpa] (jaasti|kadime) maadu|[ondolle|ondu|ondu olle|olle] haadu haaku|[kannada] haadugalu haaku|mundina haadu [haaku]|haadu nillisu|hinde hogu|home ge hogu|(kelage|mele) scroll maadu|battery eshtide|screenshot tege|torch (on|off) maadu|[ivattu] havamana hegide|suddi helu|cricket score (helu|eshtu)|dhwani badalisu|matte helu|brightness (jaasti|kadime) maadu|idu yaava haadu|nambar (torisu|tege)|shopping list odu|@ open maadu"},
    {"hi", "[abhi] kitne baje [hai|hain]|[abhi] time kya hua [hai]|[abhi] time kitna hua|(awaaz|sound|volume) [thodi|zara] kam (karo|kar do)|(awaaz|sound|volume) [thodi|zara] (badhao|badha do)|[koi] [achcha] gaana (chalao|bajao|lagao|sunao)|hindi gaane chalao|agla gaana [chalao|lagao]|gaana band karo|gaana roko|peeche jao|home par jao|(neeche|upar) scroll karo|battery kitni hai|screenshot lo|torch (chalu|band) karo|[aaj] mausam kaisa hai|aaj ka mausam kaisa hai|samachar sunao|khabar sunao|cricket score (batao|kya hai)|awaaz badlo|phir se bolo|brightness (badhao|kam karo)|ye kaunsa gaana hai|nambar (dikhao|lagao|hatao)|shopping list padho|@ (kholo|chalu karo|open karo)"}};
  static final String[] APPS = "youtube whatsapp instagram camera chrome google maps gallery photos settings calculator facebook telegram spotify vitune gmail calendar clock contacts flipkart amazon netflix hotstar snapchat".split(" ");
  private static final class Line { String say; byte[] sound; int lang, app = -1, key; String[] step; float size; }
  private static final String[] LANGS = {"en", "te", "kn", "hi"}; private static volatile List<Line> all; private static volatile int keys;
  private static List<Line> lines() {
    if (all != null) return all; List<Line> out = new ArrayList<>(); Map<String, Integer> steps = new HashMap<>();
    for (int g = 0; g < SAY.length; g++) for (String one : top(SAY[g][1])) for (String x : open(one)) for (int k = x.contains("@") ? 0 : -1; k < (x.contains("@") ? APPS.length : 0); k++) {
      String a = k < 0 ? null : APPS[k]; String[] l = SAY[g]; Line n = new Line(); n.lang = g; n.app = k; n.say = (a == null ? x : x.replace("@", a)).replaceAll("\\s+", " ").trim(); List<String[]> c = Tongue.steps("en", n.say); if (c == null || c.size() != 1) { if (bad != null) bad.add(l[0] + ": " + n.say); continue; } n.step = a != null ? new String[]{"open", a} : c.get(0); String key = String.join(":", n.step); if (!steps.containsKey(key)) steps.put(key, steps.size()); n.key = steps.get(key); n.sound = code(sound(n.say)); n.size = size(n.sound); out.add(n); }
    keys = steps.size(); all = out; return out;
  }
  /** Only for the tests: sentences of the book that Nikhil itself does not understand. */
  static List<String> bad; static int count() { return lines().size(); }
  private static List<String> top(String t) { List<String> o = new ArrayList<>(); int d = 0, from = 0; for (int i = 0; i <= t.length(); i++) { char c = i < t.length() ? t.charAt(i) : '|'; if (c == '(' || c == '[') d++; else if (c == ')' || c == ']') d--; else if (c == '|' && d == 0) { o.add(t.substring(from, i)); from = i + 1; } } return o; }
  private static List<String> open(String t) {
    int a = -1; for (int i = 0; i < t.length() && a < 0; i++) if (t.charAt(i) == '(' || t.charAt(i) == '[') a = i; if (a < 0) return Collections.singletonList(t); int b = t.indexOf(t.charAt(a) == '(' ? ')' : ']', a); List<String> o = new ArrayList<>(), in = new ArrayList<>(Arrays.asList(t.substring(a + 1, b).split("\\|"))); if (t.charAt(a) == '[') in.add("");
    for (String x : in) o.addAll(open(t.substring(0, a) + x + t.substring(b + 1))); return o;
  }

  // ---- how alike two sounds are ----
  static String sound(String t) { return Tongue.rough(t.replaceAll("(?i)\\b7\\b", "seven")).replace(" ", ""); }
  private static final String[] NEAR = "kg35 td35 pb35 pf40 vb45 vf45 sc45 sj50 cj35 mn40 lr50 dr60 ln60 nr70 tk75 kp80 gd75 bd75 yi30 vu40 vo50 ei25 ae30 ao30 ou20 ai50 au45 eo45 iu60 ts60 cs45 ck75 gj60 tc55 dj60 lv75 vm70 bm65 dn65 hk70 hg75 hf60 hv70 wa0 wo0 wu20 we30 wi50".split(" ");
  private static final float[][] COST = new float[36][36]; private static final float[] GAP = new float[36];
  private static int at(char c) { return c >= 'a' && c <= 'z' ? c - 'a' : c >= '0' && c <= '9' ? 26 + c - '0' : 25; }
  static {
    for (int i = 0; i < 36; i++) { char c = i < 26 ? (char) ('a' + i) : '0'; GAP[i] = "aeiouw".indexOf(c) >= 0 ? .45f : c == 'h' ? .35f : c == 'y' || c == 'v' ? .6f : c == 'n' || c == 'm' || c == 'r' ? .75f : 1; }
    for (int i = 0; i < 36; i++) for (int j = 0; j < 36; j++) COST[i][j] = i == j ? 0 : i < 26 && j < 26 && "aeiou".indexOf('a' + i) >= 0 && "aeiou".indexOf('a' + j) >= 0 ? .5f : 1;
    for (String n : NEAR) { int a = at(n.charAt(0)), b = at(n.charAt(1)); COST[a][b] = COST[b][a] = Integer.parseInt(n.substring(2)) / 100f; }
  }
  static byte[] code(String a) { byte[] b = new byte[a.length()]; for (int i = 0; i < b.length; i++) b[i] = (byte) at(a.charAt(i)); return b; }
  static float size(byte[] a) { float s = 0; for (byte x : a) s += GAP[x]; return s; }
  /** 1 for the same sounds, 0 for nothing in common. */
  static double like(String a, String b) { byte[] x = code(a), y = code(b); float m = Math.max(size(x), size(y)); return m == 0 ? 0 : Math.max(0, 1 - far(x, y, 1e9f, new float[y.length + 1]) / m); }
  /** How far two sounds are apart. As soon as it is more than most, the rest does not matter. */
  static float far(byte[] a, byte[] b, float most, float[] p) {
    int m = b.length; p[0] = 0; for (int j = 1; j <= m; j++) p[j] = p[j - 1] + GAP[b[j - 1]];
    for (byte x : a) { float[] c = COST[x]; float gap = GAP[x], d = p[0], left = d + gap, least = left; p[0] = left; for (int j = 1; j <= m; j++) { int y = b[j - 1]; float o = p[j], v = o + gap, w = left + GAP[y], z = d + c[y]; if (w < v) v = w; if (z < v) v = z; p[j] = left = v; d = o; if (v < least) least = v; } if (least > most) return 1e6f; } return p[m];
  }

  private static final class Heard { int lang, rank; String text; byte[] sound; float size; }
  private static volatile boolean[] has; private static volatile int of = -1;
  /** Which of the usual apps are on this phone? Asked once. */
  private static boolean[] has(Collection<String> names) { if (of != names.size()) { boolean[] h = new boolean[APPS.length]; for (int i = 0; i < h.length; i++) h[i] = Tongue.app(APPS[i], names) != null; has = h; of = names.size(); } return has; }
  /** Does the slow part before it is needed. */
  static int prepare(Collection<String> names) { has(names); return lines().size(); }
  /** What was probably meant, with how sure that is, or null when nothing is near. heard: the guesses of each language without the name. names: the apps on this phone. */
  static Hit find(Map<String, List<String>> heard, Collection<String> names) { return find(heard, names, false); }
  /** first: the first word may still be the name, written as another word. */
  private static Hit find(Map<String, List<String>> heard, Collection<String> names, boolean first) {
    List<Heard> h = new ArrayList<>(); for (String l : heard.keySet()) { int lang = Arrays.asList(LANGS).indexOf(l); if (lang < 0) continue; Set<String> seen = new HashSet<>(); for (String t : heard.get(l)) { String s = sound(t); if (seen.size() < 5 && s.length() >= 5 && seen.add(s)) h.add(heard(lang, s, t, seen.size() - 1)); int k = t.trim().indexOf(' '); if (first && k > 0 && seen.size() < 6 && (s = sound(t.trim().substring(k))).length() >= 7 && seen.add(s)) h.add(heard(lang, s, t.trim().substring(k + 1), seen.size() + 1)); } } if (h.isEmpty()) return null;
    List<Line> book = lines(); boolean[] has = has(names); float[] top = new float[keys], each = new float[4]; int longest = 0; for (Line n : book) longest = Math.max(longest, n.sound.length); float[] p = new float[longest + 1]; Line best = null; float score = 0; Heard by = null; boolean two = false;
    for (Line n : book) {
      if (n.app >= 0 && !has[n.app]) continue; float high = 0; Heard from = null; Arrays.fill(each, 0);
      for (Heard x : h) { if (x.size < n.size * .55f || x.size > n.size * 1.6f) continue; float m = Math.max(x.size, n.size), v = 1 - far(x.sound, n.sound, m * .6f, p) / m - .01f * x.rank; if (v > each[x.lang]) each[x.lang] = v; if (v > high) { high = v; from = x; } }
      if (from == null) continue; boolean b = false; for (int l = 0; l < 4; l++) if (l != from.lang && each[l] > .5f) { high += .3f * (each[l] - .5f); b |= each[l] > .55f; } high = Math.min(1, high); if (high > top[n.key]) top[n.key] = high; if (best == null || high > score) { best = n; score = high; by = from; two = b; }
    }
    if (best == null) return null; Hit g = new Hit(); g.score = score; g.step = best.step; g.text = best.say; g.lang = LANGS[best.lang]; g.heard = by.text; g.from = LANGS[by.lang]; g.two = two; for (int k = 0; k < top.length; k++) if (k != best.key) g.second = Math.max(g.second, top[k]); return g;
  }
  private static Heard heard(int lang, String s, String t, int rank) { Heard x = new Heard(); x.lang = lang; x.text = t; x.rank = rank; x.sound = code(s); x.size = size(x.sound); return x; }
  /** Fills in the command of a sentence nobody understood, when something Nikhil knows sounds nearly the same. Clear words that make sense need much more than words that do not. */
  static Hit use(Tongue.Said s, Map<String, List<String>> all, Collection<String> names, boolean called) {
    boolean lost = s.steps != null && s.steps.size() == 1 && s.steps.get(0)[0].equals("open") && Tongue.app(s.steps.get(0)[1], names) == null; if (s.steps != null && !lost) return null; Hit g = find(Tongue.after(all, called), names, called); if (g == null) return null;
    double more = g.score - g.second; boolean clear = s.sure && s.text.trim().indexOf(' ') > 0 && Tongue.fit(s.lang, s.text, names, true) >= .8, yes = lost ? g.score >= .8 && more >= .2 : clear ? g.score >= .86 && more >= .2 || g.score >= .75 && more >= .22 && !g.from.equals(s.lang) : g.score >= .72 && more >= .1 || g.score >= .66 && more >= .15 && g.two;
    if (!yes) return null; s.steps = new ArrayList<>(Collections.singletonList(g.step.clone())); s.text = g.text; s.lang = g.lang; s.sure = true; return g;
  }
}
