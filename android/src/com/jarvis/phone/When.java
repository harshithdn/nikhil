package com.jarvis.phone;
import java.util.*;
import java.util.regex.*;

/** Finds a time in a sentence, such as "tomorrow at half past six in the morning", in 5 minutes, రేపు ఉదయం 6 గంటలకు, ನಾಳೆ ಬೆಳಿಗ್ಗೆ 6 ಗಂಟೆಗೆ or कल सुबह साढ़े 6 बजे. Plain Java, so it can be tested on the PC. */
final class When {
  /** hour: 0 to 23, or -1 when only a day or a span was said. day: 0 today, 1 tomorrow, 2 the day after, -1 not said. span: seconds from now, 0 when a clock time was said. sure: morning or evening was said too. week: 1 Sunday to 7 Saturday, or 0. weekly: every week on that day. daily: every day. rest: the sentence without its time. */
  int hour = -1, minute, day = -1, span, week; boolean sure, daily, weekly; String rest = "";

  private static final String[] ONES = "zero one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen".split(" "), TENS = "x x twenty thirty forty fifty".split(" ");
  // number words of the other languages, in the simple spelling of Tongue.rough
  private static final String TE = "okati rendu mudu nalugu aidu aru edu enimidi tomidi padi padakondu panendu", KN = "ondu eradu muru naku aidu aru elu entu ombatu hatu hanondu haneradu", HI = "ek do tin car panc ce sat at no das gyara bara";
  private static final Map<String, Integer> NUM = new HashMap<>(), HERE = new HashMap<>(); // English; the other three, apart, because "at" is eight and "car" is four in Hindi
  static {
    for (int i = 0; i < ONES.length; i++) NUM.put(ONES[i], i); for (int i = 2; i < TENS.length; i++) NUM.put(TENS[i], i * 10); for (String l : new String[]{TE, KN, HI}) { String[] w = l.split(" "); for (int i = 0; i < w.length; i++) if (!HERE.containsKey(w[i])) HERE.put(w[i], i + 1); }
    for (String x : "nalgu 4,nalku 4,nalaku 4,eidu 5,ayidu 5,yedu 7,yelu 7,yentu 8,tombidi 9,padkondu 11,panedu 12,cah 6,ca 6,ceh 6,nau 9,nav 9,gyarah 11,barah 12,pandrah 15,pandra 15,bis 20,tis 30,calis 40,pacas 50,iravai 20,mupai 30,nalabai 40,yabai 50,ipatu 20,muvatu 30,nalavatu 40,aivatu 50,padihenu 15,padihene 15,hadinaidu 15,oka 1,vokati 1,oru 1".split(",")) { String[] p = x.split(" "); HERE.put(p[0], Integer.parseInt(p[1])); }
  }
  /** The words in one simple spelling, with every number in digits: "twenty five" is 25 and empty, ఆరున్నరకు is 6 and ara. */
  /** Words in the simple spelling, with the numbers among them in digits: "iravai aidu" is 25. */
  static String digits(String[] rough) { StringBuilder b = new StringBuilder(); for (int i = 0; i < rough.length; i++) { Integer v = HERE.get(rough[i]); if (v == null) v = NUM.get(rough[i]); if (v != null && v >= 20 && v % 10 == 0 && i + 1 < rough.length) { Integer u = HERE.get(rough[i + 1]); if (u != null && u > 0 && u < 10) { v += u; i++; } } b.append(b.length() > 0 ? " " : "").append(v != null ? String.valueOf(v) : rough[i]); } return b.toString(); }
  private static String[] words(String[] w) {
    int n = w.length; String[] r = new String[n]; for (int i = 0; i < n; i++) { String x = w[i]; if (x.matches("[:\\d]+")) { r[i] = x; continue; } boolean latin = x.matches("[a-z']+");
      if (latin) { Integer v = NUM.get(x); if (v != null) { if (v >= 20 && i + 1 < n && NUM.containsKey(w[i + 1]) && NUM.get(w[i + 1]) > 0 && NUM.get(w[i + 1]) < 10) { r[i] = String.valueOf(v + NUM.get(w[i + 1])); r[++i] = ""; } else r[i] = String.valueOf(v); continue; }
        if (x.matches("an?") && i + 1 < n && w[i + 1].matches("hour|minute|second") && (i == 0 || !w[i - 1].equals("half"))) { r[i] = "1"; continue; } r[i] = plain(x); continue; }
      String y = Tongue.rough(x); Integer v = HERE.get(y); if (v != null) { r[i] = String.valueOf(v); continue; } if (y.equals("kal") && x.charAt(0) > '\u0B80') y = "call"; // కాల్ and ಕಾಲ್ are "call", कल is tomorrow
      java.util.regex.Matcher m = java.util.regex.Pattern.compile("(.+?)(u?n+ara|uvare|yvare|vare)(ku|ki|ke|ge)?").matcher(y); if (m.matches()) for (String e : new String[]{"", "u", "i", "a"}) if (HERE.containsKey(m.group(1) + e)) { r[i] = HERE.get(m.group(1) + e) + ":30"; break; } if (r[i] == null) { m = java.util.regex.Pattern.compile("(.+?)(ku|ki|ke|ge|inti\\w*|intiki)").matcher(y); if (m.matches() && HERE.containsKey(m.group(1))) r[i] = String.valueOf(HERE.get(m.group(1))); } if (r[i] == null) r[i] = y.equals("ded") ? "1.5" : y.equals("dai") ? "2.5" : y; }
    return r;
  }
  private static final String HOUR = "gant[ae]?\\w*|gantal\\w*|baj[eay]\\w*|baj|gnt\\w*|gante\\w*|o'?clock|oclock|avar\\w*", MIN = "minutes?|mins?|min[aeiu]t\\w*|nimis\\w*|nimus\\w*", SEC = "seconds?|secs?|sekend\\w*|sekand\\w*|sekan\\w*|ksan\\w*", HR = "hours?|hrs?|gant[ae]lo\\w*|ghant[ae]?\\w*";
  private static final String MORNING = "morning|udayam\\w*|udayan\\w*|podun\\w*|poduna|tel+avar\\w*|belig\\w*|belag\\w*|muncan\\w*|subah?|subha|savere\\w*|sabere|dawn", NOON = "noon|midday", AFTER = "afternoon|madyanam\\w*|madyahn\\w*|madyan\\w*|dopahar|dopaher|dupahar|dofar|dofahar", EVENING = "evening|sayantr\\w*|sayankal\\w*|sanje\\w*|sanj\\w*|sam|sham", NIGHT = "night|tonight|ratri\\w*|ratre|rat|rati?ri", MIDNIGHT = "midnight|ardaratri\\w*|adirat";
  private static final String TOMORROW = "tomorrow|repu|repati|nale|nalege|kal", AFTERTOM = "elundi|nadidu|parso|parson", TODAY = "today|iroju|ivala|ivatu|ivattu|aj", DAILY = "daily|everyday|roj|rozu|roju|pratiroju|pratidin\\w*|dinalu|dinavu|harroj";
  private static final String[] DAYS = {"sunday|adivaram|banuvar\\w*|ravivar", "monday|somavaram|somavar\\w*|somvar", "tuesday|mangalavaram|mangalavar\\w*|mangalvar", "wednesday|budavaram|budavar\\w*|budvar", "thursday|guruvaram|guruvar\\w*|gurvar", "friday|sukravaram|sukravar\\w*|sukrvar", "saturday|sanivaram|sanivar\\w*"};

  /** The time in this sentence, or null when there is none. */
  static When find(String text) {
    String t = " " + text.toLowerCase(Locale.ROOT).replaceAll("(\\d)[:.](\\d{2})", "$1 : $2").replaceAll("(\\d)([ap])\\.?m\\b\\.?", "$1 $2m").replaceAll("\\b([ap])\\.? ?m\\b\\.?", "$1m").replaceAll("[,?!।]", " ").replaceAll("(\\d)(?=[^\\d\\s:])", "$1 ").replaceAll("\\s+", " ").trim() + " ";
    String[] w = t.trim().split(" "); int n = w.length; String[] r = words(w); boolean[] used = new boolean[n]; When o = new When(); boolean clock = false; int part = 0; // part: 1 morning, 2 noon to evening, 3 evening, 4 night, 5 noon, 6 midnight
    for (int i = 0; i < n; i++) { String x = r[i];
      if (x.matches(TOMORROW)) { o.day = Math.max(1, o.day); used[i] = true; if (i > 1 && r[i - 1].equals("after") && r[i - 2].equals("day")) { o.day = 2; used[i - 1] = used[i - 2] = true; if (i > 2 && r[i - 3].equals("the")) used[i - 3] = true; } }
      else if (x.matches(AFTERTOM)) { o.day = 2; used[i] = true; } else if (x.matches(TODAY)) { o.day = 0; used[i] = true; } else if (x.matches(DAILY) || x.equals("dina") && w[i].charAt(0) >= '\u0C80' && w[i].charAt(0) < '\u0D00' && (i == 0 || !r[i - 1].matches("i|a|ondu|yava|ela|kela|prati|hut\\w*|\\d+")) || i > 0 && r[i - 1].matches("every|prati|har") && x.matches("day|roju|roj|dina|din|morning|night|evening|" + MORNING)) { o.daily = true; used[i] = true; if (i > 0 && r[i - 1].matches("every|prati|har")) used[i - 1] = true; if (x.matches(MORNING)) part = 1; }
      else if (x.matches(MIDNIGHT)) { part = 6; used[i] = true; } else if (x.matches(NOON)) { part = 5; used[i] = true; } else if (x.matches(MORNING)) { part = 1; used[i] = true; } else if (x.matches(AFTER)) { part = 2; used[i] = true; } else if (x.matches(EVENING)) { part = 3; used[i] = true; } else if (x.matches(NIGHT)) { part = 4; used[i] = true; if (x.equals("tonight") && o.day < 0) o.day = 0; }
      else for (int d = 0; d < 7; d++) if (x.matches(DAYS[d]) || x.endsWith("days") && x.substring(0, x.length() - 1).matches(DAYS[d])) { o.week = d + 1; used[i] = true; if (x.endsWith("days")) o.weekly = true; if (i > 0 && r[i - 1].matches("every|each|prati|har")) { o.weekly = used[i - 1] = true; } }
    }
    for (int i = 0; i < n; i++) { int[] v = number(r, i); if (v == null || used[i]) continue; int at = i + v[1]; String next = at < n ? r[at] : "", then = at + 1 < n ? r[at + 1] : ""; boolean glued = r[i].matches("\\d+(:30|\\.5)"); int extra = extra(r, at); double q = v[0] + (extra > 0 || glued ? .5 : 0);
       if (extra > 0) { next = at + extra < n ? r[at + extra] : ""; }
      // a span: in 5 minutes, for an hour and a half, 10 నిమిషాల్లో
      boolean span = next.matches(MIN + "|" + SEC + "|hours?|hrs?") || next.matches("gante|ganta|gantala|gantalo\\w*|gantalu|gantegalu|gante?yali|gante?gala\\w*") && after(r, at + extra + 1) || next.matches("gante|gantalu|gantegalu|gante?galali|ganta|gantala") && before(r, i);
      if (span && !clock) { int unit = next.matches(MIN) ? 60 : next.matches(SEC) ? 1 : 3600; o.span += (int) Math.round(q * unit); for (int k = i; k <= at + extra && k < n; k++) used[k] = true; words(r, used, i, at + extra + 1); i = at + extra; if (i + 1 < n && r[i + 1].equals("and") && number(r, i + 2) != null) used[++i] = true; else if (i + 3 < n && r[i + 1].equals("and") && r[i + 2].equals("a") && r[i + 3].equals("half")) { o.span += unit / 2; used[i + 1] = used[i + 2] = used[i + 3] = true; i += 3; } continue; }
      if (clock || o.span > 0) continue; int h = v[0], m = 0, end = at; boolean said = false;
      if (next.equals(":") && then.matches("\\d{2}")) { m = Integer.parseInt(then); end = at + 2; said = true; }
      else if (glued) { m = 30; said = true; } else if (extra > 0) { m = 30; end = at + extra; said = true; } else if (next.matches("\\d{2}") && Integer.parseInt(next) < 60 && h < 25) { m = Integer.parseInt(next); end = at + 1; said = true; }
      else { int[] z = at < n ? number(r, at) : null; if (z != null && z[0] >= 10 && z[0] < 60 && h < 13 && !(at + z[1] < n && r[at + z[1]].matches(MIN))) { m = z[0]; end = at + z[1]; said = true; } }
      if (end < n && r[end].matches(HOUR)) { end++; said = true; int[] z = end < n ? number(r, end) : null; if (z != null && z[0] < 60 && end + z[1] < n && r[end + z[1]].matches(MIN)) { m = z[0]; end += z[1] + 1; } else if (end < n && r[end].matches("ara|arda|ardha|vare")) { m = 30; end++; } } else if (end < n && r[end].matches("ki|ku|ko|ge|ke|kki|par") && end > i + 1) end++;
      int from = i; if (i > 0 && r[i - 1].matches("sade|sadhe|sarhe|sare|saade|saadhe")) { m = 30; from--; said = true; } else if (i > 0 && r[i - 1].matches("sava|sva")) { m = 15; from--; said = true; } else if (i > 0 && r[i - 1].matches("paune|pone|paun")) { m = 45; h--; from--; said = true; }
      if (i > 1 && r[i - 1].equals("past")) { int back = r[i - 2].equals("half") ? 30 : r[i - 2].equals("quarter") ? 15 : -1; if (back > 0) { m = back; from = i - 2; said = true; if (from > 0 && r[from - 1].equals("a")) from--; } } else if (i > 1 && r[i - 1].matches("to|two|2") && r[i - 2].equals("quarter")) { m = 45; h--; from = i - 2; said = true; if (from > 0 && r[from - 1].equals("a")) from--; }
      boolean pm = end < n && r[end].equals("pm"), am = end < n && r[end].equals("am"); if (pm || am) { end++; said = true; o.sure = true; } boolean word = from > 0 && r[from - 1].matches("at|by|for|around|before|from|until|till"); if (h > 24 || h < 0 || !said && !word && part == 0) continue;
      if (h == 24) h = 0; if (pm && h < 12) h += 12; if (am && h == 12) h = 0; o.hour = h; o.minute = m; clock = true; for (int k = from; k < end && k < n; k++) used[k] = true; if (word) used[from - 1] = true; i = end - 1;
    }
    if (!clock && o.span == 0 && (o.day > 0 || o.week > 0 || part > 0)) for (int i = 0; i < n; i++) if (!used[i] && r[i].matches("[1-9]|1[0-2]") && (i == n - 1 || i > 0 && used[i - 1]) && !(i + 1 < n && !used[i + 1] && !r[i + 1].matches("to|and|for"))) { o.hour = Integer.parseInt(r[i]); clock = used[i] = true; break; } // "call amma tomorrow 10"
    if (o.span == 0) for (int i = 0; i < n; i++) if (r[i].matches("aragant\\w*|ardagant\\w*")) { o.span = 1800; used[i] = true; words(r, used, i, i + 1); clock = false; }
    if (o.span == 0) for (int i = 0; i + 1 < n; i++) if (r[i].matches("half|a|an|arda|ardha|ada|adha|ara") && !used[i]) { boolean an = i + 2 < n && r[i].equals("half") && r[i + 1].equals("an") && r[i + 2].equals("hour"); if (an || r[i].matches("arda|ardha|ada|adha|ara") && r[i + 1].matches("gant\\w*|hour")) { o.span = 1800; for (int k = i; k <= (an ? i + 2 : i + 1); k++) used[k] = true; words(r, used, i, an ? i + 3 : i + 2); clock = false; break; } if (r[i].matches("an?") && r[i + 1].matches("hour|minute")) { o.span = r[i + 1].equals("hour") ? 3600 : 60; used[i] = used[i + 1] = true; words(r, used, i, i + 2); break; } }
    if (o.span > 0) { o.hour = -1; o.rest = left(w, used); return o; }
    if (!clock && part >= 5) { o.hour = part == 5 ? 12 : 0; o.sure = clock = true; }
    if (clock) { int h = o.hour; if (!o.sure && part > 0) { o.sure = true; if (part == 1 && h == 12) h = 0; else if (part == 2 && h < 8) h += 12; else if (part == 3 && h < 12) h += 12; else if (part == 4) { if (h >= 6 && h < 12) h += 12; else if (h == 12) h = 0; if (h < 6 && h > 0 && o.day == 0) o.day = 1; } o.hour = h; } if (h > 12 || h == 0) o.sure = true; }
    if (!clock && o.day < 0 && o.week == 0 && !o.daily && part == 0) return null; if (!clock && part > 0) { o.hour = part == 1 ? 8 : part == 2 ? 14 : part == 3 ? 18 : 21; o.sure = true; }
    for (int i = 0; i + 1 < n; i++) if (!used[i] && used[i + 1] && r[i].matches("at|on|in|the|for|by|this|around|every|from|yes")) { used[i] = true; i = Math.max(-1, i - 2); } o.rest = left(w, used); return o;
  }
  private static String plain(String x) { return x.matches("o'?clock") ? "oclock" : x.length() < 3 || x.matches("morning|noon|afternoon|evening|night|tonight|midnight|midday|tomorrow|today|half|quarter|past|hours?|minutes?|seconds?|sunday|monday|tuesday|wednesday|thursday|friday|saturday|every|daily|everyday|after|before|from|until|till|around|the|and|day") ? x : Tongue.rough(x); }
  /** A number that starts at this word: {value, how many words}, or null. */
  private static int[] number(String[] r, int i) {
    if (i >= r.length || !r[i].matches("\\d{1,3}(:30|\\.5)?")) return null; return new int[]{Integer.parseInt(r[i].split("[:.]")[0]), i + 1 < r.length && r[i + 1].isEmpty() ? 2 : 1};
  }
  /** How many words after a number say "and a half". */
  private static int extra(String[] r, int at) { if (at + 2 < r.length && r[at].equals("and") && r[at + 1].equals("a") && r[at + 2].equals("half")) return 3; return at < r.length && r[at].matches("nara|unara|anara|ara|vare|uvare|yvare") ? 1 : 0; }
  private static boolean after(String[] r, int at) { return at < r.length && r[at].matches("lo|loni|loga|taruvata|tarvata|tarvat\\w*|bad|baad|me|men|mein|nantara|olage|bit\\w*|timer|taimar|ke|ali|ayaka|ayi\\w*"); }
  private static boolean before(String[] r, int i) { return i > 0 && r[i - 1].matches("in|for|after") || r[r.length - 1].matches("timer|taimar\\w*") || r[0].matches("timer|taimar"); }
  /** The small words around a span belong to it. */
  private static void words(String[] r, boolean[] used, int from, int to) { if (from > 0 && r[from - 1].matches("in|for|after|of")) used[from - 1] = true; if (to < r.length && r[to].matches("lo|loni|taruvata|tarvata|tarvat\\w*|bad|baad|me|men|mein|nantara|olage|from|ka|ki|ke|ali|bit\\w*")) { used[to] = true; if (r[to].equals("ke") && to + 1 < r.length && r[to + 1].matches("bad|baad|liye")) used[to + 1] = true; if (r[to].equals("from") && to + 1 < r.length && r[to + 1].equals("now")) used[to + 1] = true; } }
  private static String left(String[] w, boolean[] used) { StringBuilder b = new StringBuilder(); for (int i = 0; i < w.length; i++) if (!used[i]) b.append(b.length() > 0 ? " " : "").append(w[i]); return b.toString().trim(); }

  /** One short text that says the same: +300, 6:30, "d1 6:00", "week6 21:00" (the next Friday), "every6 21:00" (every Friday), "daily 6:00". A ? means that morning or evening was not said. */
  @Override public String toString() { return span > 0 ? "+" + span : ((daily ? "daily " : week > 0 ? (weekly ? "every" : "week") + week + " " : day < 0 ? "" : "d" + day + " ") + (hour < 0 ? "9:00?" : hour + ":" + (minute < 10 ? "0" : "") + minute + (sure ? "" : "?"))); }
  /** Back from that text, also from "2026-12-29 10:00". Null when it is no time. */
  static When of(String s) {
    Matcher m = Pattern.compile("\\+(\\d{1,6})").matcher(s.trim()); When w = new When(); if (m.matches()) { w.span = Integer.parseInt(m.group(1)); return w.span > 0 ? w : null; }
    m = Pattern.compile("(?:(daily|(?:week|every)([1-7])|d(\\d)|(\\d{4})-(\\d{1,2})-(\\d{1,2})[ T]) ?)?(\\d{1,2}):(\\d{2})(?::\\d{2})?(\\?)?").matcher(s.trim()); if (!m.matches()) return null; w.hour = Integer.parseInt(m.group(7)); w.minute = Integer.parseInt(m.group(8)); if (w.hour > 23 || w.minute > 59) return null; w.sure = m.group(9) == null;
    if (m.group(2) != null) { w.week = Integer.parseInt(m.group(2)); w.weekly = m.group(1).startsWith("every"); } else if (m.group(3) != null) w.day = Integer.parseInt(m.group(3)); else if (m.group(4) != null) w.date = new int[]{Integer.parseInt(m.group(4)), Integer.parseInt(m.group(5)), Integer.parseInt(m.group(6))}; else w.daily = m.group(1) != null; return w;
  }
  /** A moment in words, the way you say it: "tomorrow at 6:30 AM", రేపు ఉదయం 6:30కి, ನಾಳೆ ಬೆಳಿಗ್ಗೆ 6 ಗಂಟೆಗೆ, कल सुबह 6 बजे. again: "", "daily" or "week1" to "week7". */
  static String at(String l, Calendar t, Calendar now, String again) {
    Calendar a = (Calendar) now.clone(), b = (Calendar) t.clone(); for (Calendar x : new Calendar[]{a, b}) { x.set(Calendar.HOUR_OF_DAY, 12); x.set(Calendar.MINUTE, 0); x.set(Calendar.SECOND, 0); x.set(Calendar.MILLISECOND, 0); } long days = Math.round((b.getTimeInMillis() - a.getTimeInMillis()) / 86400000.); int k = l.equals("te") ? 1 : l.equals("kn") ? 2 : l.equals("hi") ? 3 : 0;
    Locale at = k == 0 ? Locale.ENGLISH : Locale.forLanguageTag(l + "-IN"); String name = new java.text.SimpleDateFormat("EEEE", at).format(t.getTime()), day = again.equals("daily") ? new String[]{"every day", "ప్రతి రోజూ", "ಪ್ರತಿ ದಿನ", "हर रोज़"}[k] : again.startsWith("week") ? new String[]{"every " + name, "ప్రతి " + name, "ಪ್ರತಿ " + name, "हर " + name}[k] : days <= 0 ? "" : days == 1 ? new String[]{"tomorrow", "రేపు", "ನಾಳೆ", "कल"}[k] : days < 7 ? (k == 0 ? "on " : "") + name : (k == 0 ? "on " : "") + new java.text.SimpleDateFormat("d MMMM", at).format(t.getTime());
    int m = t.get(Calendar.MINUTE); String c = clock(l, t); if (k == 0) return (day.isEmpty() ? "" : day + " ") + "at " + c; String when = part(l, t);
    String end = k == 1 ? m == 0 ? " గంటలకు" : "కి" : k == 2 ? m == 0 ? " ಗಂಟೆಗೆ" : "ಕ್ಕೆ" : " बजे"; return (day.isEmpty() ? "" : day + " ") + when + " " + c + end;
  }
  /** The part of the day, రాత్రి, ರಾತ್ರಿ or रात. Nothing in English, where the clock says AM or PM. */
  static String part(String l, Calendar t) { int h = t.get(Calendar.HOUR_OF_DAY), k = l.equals("te") ? 0 : l.equals("kn") ? 1 : l.equals("hi") ? 2 : -1; return k < 0 ? "" : PARTS[k][h < 4 || h >= 20 ? 3 : h < 12 ? 0 : h < 16 ? 1 : 2]; }
  private static final String[][] PARTS = {{"ఉదయం", "మధ్యాహ్నం", "సాయంత్రం", "రాత్రి"}, {"ಬೆಳಿಗ್ಗೆ", "ಮಧ್ಯಾಹ್ನ", "ಸಂಜೆ", "ರಾತ್ರಿ"}, {"सुबह", "दोपहर", "शाम", "रात"}};
  /** Only the clock: 6:30 AM in English, 6 or 6:30 in the others. */
  static String clock(String l, Calendar t) { int h = t.get(Calendar.HOUR), m = t.get(Calendar.MINUTE); if (h == 0) h = 12; String c = l.equals("en") || m > 0 ? h + ":" + (m < 10 ? "0" : "") + m : "" + h; return l.equals("en") ? (m == 0 ? "" + h : c) + (t.get(Calendar.AM_PM) == Calendar.AM ? " AM" : " PM") : c; }
  /** A length of time in words. of: the form before a noun, 5 నిమిషాల టైమర్. */
  static String span(String l, long s, boolean of) {
    int k = l.equals("te") ? 1 : l.equals("kn") ? 2 : l.equals("hi") ? 3 : 0; long[] n = {s / 3600, s % 3600 / 60, s >= 600 && s % 60 < 5 ? 0 : s % 60}; if (n[0] > 0) n[2] = 0; StringBuilder b = new StringBuilder(); int last = n[2] > 0 ? 2 : n[1] > 0 ? 1 : 0;
    String[][][] w = {{{"hour", "hours"}, {"minute", "minutes"}, {"second", "seconds"}}, {{"గంట", "గంటలు"}, {"నిమిషం", "నిమిషాలు"}, {"సెకను", "సెకన్లు"}}, {{"ಗಂಟೆ", "ಗಂಟೆ"}, {"ನಿಮಿಷ", "ನಿಮಿಷ"}, {"ಸೆಕೆಂಡ್", "ಸೆಕೆಂಡ್"}}, {{"घंटा", "घंटे"}, {"मिनट", "मिनट"}, {"सेकंड", "सेकंड"}}}; String[][][] g = {null, {{"గంట", "గంటల"}, {"నిమిషం", "నిమిషాల"}, {"సెకను", "సెకన్ల"}}, {{"ಗಂಟೆಯ", "ಗಂಟೆಯ"}, {"ನಿಮಿಷದ", "ನಿಮಿಷದ"}, {"ಸೆಕೆಂಡಿನ", "ಸೆಕೆಂಡಿನ"}}, {{"घंटे", "घंटे"}, {"मिनट", "मिनट"}, {"सेकंड", "सेकंड"}}};
    for (int i = 0; i < 3; i++) if (n[i] > 0) { String[] x = of && g[k] != null && i == last ? g[k][i] : w[k][i]; b.append(b.length() > 0 ? " " : "").append(n[i]).append(' ').append(x[n[i] == 1 ? 0 : 1]); } return b.length() == 0 ? "0" : b.toString();
  }
  private int[] date; // a fixed day: year, month, day
  /** The moment that is meant, counted from now. Without morning or evening it is the next time the clock shows this. */
  Calendar next(Calendar now) {
    Calendar c = (Calendar) now.clone(); c.set(Calendar.MILLISECOND, 0); if (span > 0) { c.add(Calendar.SECOND, span); return c; } c.set(Calendar.SECOND, 0); c.set(Calendar.HOUR_OF_DAY, hour < 0 ? 9 : hour); c.set(Calendar.MINUTE, minute);
    if (date != null) { c.set(date[0], date[1] - 1, date[2]); return c; } if (day > 0) c.add(Calendar.DATE, day); else if (week > 0) { while (c.get(Calendar.DAY_OF_WEEK) != week || !c.after(now)) c.add(Calendar.DATE, 1); } else { if (!sure && hour > 0 && hour < 12 && !c.after(now)) c.add(Calendar.HOUR_OF_DAY, 12); if (!c.after(now)) c.add(Calendar.DATE, 1); } return c;
  }
}
