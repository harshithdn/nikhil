package com.jarvis.phone;
import java.util.*;
import java.util.regex.*;

/** Turns heard words into one command from a fixed list. Plain Java, so it can be tested on the PC. */
final class Commands {
  static final Pattern RISKY = Pattern.compile("\\b(send|pay|buy|order|purchase|checkout|call|delete|remove|post|publish|share|transfer|submit|confirm|install|uninstall|allow|accept|agree|log ?out|sign ?out|reset|erase)\\b", Pattern.CASE_INSENSITIVE);
  static final Pattern MONEY = Pattern.compile("bank|paytm|phonepe|paisa|passbook|wallet|\\bpay\\b|\\bupi\\b|\\bbhim\\b", Pattern.CASE_INSENSITIVE);

  static String[] parse(String s) { // the same words come several times while you talk
    String key = More.marked ? "#" + s : s; String[] c = DONE.get(key); if (c == null) { c = parse2(s); if (c == null) { String p = plain(s); if (!p.isEmpty() && !p.equals(s)) c = parse1(p); } if (DONE.size() > 400) DONE.clear(); DONE.put(key, c == null ? NONE : c); } return c == NONE || c == null ? null : c.clone();
  }
  private static final String LEAD = "(?i)^(?:(?:ok|okay|hey|hi|just|quickly|please|now|nikhil|so|well|i (?:want|need) you to|can you|could you|would you|will you) )+(?=\\S)", KIND = "(?i)(?<=\\S)(?: (?:nikhil|please|bro|dear))+$", TAIL = "(?i)(?<=\\S)(?: (?:right now|now|quickly|immediately|right away|for me|fast|nikhil|please|bro|dear))+$";
  /** With and without the small words around it. "Open the camera quickly" is no app called camera quickly, but in a message, a note or a reminder every word stays. */
  private static String[] parse2(String s) {
    String t = s.trim(), kind = t.replaceFirst(KIND, ""), tail = t.replaceFirst(TAIL, ""), lead = kind.replaceFirst(LEAD, ""), both = tail.replaceFirst(LEAD, ""); if (kind.equals(t) && tail.equals(t) && lead.equals(t)) return parse1(s);
    for (String x : new String[]{t, kind, tail, lead, both, tail.replaceFirst("(?i)^(?:(?:ok|okay|hey|hi|please|so|well|now|just|nikhil) )+(?=\\S)", "")}) { String[] c = Chat.exact(x); if (c != null) return c; }
    for (String x : new String[]{both, lead, tail, kind}) { String[] c = x.equals(t) ? null : parse1(x); if (c != null && (x.equals(lead) || x.equals(kind) || !c[0].matches("message|type|list|remind|write|translate|routine|fix"))) return c; }
    return parse1(s);
  }
  private static final String AHEAD = "hey|hi|hello|ok|okay|so|well|now|and|um|uh|hmm|oh|yeah|yes|listen(?! to)|nikhil|just|please|kindly|also|then|quickly|actually|maybe|first|immediately|(?:can|could|would|will|did) you|(?:can|could|may) (?:i|we)|you (?:can|could|should|will|have to|need to|must)|i (?:want|need|would like) you to|i'd like you to|i (?:want|need|have|would like|wish) to|i'd like to|i wanna|i(?:'m| am) trying to|i(?:'m| am) looking for|i feel like|let me know|let me|let us|let's|help me to|help me|try to|go ahead and|do you mind|would you mind|is it possible to|do me a favou?r and|i want|i need|i would like|i'd like|give me|get me|bring me|do you know|tell me|show me|for me", BEHIND = "please|outside|for me|to me|right now|now|quickly|fast|immediately|if you can|if possible|if you don't mind|will you|would you|can you|could you|thanks|thank you|bro|buddy|man|dear|yaar|for a while|for some time|nikhil";
  /** The same request without the polite or long way around it: "hey could you play some music for me" is "play some music". Only asked when the words as they are fit nothing. */
  static String plain(String s) {
    String t = s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9' ]", " ").replaceAll("\\s+", " ").trim(), old; if (t.isEmpty()) return "";
    Matcher go = m("(?:(?:hey|ok|okay|so|please|now) )*(?:i (?:want|would like) to|i'd like to|i wanna|let's|let us|(?:can|could) you (?:take|guide|lead) me|(?:take|guide|lead) me) (?:go )?to (?!sleep|bed|work on|the (?:next|previous|last|first|top|bottom|end|home|main)|home ?(?:screen|page)|my (?:messages|photos|settings)|settings)(?:the |my )?(.+?)(?: (?:now|please))?", t); if (go != null && t.contains(" go ")) return "navigate to " + go.group(1);
    if (t.matches("(?:.* )?(?:i want to|i need to|i have to|i would like to|i'd like to|i wanna|let's) go home(?: now)?")) return "take me home";
    do { old = t; t = t.replaceFirst("^(?:" + AHEAD + ") (?=.)", "").replaceFirst("(?<=.) (?:" + BEHIND + ")$", ""); } while (!t.equals(old));
    return t.replaceFirst("^(?:please|pray|clay|plate|played|place|playing|plays|plead) (?=(?:.+ )?(?:songs?|music)$|again$)", "play ").replaceFirst("^(?:listening|listen|hearing|hear) (?:to )?", "play ").replaceFirst("^(?:watching|watch|seeing|see) (?=.*\\b(?:videos?|songs?|trailers?|cartoons?|reels|shorts)\\b)", "play ").replaceFirst("^calling ", "call ").replaceFirst("^opening ", "open ").replaceFirst("^(?:see|view|look at|check out|check) (?:the |my )?(?=(?:weather|news|score|time|date|battery|storage)\\b)", "").replaceFirst("^(?:see|view|look at|check out|check) (?=(?:my |the )?(?:photos?|pictures?|gallery|messages?|notifications?|mails?|emails?|calendar|alarms?|reminders?|contacts|files|downloads|videos)$)", "open ").replaceFirst("^(?:wake|get) up (?=(?:at|by|around|early|tomorrow|in) )", "wake me up ").replaceFirst("^(?:what|how) the weather (?:is|will be|looks)(?: like)?", "what is the weather").replaceFirst("^(who|what|where) (?!is |are |was |were |the time|the date)(.+) (is|are|was|were)$", "$1 $3 $2");
  }
  private static final Map<String, String[]> DONE = new java.util.concurrent.ConcurrentHashMap<>(); private static final String[] NONE = {};
  /** What the recognisers often make of these words. */
  private static String heard(String s) {
    String t = s.trim().replaceFirst("(?i)^(?:re ?v[iea]+n[de]?|re ?wine|riv[ie]n[de]?|ravine|rebind|re wind|rewined|remind) (?=(?:by )?\\d+ (?:sec|min))", "rewind ").replaceFirst("(?i)^(?:please|flip|clip|slip|flick|fleet|flipped) (?=(?:the )?camera$)", "flip ").replaceFirst("(?i)^(?:the wide|the vide|devide|divided?|the white) (?=\\d)", "divide ").replaceFirst("(?i)^divide (\\d+) ?/ ?(\\d+)$", "divide $1 by $2");
    t = t.replaceFirst("(?i)^(?:back|bag) (?:loop|loot|lo|look|low|blue|window|value|valley|well|will|vellu|velu|vellandi|velli)$", "go back").replaceFirst("(?i)^(?:which|quiz|quick|quite|queen|click) (?=(?:instagram|youtube|whatsapp|facebook|chrome|telegram|snapchat|maps|gallery|vitune)$)", "quit ").replaceFirst("(?i)^(wi[- ]?fi|bluetooth|hotspot|location|mobile data|data) on l[ou]\\w*(?: \\w+)?$", "is the $1 on").replaceFirst("(?i)^(?:some|sum|sound|sand|sounds|volume) (?:full|fool|pull) (?:model|mode|maadu|madu|modi|maru|karo|body|cheyyi|chey|pettu)$", "volume full").replaceFirst("(?i)^(whats ?app|what'?s up|instagram|facebook|settings|camera|gallery|chrome|calculator|maps|play store|spotify|snapchat|telegram|flipkart|amazon|clock|calendar|contacts) (?:kholo|khol|kholna|khole|khol do|telugu|teruvu|theruvu|teruv|tereyiri|teri|tere|tegi|tege|tegeyiri|chalu karo|open karo|open cheyyi|open madu)$", "open $1").replaceFirst("(?i)^(?:strong|stroll|squirrel|school|scrawl|crawl|skull|scold|scroll|scrolled) (?=(?:down|up)\\b)", "scroll ").replaceFirst("(?i)^(?:go to|go into|take me to|switch to|get into|launch|bring up|pull up) (?:the )?(youtube|whatsapp|instagram|facebook|chrome|spotify|vitune|snapchat|telegram|flipkart|amazon|gallery|photos|camera|calculator|clock|calendar|contacts|play store|gmail)(?: app)?$", "open $1").replaceFirst("(?i)^(?:what'?s |what is |tell me |check )?(?:the )?(?:temperature|temp) (?:in|at|of|for) (?=\\S)", "weather in ").replaceFirst("(?i)^how (?:hot|cold|warm|humid|sunny|windy) (?:is it|is the weather|will it be) (?:in|at) (?=\\S)", "weather in ").replaceFirst("(?i)^(?:the )?(dollar|euro|pound|dirham|dinar|riyal|yen)s? (?:to|in|into) (?:indian )?rupees?(?: rate| today)*$", "1 $1 in rupees").replaceFirst("(?i)^(\\w+) (?:moosa\\w*|mosaic|moose\\w*|musey\\w*|moosi\\w*)$", "close $1").replaceFirst("(?i)^(?:all )?notifications? (?:they|the|this|they're) sa\\w*$", "clear all notifications").replaceFirst("(?i)^screen ?shot (?:again|game|gate|take|gay|tege|tegi|teesuko|thiyyi|lo|le|karo|teyyi|teey)$", "take a screenshot");
    if (t.matches("(?i)(?:please|pray|place|clay|some|any|old|new|latest)\\b.*") && t.matches("(?i)(?:please |pray |place |clay )?(?:(?:some|any|old|new|latest|good|nice|romantic|sad|happy|love|melody|hindi|telugu|kannada|tamil|english|devotional|folk) )+(?:songs?|music)")) t = "play " + t.replaceFirst("(?i)^(?:please|pray|place|clay) ", ""); return t;
  }
  private static String[] parse1(String s) {
    s = heard(s); Matcher set = m("(?:open |go to |show |show me )?(?:the |my )?(wi[ -]?fi|bluetooth|blue tooth|display|screen|sound|battery|location|hotspot|storage|security|language|keyboard|(?:mobile )?data|network|date|time) settings?(?: open| page| kholo| open karo| open madu| open cheyyi| open chey| khol do)?", s.toLowerCase(Locale.ROOT).trim());
    if (set != null) { String x = set.group(1).replaceAll("[ -]", ""); return c("settings", x.equals("screen") ? "display" : x.equals("time") ? "date" : x.equals("network") || x.equals("mobiledata") ? "data" : x); }
    if (is(s.toLowerCase(Locale.ROOT).trim(), "(?:please )?(?:connect|pair|reconnect)(?: to)? (?:my|the|with my) (?!wi ?fi|internet|network|hotspot|phone|laptop|computer|tv)\\w+(?: \\w+)?")) return c("settings", "bluetooth");
    String[] talk = Chat.exact(s); if (talk != null) return talk;
    String t = " " + s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9' ]", " ") + " ";
    t = t.replaceAll("\\s+", " ").trim().replaceFirst("^(?:(?:please|kindly|can you|could you|will you|would you|you will|you can|i want you to|i would like you to|i'd like you to) )+", "").replaceFirst("(?: (?:please|on my phone|on the phone))+$", ""); // only around the request: "tell mom can you call me" keeps its words
    t = t.replaceAll("what's up|what's app|whats app|whats up|what sap", "whatsapp").replace("you tube", "youtube");
    Matcher m;
    if ((m = m("when i say (.+?) (?:then )?((?:open|turn|volume|torch|set|go|play|pause|next|mute|lock|search|scroll).+)", t)) != null) return c("routine", m.group(1).trim(), m.group(2));
    if (is(t, "(?:what(?:'s| is) the time|what time (?:is it|it is|it's|is)|what the time is|the time|the current time|current time|time)(?: is it)?(?: right)?(?: now)?")) return c("time"); if (is(t, "(?:please|pray|place|clay) (?:(?:some|a|the|any|old|new|my|latest|good|nice|romantic|sad|happy|love|melody|hindi|telugu|kannada|tamil|english|devotional|folk|film|movie) )+(?:songs?|music)|please again")) return parse1(t.replaceFirst("^\\w+", "play"));
    if (is(t, "(?:what(?:'s| is) (?:the|today's) date|what day (?:is it|it is)|what the date is|what date (?:is it|it is)|the date|today's date|date)(?: today)?")) return c("date");
    if (is(t, "(what('s| is) )?(the |my )?battery( level| percentage)?|how much battery.*")) return c("battery");
    if (is(t, "stop|stop (listening|nikhil|now)|goodbye|good bye|go to sleep|that's all")) return c("stop");
    if ((m = m("(?:(?:use|try|i want|select|choose|(?:change|switch) to) )?(?:the )?voice (?:number )?(\\w+)", t)) != null && number(m.group(1)) > 0 && number(m.group(1)) < 9) return c("voice", "" + number(m.group(1)));
    if (is(t, "(?:(?:use|try|i want|give me|(?:change|switch)(?: your voice| the voice)? to|(?:speak|talk) (?:in|with)) )?(?:a |the |your )?(?:soft|softer|gentle|sweet)(?: (?:woman|girl|lady|female)(?:'s)?)? voice|(?:speak|talk) (?:more )?(?:soft|softly|softer|gently)")) return c("voice", "soft");
    if (is(t, "(?:change|switch) (?:your |the )?voice(?: again)?|(?:use |try |give me |i want )?(?:another|a different|a new|the next) voice")) return c("voice", "next");
    if ((m = m("(?:(?:use|try|i want|give me|(?:change|switch)(?: your voice| the voice| it)? to|(?:speak|talk)(?: in| with| like)?) )?(?:a |an |the |your )?(?:(female|(?:woman|women|girl|lady)(?:'s|s)?)|(?:male|(?:man|men|boy)(?:'s|s)?))( voice)?", t)) != null && (m.group(2) != null || is(t, "(?:speak|talk) .*"))) return c("voice", m.group(1) != null ? "woman" : "man");
    if (is(t, "(?:(?:go|come|take me|get)(?: back)? (?:to )?)?(?:the |my )?home(?: ?(?:screen|page))|(?:go |go back |come )?(?:to )?(?:the )?home|go to (?:the )?main screen|minimi[sz]e(?: (?:it|this|the app))?")) return c("home");
    if (is(t, "(?:go |come |take me )?back(?: (?:one|a) (?:step|page|screen))?|go to the (?:previous|last) (?:screen|page)")) return c("back");
    String[] k = clock(t); if (k != null) return k; k = Chat.english(t); if (k != null) return k; k = More.english(s, t); if (k != null) return k; k = things(t); if (k != null) return k;
    if (is(t, "(show )?(the )?recent(s| apps)")) return c("recents");
    if (is(t, "(show |open )?(me )?(the |my )?notifications?")) return c("notifications");
    if (is(t, "(?:un|an|on|and|en) ?lock(?:ed)?(?: (?:it|(?:my |the |this )?(?:phone|mobile|screen|display|device)))?|(?:turn on|switch on|wake up|light up|wake)(?: my| the| this)? (?:phone|mobile|screen|display)|(?:phone|mobile|screen) unlock|open the lock")) return c("unlock");
    if (is(t, "lock( it| screen| (the|my) (screen|phone|device|mobile|mobile phone))?( now| please)?")) return c("lock");
    if ((m = m("(?:scroll|go|move|swipe)(?: the (?:page|screen))? (up|down|left|right)(?: (?:a )?(?:bit|little|more|again))*", t)) != null) { String d = m.group(1); return c("scroll", !t.startsWith("swipe") ? d : d.equals("up") ? "down" : d.equals("down") ? "up" : d.equals("left") ? "right" : "left"); }
    if ((m = m("(next|previous)(?: (?:reel|short|post|(status|story)))", t)) != null) return c("scroll", m.group(1).equals("next") ? m.group(2) != null ? "right" : "down" : m.group(2) != null ? "left" : "up");
    String few = "(?: (?:a )?(?:little|bit|lot|more|again|bit more|little more|little bit|please))*", vol = "(?:the |my |your )?(?:volume|sound|music|audio)";
    if ((m = m("(?:turn |put |make )?" + vol + " (up|down|louder|lower|quieter|higher|softer)" + few + "|turn (up|down) " + vol + few + "|turn it (up|down)" + few, t)) != null) { String d = m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : m.group(3); return c("volume", is(d, "up|louder|higher") ? "up" : "down"); }
    if ((m = m("(?:(increase|raise|boost)|decrease|reduce|lower) " + vol + few, t)) != null) return c("volume", m.group(1) != null ? "up" : "down"); if ((m = m("(?:make it |a (?:little|bit) |speak |talk )?(?:(louder|more loud)|quieter|lower|softer|less loud)" + few, t)) != null) return c("volume", m.group(1) != null ? "up" : "down");
    if (is(t, "(?:full|max|maximum|highest) " + vol + "|" + vol + " (?:full|max|maximum)|(?:set |turn |put )" + vol + " (?:to |on |at )?(?:full|max|maximum)")) return c("volume", "100"); if (is(t, "(?:minimum|lowest|low|min) " + vol + "|" + vol + " (?:minimum|low)")) return c("volume", "15");
    if ((m = m("(?:set |put |turn |increase |decrease |raise |lower |reduce |make )?" + vol + " (?:up to |down to |to |at )?(\\d{1,3})(?: percent)?", t)) != null) return c("volume", m.group(1));
    if (is(t, "(take (a )?)?screen ?shot")) return c("screenshot");
    if ((m = m("(?:ask|as|asked) (?:claude|cloud|clyde|claud) (?:to |about |if |whether )?(.+)", t)) != null) return c("claude", m.group(1));
    if (is(t, "forget everything")) return c("forget");
    if ((m = m("(?:navigate|take me|directions|show (?:me )?the way) to (.+)", t)) != null) return c("navigate", m.group(1));
    if ((m = m("remember (?:that )?(.+)", t)) != null) return c("remember", m.group(1));
    if ((m = m("(?:(?:what|how)('s| is) the )?weather(?: today| now)?(?: (?:in|at) (.+?))?(?: today| now)?|(?:what's|how's|what is|how is) the weather(?: like)?(?: today| now)?", t)) != null) return c("weather", m.group(2) == null ? "" : m.group(2));
    if (is(t, "(un)?mute( the)?( volume| sound)?")) return c("volume", t.startsWith("un") ? "up" : "mute");
    String tune = "(?: (?:on|in|from) (?:my )?(?:vi ?tunes?|v ?tunes?|we tunes?|by tunes?|be tunes?|white tunes?))";
    if (is(t, "(?:play|start|resume|continue|put on|turn on|open)(?: (?:some|the|my|a|any|me|last|same))*(?: (?:music|songs?|gaana|gana|gaane|gane))" + tune + "?(?: again| now)?|(?:some|any|a|one)(?: more| good| nice| other)* (?:music|songs?|gaana|gana)|resume" + tune + "|(?:open|play|start|resume) (?:vi ?tunes?|v tunes?)(?: and (?:play|resume|start)(?: (?:the|my|some))?(?: (?:music|songs?))?)?|(?:gaana|gana|gaane|gane|music|songs?) (?:chalao|chala do|chalu karo|bajao|baja do|lagao|laga do|shuru karo|sunao|suna do|play karo)")) return c("play", "");
    if (is(t, "(?:stop|pause|turn off|switch off|close)(?: (?:the|my|this|playing))*(?: (?:music|songs?|gaana|gana|vi ?tunes?))|(?:gaana|gana|gaane|gane|music|songs?) (?:band karo|band kar do|bandh karo|roko|rok do|stop karo)|stop playing")) return c("media", "pause");
    if ((m = m("(?:play |go to |skip to )?(?:the )?(next|previous) (?:song|music|track|one|video|gaana|gana)|(skip|agla|pichla)(?: (?:this|the))?(?: (?:song|track|gaana|gana))?(?: (?:chalao|bajao|lagao))?", t)) != null) return c("media", m.group(1) != null ? m.group(1) : m.group(2).equals("pichla") ? "previous" : "next");
    if (!is(t, ".*\\b(youtube|spotify|video|jio|movie|film|first|second|third|fourth|fifth|this|that|these|it|one|top)\\b.*") && !t.contains(" and ")) {
      if ((m = m("(?:play|put on|start) (?:me )?(?:some |the |a |any )?(?:songs?|music) (?:by|of|from|called|named) (.+?)" + tune + "?", t)) != null || (m = m("(?:play|put on|start) (?:me )?(?:some |the |a |any |my )?(.+? (?:songs?|music|gaana|gaane))" + tune + "?", t)) != null || (m = m("(?:play|put on|start) (.+?)" + tune, t)) != null) return c("play", m.group(1));
    }
    Matcher last = m("(?!(?:is|are|was|why|what|when|how|who|which|where|can|could|do|does|did|keep|leave|not|don't)\\b)([\\p{L}\\p{M}\\d' ]{3,30}?) open(?: it| please| now| chah\\w*| chaiye| karo| kar| do| che\\w*| ma+d\\w*)*", t); if (last != null && last.group(1).split(" ").length < 4) return c("open", last.group(1).replaceFirst("^(please|the|my) ", "")); // "youtube open", the Indian way
    if (t.equals("resume")) return c("media", "play"); if (is(t, "(answer|pick up|attend|receive)( the| this)?( call| phone)|answer it")) return c("answer");
    if ((m = m("(play|pause|next|previous)(?:(?: the)?(?: music| song| video| track))?", t)) != null) return c("media", m.group(1));
    if ((m = m("(?:turn |switch )?(on|off)?\\s?(?:the )?(?:torch|flashlight|flash light)\\s?(on|off)?", t)) != null) return c("torch", "off".equals(m.group(1)) || "off".equals(m.group(2)) ? "off" : "on");
    if ((m = m("(?:open |go to |show |show me )?(?:the |my )?(wi ?fi|bluetooth|blue tooth|display|screen|sound|volume|battery|location|hotspot|storage|security|language|keyboard|accessibility|(?:mobile )?data|network|apps?|date|time)(?: and \\w+)? settings?(?: open| page| kholo| open karo| open madu| open cheyyi| open chey)?", t)) != null) { String x = m.group(1).replace(" ", ""); return c("settings", x.equals("screen") ? "display" : x.equals("volume") ? "sound" : x.startsWith("app") ? "apps" : x.equals("time") ? "date" : x.equals("network") || x.equals("mobiledata") ? "data" : x); }
    if (is(t, "(?:search|look up|find)(?: for)?(?: in)? (?:my |the )?(?:photos?|gallery|contacts?|messages?|chats?|files?|mails?|emails?|notes|settings|phone)\\b.*")) return null; // not on the web
    if ((m = m("(?:search|look up|google)(?: for)? (.+?)( on youtube)?", t)) != null) {
      Matcher y = m("youtube for (.+)", m.group(1));
      return y != null ? c("search", y.group(1), "youtube") : c("search", m.group(1), m.group(2) != null ? "youtube" : "google");
    }
    if (is(t, "(?:call|message|whatsapp)(?: to)? (?:" + NOBODY + "|me(?: .*)?)")) return null;
    if (t.startsWith("call ")) t = t.replaceFirst("(?: (?:for me|to me|right now|now|quickly|immediately|fast|once))+$", ""); if ((m = m("call (.+?)( on (?:the )?(?:loud ?)?speaker)?", t)) != null) return m.group(2) != null ? c("call", m.group(1), "speaker") : c("call", m.group(1));
    if ((m = m("tell (.+?) on whatsapp (?:that )?(.+)", t)) != null) return c("message", m.group(1), m.group(2));
    if ((m = m("(?:send )?(?:a )?(?:whatsapp )?(?:message|whatsapp)(?: to)? (.+?) (?:saying|that) (.+)", t)) != null) return c("message", m.group(1), m.group(2)); if ((m = m("send (?!a |an |the |this |that |it |my |me )(.+?) (?:a |an )?(?:whatsapp )?(?:message|text|msg)(?: (?:saying|that|to say|and say))? (.+)", t)) != null) return c("message", m.group(1), m.group(2)); if ((m = m("tell (?!me |us |him |her |them |it |everyone |everybody |the |a |an |my friends |claude )((?:my )?\\w+)(?: (?:that|to))? ((?:i|i'm|i'll|i've|we|we're|we'll|he|she|they|not|don't|to|there|dinner|lunch|happy|good|thank) ?.*)", t)) != null) return c("message", m.group(1), m.group(2));
    if ((m = m("(?:send )?(?:a )?(?:whatsapp )?(?:message|whatsapp)(?: to)? (.+?)(?: on whatsapp)?", t)) != null) return c("message", m.group(1), "");
    if ((m = m("(?:tap|press|click)(?: on)? (?!.* (?:and|then) )(.+)", t)) != null) return c("tap", m.group(1));
    if ((m = m("type (.+?)(?: (?:in|into|on) (?:the |this )?(?:(?:search|message|text|chat) ?)?(?:box|bar|field))?", t)) != null) return c("type", m.group(1));
    if ((m = m("(?:open|launch|start) (?:the )?(.+?)(?: app)?", t)) != null && !m.group(1).matches(".*\\b(and|then|on|in|for|my last|new|a)\\b.*|chah\\w*|chaiye|karo|kar|kar do|chey\\w*|ma+d[aiu]\\w*")) return c("open", m.group(1));
    k = Chat.near(t); return k != null ? k : More.about(t);
  }

  /** Alarms, timers and reminders, with the time said in any way. What is missing stays empty, and Nikhil asks for it. */
  private static String[] clock(String t) {
    boolean alarm = is(t, "(?:.* )?alarms?(?: .*)?|(?:.* )?wake (?:me|us)(?: up)?(?: .*)?"), timer = is(t, "(?:.* )?timers?(?: .*)?"), remind = is(t, "(?:.* )?remind(?:er|ers| me| us)(?: .*)?"); if (!alarm && !timer && !remind || is(t, "(?:what|why|how do|how to|who|open|play|search|google|does|did|is|are|can|have)\\b.*") && !is(t, "(?:what|when|how|do i|is there|are there).*(?:my|next|left|have|any).*")) return null; String all = "(?: (?:the|my|all|of|that|this|every|any))*";
    if (is(t, "(?:cancel|stop|delete|remove|clear|turn off|switch off|end)" + all + " timers?|timer (?:off|stop|cancel)")) return c("countdown", "cancel", ""); if (is(t, "(?:how (?:much|long)|what).*timer.*|(?:check|show)" + all + " timers?")) return c("countdown", "left", "");
    if (is(t, "(?:cancel|delete|remove|clear)" + all + " reminders?")) return c("remind", "cancel", ""); if (is(t, "(?:what|show|read|list|check|tell me|do i have).*reminders?.*")) return c("remind", "list", "");
    if (is(t, "(?:turn off|switch off|cancel|delete|remove|stop|clear|disable)" + all + "(?: [\\w:. ]+)? alarms?(?: .*)?")) { When x = When.find(t); return c("alarm", "cancel", x == null || x.hour < 0 ? "" : x.hour % 12 + ":" + (x.minute < 10 ? "0" : "") + x.minute); } if (is(t, "(?:show|see|check|list|open)(?: me)?" + all + " alarms?.*|alarms?")) return c("alarm", "show", ""); if (is(t, "(?:when|what).*alarm.*")) return c("alarm", "next", "");
    When w = When.find(t); if (timer) { if (w != null && w.span == 0) return null; Matcher n = m("(?:.* )?timer for (.+)", w == null ? t : w.rest); if (w == null && is(t, ".*\\d.*|.* (?:for|of) .*")) return null; return c("countdown", w == null ? "" : "" + w.span, n == null ? "" : n.group(1)); }
    String rest = (w == null ? t : w.rest).replaceAll("\\s+", " ").trim();
    if (remind) { String x = rest.replaceFirst("^(?:please )?(?:can you |could you |also )?(?:(?:set|make|create|add|put|give me)(?: (?:a|an|the|me|one))* remind(?:er|ers)|remind (?:me|us)|reminder)(?: (?:to|that|about|for|of|i have to|i need to|i should|saying))*", "").replaceFirst("(?: (?:at|on|in|to|for|and))+$", "").trim(); return c("remind", x, w == null ? "" : w.toString()); }
    String label = rest.replaceFirst("^.*?(?:alarms?|wake (?:me|us)(?: up)?)\\b", "").replaceAll("^(?: (?:to|for|at|on|up|called|named|and|by|so))+", "").trim(); if (w == null && !is(t, "(?:please )?(?:set|make|create|add|put|keep|i (?:want|need))(?: (?:a|an|the|me|new|one))* alarm|wake me(?: up)?")) return null; if (is(label, "(?:pett?u|pettandi|idu|idi|laga(?: ?o| do)?|chey+i?|chai|set karo|karo|madu|maadu|haku|kelsu)")) label = ""; if (is(label, "\\d+")) return c("alarm", "", ""); return c("alarm", w == null ? "" : w.toString(), label); // "30 in the morning" is no time: ask
  }
  /** Brightness, lists, notes, sums, news, scores and other everyday things. */
  private static String[] things(String t) {
    Matcher m; String few = "(?: (?:a )?(?:little|bit|lot|more|again|bit more|little more))*", light = "(?:the |my )?(?:screen |display )?brightness(?: of (?:the |my )?(?:screen|display|phone))?";
    if ((m = m("(?:(increase|raise|boost)|decrease|reduce|lower) " + light + few + "|" + light + " (up|down)" + few + "|turn (up|down) " + light + few, t)) != null) return c("bright", m.group(1) != null || "up".equals(m.group(2)) || "up".equals(m.group(3)) ? "up" : "down"); if ((m = m("(?:make )?(?:the |my )?(?:screen|display|phone) (brighter|dimmer|darker)" + few + "|(?:make it )?(brighter|dimmer|darker)" + few, t)) != null) return c("bright", (m.group(1) + m.group(2)).contains("bright") ? "up" : "down");
    if ((m = m("(?:set |put |increase |decrease |reduce |raise )?" + light + " (?:to |at )?(\\d{1,3})(?: percent)?", t)) != null) return c("bright", m.group(1)); if ((m = m("(?:(full|max|maximum)|(?:minimum|lowest|low)) " + light + "|" + light + " (?:(full|max|maximum)|(?:minimum|lowest|low))", t)) != null) return c("bright", m.group(1) != null || m.group(2) != null ? "100" : "5");
    String on = "(?:(?:turn|switch|put) (on|off) (?:the |my )?(NAME)|(?:turn |switch |put )?(?:the |my )?(NAME) (on|off)|(enable|disable|activate|deactivate|start|stop|connect|disconnect) (?:the |my )?(NAME))", name = "wi ?fi|wife i|bluetooth|blue tooth|mobile data|data|internet|hotspot|hot spot|(?:air|aero)plane mode|flight mode|do not disturb|dnd|silent mode|vibration(?: mode)?|vibrate(?: mode)?|auto ?rotate|rotation|location|gps|battery saver|power saving(?: mode)?|low power mode|dark mode|night mode|eye protection|nfc";
    if ((m = m(on.replace("NAME", name), t)) != null) { boolean off = "off".equals(m.group(1)) || "off".equals(m.group(4)) || m.group(5) != null && m.group(5).matches("disable|deactivate|stop|disconnect"); return c("switch", tile(m.group(2) != null ? m.group(2) : m.group(3) != null ? m.group(3) : m.group(6)), off ? "off" : "on"); }
    if ((m = m("(?:put |set |keep |make )?(?:the |my )?(?:phone|mobile|it)? ?(?:on |to |in )?(silent|vibrate|vibration|ring|ringing|normal|general)(?: mode)?", t)) != null && !is(t, "ring|normal|general|it .*")) return c("ringer", m.group(1).startsWith("vib") ? "vibrate" : m.group(1).equals("silent") ? "silent" : "normal");
    if (is(t, "(?:very )?good (?:morning|afternoon|evening)|(?:give me |tell me |start )?(?:my |the )?(?:morning|daily|day) (?:brief(?:ing)?|summary|update)|(?:what's|what is|how is|how does) my day(?: (?:like|look|looking|look like|looking like))?|brief me")) return c("brief");
    if ((m = m("(?:add|put|write|include) (.+?) (?:to|in|on|into) (?:the |my |a )?(shopping|grocery|groceries|to ?do|todo)? ?list", t)) != null) return c("list", "add", m.group(1), m.group(2) == null || m.group(2).matches("shopping|grocer.*") ? "shopping" : "to do"); if ((m = m("(?:remove|delete|take|cross|strike) (.+?) (?:from|off) (?:the |my )?(shopping|grocery|groceries|to ?do|todo)? ?list", t)) != null) return c("list", "remove", m.group(1), m.group(2) == null || m.group(2).matches("shopping|grocer.*") ? "shopping" : "to do");
    if ((m = m("(?:(?:what's|what is|what do i have|read|show|open|tell me|check|see)(?: me)?(?: what's| what is)?(?: on| in)? )?(?:the |my )(shopping|grocery|groceries|to ?do|todo) ?list", t)) != null) return c("list", "read", "", m.group(1).matches("shopping|grocer.*") ? "shopping" : "to do"); if ((m = m("(?:clear|empty|delete|erase) (?:the |my |all )*(shopping|grocery|to ?do|todo) ?list", t)) != null) return c("list", "clear", "", m.group(1).matches("shopping|grocer.*") ? "shopping" : "to do");
    if ((m = m("(?:take|make|write|save|add|note)(?: down)?(?: a| this| the)? note(?: that| to| saying| about)? (.+)|note (?:down |that |this )+(.+)|write (?:this )?down(?: that)? (.+)", t)) != null) return c("list", "add", m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : m.group(3), "notes"); if (is(t, "(?:read|show|open|what are|see|check)(?: me)? (?:all )?my notes")) return c("list", "read", "", "notes");
    if (is(t, "(?:what's|what is|tell me|read|show me|give me|any)(?: me)?(?: the| today's| latest| some| new)* news(?: today| headlines)?|(?:the |today's |latest )*(?:news|headlines)(?: today| please)?")) return c("news", ""); if ((m = m("(?:can i (?:hear|listen to)|let me (?:hear|listen to)|(?:i want to )?(?:hear|listen to)|play|what are) (?:(?:the|today's|latest|some|all) )*(?:news|headlines)(?: today| now| please)?", t)) != null) return c("news", ""); if ((m = m("(?:what's|what is|tell me|read|give me|show me|any)(?: me)?(?: the| latest| some)* news (?:about|on|from|in|of) (.+)|(?:(?:what's|what is|tell me|read|give me|show me|can i (?:hear|listen to)) (?:me )?)?(?:(?:the|latest|today's|some) )*(.+) news", t)) != null && !is(t, "(?:open|play|search|watch|turn|put|is|that|this|bad|good|can|could|i|my|your|his|her|do|does|did|who|why|when|where|how|which) .*")) return c("news", m.group(1) != null ? m.group(1) : m.group(2));
    if (is(t, "(?:what's|what is|tell me|show me|show|give me|check)?(?: the)? ?(?:(?:live )?(?:cricket|match|ipl|india) )+scores?(?: now| today| please)?|(?:what's|what is) the score(?: now)?|cricket|live scores?")) return c("score", "");
    if (is(t, "(?:where are you|where is my phone|where's my phone|find my phone|find phone|ring my phone|ring the phone|i (?:can't|cannot) find (?:my |the )?phone|i lost my phone)")) return c("ring");
    if (is(t, "(?:how much )?(?:free |phone )?(?:storage|space|memory)(?: is)?(?: left| free| available| do i have)?(?: on my phone| in my phone)?")) return c("storage"); if (is(t, "(?:what|which) (?:song|music) (?:is )?(?:this|it|playing)(?: is| playing)?(?: now)?|(?:what's|what is|tell me)(?: the| this)? (?:song|music)(?: is)?(?: this| playing| it)?(?: now| playing)?(?: called)?|(?:what's|what is) playing(?: now)?|name of (?:this|the) song")) return c("playing"); if (is(t, "(?:i )?like (?:this|the|that) (?:song|music|track)|(?:add )?(?:this|the) song to (?:my )?(?:favou?rites|liked songs)")) return c("like"); if (is(t, "(?:repeat|loop) (?:this|the)?(?: ?same)? ?(?:song|music|track)|(?:repeat|loop)(?: mode)? on|play (?:this|the same)(?: song)? again(?: and again)?")) return c("loop");
    if (is(t, "(?:read|check|show|tell me|what are|any|do i have)(?: me| out| any)*(?: my| the| new| latest| unread| all)* (?:notifications?|messages?|whats ?app(?: messages?)?|texts?|sms)(?: from today)?(?: please)?") && !is(t, "show.*notifications?")) return c("read", t.contains("whatsapp") || t.contains("whats app") ? "whatsapp" : is(t, ".*(?:sms|texts?)\\b.*") ? "sms" : t.contains("message") ? "messages" : ""); if (is(t, "who (?:messaged|texted|called|called me|messaged me|texted me)(?: me)?|any missed calls?|(?:do i have )?(?:any )?missed calls?|show (?:my )?missed calls?")) return c("read", t.contains("call") ? "calls" : "messages");
    if ((m = m("(?:reply|answer|respond)(?: back)?(?: to (.+?))?(?: (?:saying|that|with) (.+))?", t)) != null && !is(t, "answer(?: (?:it|the call|the phone|this|call|phone))?|respond|reply .*(?:it|this)") && (t.startsWith("reply") || m.group(2) != null)) return c("reply", m.group(1) == null ? "" : m.group(1), m.group(2) == null ? "" : m.group(2)); if (is(t, "(?:reject|decline|cut|hang up|disconnect|end|ignore)(?: the| this| my)?(?: call| phone)?|hang up") && !t.equals("end") && !t.equals("cut") && !t.equals("ignore")) return c("reject");
    if ((m = m("(?:take|click|capture|shoot)(?: me)?(?: a| my| the| one)?(?: (selfie|photo|picture|pic|snap|image|photograph))(?: (?:of me|of myself|with (?:the )?(front|back) camera))?", t)) != null) return c("photo", "selfie".equals(m.group(1)) || "front".equals(m.group(2)) || t.contains("of me") || t.contains("of myself") ? "front" : "back"); if (is(t, "(?:record|take|shoot|make)(?: a)? video|start (?:video )?recording(?: a)?(?: video)?")) return c("photo", "video");
    String sum = Sum.of(t); if (sum != null) return c("sum", sum); if ((m = m("(?:what does |what's the meaning of |what is the meaning of |meaning of |define |the meaning of )(.+?)(?: means?)?", t)) != null && m.group(1).split(" ").length < 3 && !m.group(1).matches("this|that|it|life")) return c("meaning", m.group(1));
    if (is(t, "(?:tell me |say |crack )?(?:a |another |one more )?(?:funny )?joke(?: please)?|make me laugh")) return null; if (is(t, "restart|repeat that|say (?:that|it) again|what did you say|repeat(?: it)?|come again|pardon")) return c("again"); return null;
  }
  private static String tile(String n) { return is(n, "wi ?fi|wife i") ? "wifi" : is(n, "blue ?tooth") ? "bluetooth" : is(n, "mobile data|data|internet") ? "data" : is(n, "hot ?spot") ? "hotspot" : is(n, "(?:air|aero)plane mode|flight mode") ? "airplane" : is(n, "do not disturb|dnd") ? "dnd" : n.startsWith("silent") ? "silent" : n.startsWith("vib") ? "vibrate" : is(n, "auto ?rotate|rotation") ? "rotation" : is(n, "location|gps") ? "location" : is(n, "battery saver|power.*|low power mode") ? "saver" : is(n, "dark mode|night mode") ? "dark" : n.equals("eye protection") ? "eye" : n; }

  /** A request made only of known commands, such as "open youtube and volume 40". Null when it needs the brain. */
  static List<String[]> steps(String t) {
    String[] one = parse(t); if (one != null) return Collections.singletonList(one);
    List<String[]> out = new ArrayList<>(); for (String x : t.split(" and then | then | and ")) { String[] c = parse(x); if (c == null) return null;
      if (c[0].equals("search") && !out.isEmpty() && out.get(out.size() - 1)[0].equals("open") && !out.get(out.size() - 1)[1].matches(".*(google|chrome|browser|internet).*")) return null; // means a search inside that app
      out.add(c); } return out;
  }
  /** The song in "play kesariya". Null when it may mean a video, a game or something on the screen. */
  static String song(String t) {
    Matcher m = m("(?:please )?(?:play|put on) (?:me )?(?:(?:the |a |some )?songs? )?(.+?)(?: (?:for me|now|please))*", t.toLowerCase(Locale.ROOT).trim());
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
  /** No name of a person: "whatsapp the" is something misheard. */
  private static final String NOBODY = "(?:the|a|an|my|your|day|days|today|tomorrow|tonight|now|it|this|that|these|is|are|was|what|who|you|we|they|he|she|and|or|on|in|off|of|for|at|to|up|down|web|please|time|weather|something|someone|somebody|(?:brother|day|time|the|a) today)";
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
  private static final Map<String, Pattern> KNOWN = new java.util.concurrent.ConcurrentHashMap<>(); // compiled once: that took most of the time after a sentence
  static Matcher match(String re, String t) { Pattern p = KNOWN.get(re); if (p == null) KNOWN.put(re, p = Pattern.compile(re)); return p.matcher(t); }
  static boolean is(String t, String re) { return match(re, t).matches(); }
  static Matcher m(String re, String t) { Matcher m = match(re, t); return m.matches() ? m : null; }
  private static String[] c(String... a) { return a; }
}
