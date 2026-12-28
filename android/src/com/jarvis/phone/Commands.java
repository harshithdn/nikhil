package com.jarvis.phone;
import java.util.*;
import java.util.regex.*;

/** Turns heard words into one command from a fixed list. Plain Java, so it can be tested on the PC. */
final class Commands {
  static final Pattern RISKY = Pattern.compile("\\b(send|pay|buy|order|purchase|checkout|call|delete|remove|post|publish|share|transfer|submit|confirm|install|uninstall|allow|accept|agree|log ?out|sign ?out|reset|erase)\\b", Pattern.CASE_INSENSITIVE);
  static final Pattern MONEY = Pattern.compile("bank|paytm|phonepe|paisa|passbook|wallet|\\bpay\\b|\\bupi\\b|\\bbhim\\b", Pattern.CASE_INSENSITIVE);

  static String[] parse(String s) {
    String t = " " + s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9' ]", " ") + " ";
    t = t.replaceAll(" (please|can you|could you|on my phone|on the phone) ", " ").replaceAll("\\s+", " ").trim();
    t = t.replaceAll("what's up|what's app|whats app|whats up|what sap", "whatsapp").replace("you tube", "youtube");
    Matcher m;
    if ((m = m("when i say (.+?) (?:then )?((?:open|turn|volume|torch|set|go|play|pause|next|mute|lock|search|scroll).+)", t)) != null) return c("routine", m.group(1).trim(), m.group(2));
    if (t.matches("(what('s| is) the time|what time is it|time)( now)?")) return c("time");
    if (t.matches("(what('s| is) (the|today's) date|what day is it|date)( today)?")) return c("date");
    if (t.matches("(what('s| is) )?(the |my )?battery( level| percentage)?|how much battery.*")) return c("battery");
    if (t.matches("stop|stop (listening|nikhil|now)|goodbye|good bye|go to sleep|that's all")) return c("stop");
    if ((m = m("(?:(?:use|try|i want|select|choose|(?:change|switch) to) )?(?:the )?voice (?:number )?(\\w+)", t)) != null && number(m.group(1)) > 0 && number(m.group(1)) < 9) return c("voice", "" + number(m.group(1)));
    if (t.matches("(?:(?:use|try|i want|give me|(?:change|switch)(?: your voice| the voice)? to|(?:speak|talk) (?:in|with)) )?(?:a |the |your )?(?:soft|softer|gentle|sweet)(?: (?:woman|girl|lady|female)(?:'s)?)? voice|(?:speak|talk) (?:more )?(?:soft|softly|softer|gently)")) return c("voice", "soft");
    if (t.matches("(?:change|switch) (?:your |the )?voice(?: again)?|(?:use |try |give me |i want )?(?:another|a different|a new|the next) voice")) return c("voice", "next");
    if ((m = m("(?:(?:use|try|i want|give me|(?:change|switch)(?: your voice| the voice| it)? to|(?:speak|talk)(?: in| with| like)?) )?(?:a |an |the |your )?(?:(female|(?:woman|women|girl|lady)(?:'s|s)?)|(?:male|(?:man|men|boy)(?:'s|s)?))( voice)?", t)) != null && (m.group(2) != null || t.matches("(?:speak|talk) .*"))) return c("voice", m.group(1) != null ? "woman" : "man");
    if (t.matches("(go )?(to )?(the )?home( screen)?")) return c("home");
    if (t.matches("(go )?back")) return c("back");
    if (t.matches("(show )?(the )?recent(s| apps)")) return c("recents");
    if (t.matches("(show |open )?(the )?notifications?")) return c("notifications");
    if (t.matches("(?:un|an|on|and|en) ?lock(?:ed)?(?: (?:it|(?:my |the |this )?(?:phone|mobile|screen|display|device)))?|(?:turn on|switch on|wake up|light up|wake)(?: my| the| this)? (?:phone|mobile|screen|display)|(?:phone|mobile|screen) unlock|open the lock")) return c("unlock");
    if (t.matches("lock( it| screen| the screen| the phone| my phone)?")) return c("lock");
    if ((m = m("(?:scroll|go|move|swipe)(?: the (?:page|screen))? (up|down|left|right)(?: (?:a )?(?:bit|little|more|again))*", t)) != null) { String d = m.group(1); return c("scroll", !t.startsWith("swipe") ? d : d.equals("up") ? "down" : d.equals("down") ? "up" : d.equals("left") ? "right" : "left"); }
    if ((m = m("(next|previous)(?: (?:reel|short|post|(status|story)))", t)) != null) return c("scroll", m.group(1).equals("next") ? m.group(2) != null ? "right" : "down" : m.group(2) != null ? "left" : "up");
    if ((m = m("(?:turn )?(?:the )?volume (up|down)|turn (up|down) (?:the )?volume", t)) != null) return c("volume", m.group(1) != null ? m.group(1) : m.group(2));
    if ((m = m("(?:set )?(?:the )?volume (?:to |at )?(\\d{1,3})(?: percent)?", t)) != null) return c("volume", m.group(1));
    if (t.matches("(take (a )?)?screen ?shot")) return c("screenshot");
    if ((m = m("(?:ask|as|asked) (?:claude|cloud|clyde|claud) (?:to |about |if |whether )?(.+)", t)) != null) return c("claude", m.group(1));
    if (t.matches("forget everything")) return c("forget");
    if ((m = m("(?:navigate|take me|directions|show (?:me )?the way) to (.+)", t)) != null) return c("navigate", m.group(1));
    if ((m = m("remember (?:that )?(.+)", t)) != null) return c("remember", m.group(1));
    if ((m = m("(?:(?:what|how)('s| is) the )?weather(?: today| now)?(?: (?:in|at) (.+?))?(?: today| now)?|(?:what's|how's) the weather(?: like)?(?: today)?", t)) != null) return c("weather", m.group(2) == null ? "" : m.group(2));
    if ((m = m("(?:set )?(?:an )?alarm (?:for |at )?(\\d{1,2})(?: (\\d{2}))? ?(a ?m|p ?m)", t)) != null) { int h = Integer.parseInt(m.group(1)) % 12 + (m.group(3).startsWith("p") ? 12 : 0); return c("alarm", h + ":" + (m.group(2) == null ? "00" : m.group(2)), ""); }
    if (t.matches("(un)?mute( the)?( volume| sound)?")) return c("volume", t.startsWith("un") ? "up" : "mute");
    String tune = "(?: (?:on|in|from) (?:my )?(?:vi ?tunes?|v ?tunes?|we tunes?|by tunes?|be tunes?|white tunes?))";
    if (t.matches("(?:play|start|resume|continue|put on|turn on|open)(?: (?:some|the|my|a|any|me|last|same))*(?: (?:music|songs?|gaana|gana|gaane|gane))" + tune + "?(?: again| now)?|resume" + tune + "|(?:open|play|start|resume) (?:vi ?tunes?|v tunes?)(?: and (?:play|resume|start)(?: (?:the|my|some))?(?: (?:music|songs?))?)?|(?:gaana|gana|gaane|gane|music|songs?) (?:chalao|chala do|chalu karo|bajao|baja do|lagao|laga do|shuru karo|sunao|suna do|play karo)")) return c("play", "");
    if (t.matches("(?:stop|pause|turn off|switch off|close)(?: (?:the|my|this|playing))*(?: (?:music|songs?|gaana|gana|vi ?tunes?))|(?:gaana|gana|gaane|gane|music|songs?) (?:band karo|band kar do|bandh karo|roko|rok do|stop karo)|stop playing")) return c("media", "pause");
    if ((m = m("(?:play |go to |skip to )?(?:the )?(next|previous) (?:song|music|track|one|gaana|gana)|(skip|agla|pichla)(?: (?:this|the))?(?: (?:song|track|gaana|gana))?(?: (?:chalao|bajao|lagao))?", t)) != null) return c("media", m.group(1) != null ? m.group(1) : m.group(2).equals("pichla") ? "previous" : "next");
    if (!t.matches(".*\\b(youtube|spotify|video|jio|movie|film|first|second|third|fourth|fifth|this|that|these|it|one|top)\\b.*") && !t.contains(" and ")) {
      if ((m = m("(?:play|put on|start) (?:me )?(?:some |the |a |any )?(?:songs?|music) (?:by|of|from|called|named) (.+?)" + tune + "?", t)) != null || (m = m("(?:play|put on|start) (?:me )?(?:some |the |a |any |my )?(.+? (?:songs?|music|gaana|gaane))" + tune + "?", t)) != null || (m = m("(?:play|put on|start) (.+?)" + tune, t)) != null) return c("play", m.group(1));
    }
    Matcher last = m("(?!(?:is|are|was|why|what|when|how|who|which|where|can|could|do|does|did|keep|leave|not|don't)\\b)([\\p{L}\\p{M}\\d' ]{3,30}?) open(?: it| please| now)*", t); if (last != null && last.group(1).split(" ").length < 4) return c("open", last.group(1).replaceFirst("^(please|the|my) ", "")); // "youtube open", the Indian way
    if (t.equals("resume")) return c("media", "play"); if (t.matches("(answer|pick up|attend|receive)( the| this)?( call| phone)|answer it")) return c("answer");
    if ((m = m("(play|pause|next|previous)( the)?( music| song| video| track)?", t)) != null) return c("media", m.group(1));
    if ((m = m("(?:turn |switch )?(on|off)?\\s?(?:the )?(?:torch|flashlight|flash light)\\s?(on|off)?", t)) != null) return c("torch", "off".equals(m.group(1)) || "off".equals(m.group(2)) ? "off" : "on");
    if ((m = m("(?:set )?(?:a )?timer (?:for )?(.+?) minutes?", t)) != null && number(m.group(1)) > 0) return c("timer", "" + number(m.group(1)));
    if ((m = m("(?:search|look up|google)(?: for)? (.+?)( on youtube)?", t)) != null) {
      Matcher y = m("youtube for (.+)", m.group(1));
      return y != null ? c("search", y.group(1), "youtube") : c("search", m.group(1), m.group(2) != null ? "youtube" : "google");
    }
    if ((m = m("call (.+)", t)) != null) return c("call", m.group(1));
    if ((m = m("tell (.+?) on whatsapp (?:that )?(.+)", t)) != null) return c("message", m.group(1), m.group(2));
    if ((m = m("(?:send )?(?:a )?(?:whatsapp )?(?:message|whatsapp)(?: to)? (.+?) (?:saying|that) (.+)", t)) != null) return c("message", m.group(1), m.group(2));
    if ((m = m("(?:send )?(?:a )?(?:whatsapp )?(?:message|whatsapp)(?: to)? (.+?)(?: on whatsapp)?", t)) != null) return c("message", m.group(1), "");
    if ((m = m("(?:tap|press|click)(?: on)? (?!.* (?:and|then) )(.+)", t)) != null) return c("tap", m.group(1));
    if ((m = m("type (.+?)(?: (?:in|into|on) (?:the |this )?(?:(?:search|message|text|chat) ?)?(?:box|bar|field))?", t)) != null) return c("type", m.group(1));
    if ((m = m("(?:open|launch|start) (?:the )?(.+?)(?: app)?", t)) != null && !m.group(1).matches(".*\\b(and|then|on|in|for|my last|new|a)\\b.*")) return c("open", m.group(1));
    return null;
  }

  /** A request made only of known commands, such as "open youtube and volume 40". Null when it needs the brain. */
  static List<String[]> steps(String t) {
    String[] one = parse(t); if (one != null) return Collections.singletonList(one);
    List<String[]> out = new ArrayList<>(); for (String x : t.split(" and then | then | and ")) { String[] c = parse(x); if (c == null) return null;
      if (c[0].equals("search") && !out.isEmpty() && out.get(out.size() - 1)[0].equals("open") && !out.get(out.size() - 1)[1].matches(".*(google|chrome|browser|internet).*")) return null; // means a search inside that app
      out.add(c); } return out;
  }
  /** The song in "play kesariya". Null when it may mean a video, a game or something on the screen. */
  static String song(String t) {
    Matcher m = m("(?:please )?(?:play|put on) (?:me )?(?:the song )?(.+?)(?: (?:for me|now|please))*", t.toLowerCase(Locale.ROOT).trim());
    return m == null || m.group(1).matches(".*\\b(youtube|spotify|video|videos|game|movie|film|trailer|episode|show|news|jio|netflix|hotstar|instagram|reel|reels|status|first|second|third|last|next|previous|this|that|it|one|top|on|in|and|then|with|cricket|chess|ludo)\\b.*") ? null : m.group(1);
  }
  static boolean yes(String s) {
    s = s.toLowerCase(Locale.ROOT).trim();
    return s.matches("(yes|yeah|yep|sure|confirm|go ahead|do it|send it)\\b.*") && !s.matches(".*\\b(no|not|don't|stop|cancel|wait)\\b.*");
  }

  /** The name of a button, from "open the reels tab" or only "reels". */
  static String button(String t) {
    String w = " " + t.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{M}0-9' ]", " ").replaceAll("\\s+", " ").trim() + " ";
    w = w.replaceAll("^ (?:(?:please|can you|could you|now|just|then|go|into|to|open|show|me|tap|press|click|hit|select|choose|the|my|on|in) )+", " ");
    return w.replaceAll("(?: (?:(?:ka|ki|ke) )?(?:button|tab|option|icon|page|section|chat|please|now|kholo|khol do|dikhao|dabao|pe jao|par jao))+ $", " ").trim();
  }
  /** Which of these buttons is meant: its number, or -1 when none or more than one fits. A bare word must fit exactly. */
  static int pick(String t, List<String> names) {
    String b = button(t), w = squash(b); if (w.length() < 3 || b.split(" ").length > 5) return -1; boolean asked = !b.equals(t.toLowerCase(Locale.ROOT).trim()); int top = -1; double score = 0; boolean two = false;
    for (int i = 0; i < names.size(); i++) {
      double s = 0; String[] p = names.get(i).toLowerCase(Locale.ROOT).split("[,\\n|\u2022\u00b7]"); s = like(w, squash(names.get(i)));
      for (int k = 0; k < p.length && k < 3; k++) s = Math.max(s, like(w, squash(p[k])) - k * 0.02);
      if (asked && p.length > 0 && p[0].trim().startsWith(b + " ")) s = Math.max(s, 0.9);
      if (s > score + 0.03) { score = s; top = i; two = false; } else if (s > score - 0.03) { two = true; if (s > score) { score = s; top = i; } }
    }
    return two || score < (asked && w.length() > 4 ? 0.84 : 0.97) ? -1 : top;
  }

  /** Best matching name, or null. Spaces are ignored because the recogniser splits unknown words. */
  static String best(String want, Collection<String> names, double min) {
    String w = squash(want), top = null; double score = 0;
    if (w.isEmpty()) return null;
    for (String n : names) {
      String q = squash(n); double s = like(w, q);
      for (String part : n.toLowerCase(Locale.ROOT).split("[^\\p{L}0-9]+")) if (part.length() > 2) s = Math.max(s, like(w, part) - 0.02);
      if (q.length() > 3 && w.length() > 3 && q.contains(w)) s = Math.max(s, 0.9);
      if (s > score) { score = s; top = n; }
    }
    return score >= min ? top : null;
  }
  static String squash(String s) { return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{M}0-9]", ""); }
  static double like(String a, String b) {
    if (a.isEmpty() || b.isEmpty()) return 0;
    int[] p = new int[b.length() + 1];
    for (int j = 0; j < p.length; j++) p[j] = j;
    for (int i = 1; i <= a.length(); i++) {
      int d = p[0]; p[0] = i;
      for (int j = 1; j <= b.length(); j++) { int o = p[j]; p[j] = Math.min(Math.min(p[j], p[j - 1]) + 1, d + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1)); d = o; }
    }
    return 1 - (double) p[b.length()] / Math.max(a.length(), b.length());
  }
  static int number(String s) {
    if (s.matches("\\d{1,3}")) return Integer.parseInt(s);
    String[] ones = "zero one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen".split(" ");
    String[] tens = "x x twenty thirty forty fifty sixty seventy eighty ninety".split(" ");
    int n = 0;
    for (String w : s.split(" ")) {
      int v = Arrays.asList(ones).indexOf(w), k = Arrays.asList(tens).indexOf(w);
      if (v >= 0) n += v; else if (k > 1) n += k * 10; else if (w.equals("a")) n += 1; else return -1;
    }
    return n;
  }
  private static Matcher m(String re, String t) { Matcher m = Pattern.compile(re).matcher(t); return m.matches() ? m : null; }
  private static String[] c(String... a) { return a; }
}
