package com.jarvis.phone;
import java.util.*;
import java.util.regex.*;

/** English, Telugu, Kannada and Hindi: which one was spoken, what a short command in it means, and how to answer in it. Plain Java, so it can be tested on the PC. */
final class Tongue {
  private static final Map<String, String> MEANT = new java.util.concurrent.ConcurrentHashMap<>(), ROUGH = new java.util.concurrent.ConcurrentHashMap<>(), BONES = new java.util.concurrent.ConcurrentHashMap<>(); // looked up once: the same words come again and again while you talk
  private static String keep(Map<String, String> m, String k, String v) { if (m.size() > 5000) m.clear(); m.put(k, v); return v; }
  static final String[] ALL = {"en", "te", "kn", "hi"}, NAMES = {"English", "Telugu", "Kannada", "Hindi"};
  static String name(String l) { int i = Arrays.asList(ALL).indexOf(l); return NAMES[Math.max(0, i)]; }
  /** The language a text is written in, by its letters. */
  static String of(String t) {
    int[] n = new int[4]; for (int i = 0; i < t.length(); i++) { int b = block(t.charAt(i)); if (b != 0) n[b == 0x0C00 ? 1 : b == 0x0C80 ? 2 : 3]++; }
    int k = 0; for (int i = 1; i < 4; i++) if (n[i] > n[k]) k = i; return ALL[k];
  }
  private static int block(char c) { return c >= 0x0900 && c < 0x0980 ? 0x0900 : c >= 0x0C00 && c < 0x0C80 ? 0x0C00 : c >= 0x0C80 && c < 0x0D00 ? 0x0C80 : 0; }

  // ---- letters ----
  private static final String[] CON = "k kh g gh n ch chh j jh n t th d dh n t th d dh n n p ph b bh m y r r l l l v sh sh s h".split(" "), VOW = "a a i i u u ri li e e e ai o o o au".split(" "), SIGN = "a i i u u ri ri e e e ai o o o au".split(" "), MORE = "k kh g j d dh ph y".split(" ");
  /** Indian letters written with English ones: నిఖిల్, ನಿಖಿಲ್ and निखिल all become nikhil. The three alphabets have the same order in Unicode. */
  static String latin(String s) {
    StringBuilder b = new StringBuilder(); boolean open = false; int last = 0; // open: a consonant that still has its own "a", written @ for now
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i); int k = block(c), o = c - k; if (c == 0x200C || c == 0x200D) continue;
      if (k == 0) { if (open) b.append('@'); open = false; b.append(c); continue; } last = k;
      if (o >= 0x3E && o <= 0x4C) { b.append(SIGN[o - 0x3E]); open = false; continue; }
      if (o == 0x4D) { open = false; continue; } if (o == 0x3C) continue; if (open) { b.append('@'); open = false; }
      if (o >= 0x15 && o <= 0x39) { b.append(CON[o - 0x15]); open = true; } else if (o >= 0x05 && o <= 0x14) b.append(VOW[o - 0x05]);
      else if (o >= 0x58 && o <= 0x5F) { b.append(k == 0x0C00 ? o == 0x58 ? "ch" : o == 0x59 ? "j" : "r" : MORE[o - 0x58]); open = true; }
      else if (o == 1 || o == 2) { int x = i + 1 < s.length() && block(s.charAt(i + 1)) == k ? s.charAt(i + 1) - k : 0; b.append(x >= 0x2A && x <= 0x2E || x == 0 && k != 0x0900 ? 'm' : 'n'); }
      else if (o == 3) b.append('h'); else if (o >= 0x66 && o <= 0x6F) b.append((char) ('0' + o - 0x66));
    }
    if (open) b.append('@'); if (last != 0x0900) return b.toString().replace('@', 'a');
    String[] w = b.toString().split(" ", -1); for (int i = 0; i < w.length; i++) w[i] = hindi(w[i]); return String.join(" ", w);
  }
  /** Hindi leaves out many of these: करना is karna, not karana. */
  private static String hindi(String w) {
    if (w.matches(".*[aeiou@].*@")) w = w.substring(0, w.length() - 1); String C = "(?:chh|[kgcjtdpbs]h|[b-df-hj-np-tv-z])";
    for (int i = w.length() - 1; i > 0; i--) if (w.charAt(i) == '@') w = w.substring(0, i) + (w.substring(0, i).matches(".*[aeiou@]" + C) && w.substring(i + 1).matches(C + "[aeiou@].*") ? "" : "a") + w.substring(i + 1);
    return w.replace('@', 'a');
  }
  /** One simple spelling for words that are written in many ways: chalaao, chalao and चलाओ become calao. */
  static String rough(String s) { String v = ROUGH.get(s); return v != null ? v : keep(ROUGH, s, rough1(s)); }
  private static String rough1(String s) {
    s = latin(s).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]", " ").replaceAll("\\bcall\\b", "kol").replace("chh", "c").replace("ch", "c").replace("sh", "s").replace("ph", "f").replace("th", "t").replaceAll("([gjdb])h", "$1").replace("ee", "i").replace("oo", "u").replace('w', 'v').replace('z', 'j').replace("ck", "k").replace('q', 'k');
    return s.replaceAll("([a-z])\\1+", "$1").replaceAll("\\s+", " ").trim();
  }
  /** Only the sounds that carry a name, the same for YouTube and యూట్యూబ్. */
  static String bones(String s) { String v = BONES.get(s); return v != null ? v : keep(BONES, s, bones1(s)); }
  private static String bones1(String s) {
    boolean plain = of(s).equals("en"); String t = latin(s).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    if (plain) t = t.replace("chr", "kr").replaceAll("[ts]ion", "sn").replaceAll("c(?=[eiy])", "s").replace("ch", "C").replace('c', 'k').replace("x", "ks").replace("wh", "v").replaceAll("w(?![aeiou])", "").replaceAll("gh(?=t|$)", "");
    t = t.replace("chh", "C").replace("ch", "C").replace("ph", "f").replace("sh", "s").replace('w', 'v').replace('z', 'g').replace('j', 'g').replace('q', 'k').replace("h", "");
    if (t.isEmpty()) return ""; String head = "aeiou".indexOf(t.charAt(0)) >= 0 ? "a" : t.substring(0, 1); return (head + t.substring(1).replaceAll("[aeiouy]", "")).replaceAll("(.)\\1+", "$1");
  }
  /** The name on a list that sounds like this one, whichever alphabet it was heard in, or null when none or two fit. */
  static String match(String want, Collection<String> names) {
    String w = bones(want), r = Commands.squash(rough(want)), top = null; double score = 0; boolean two = false; if (w.length() < 2) return null;
    for (String n : names) { String q = bones(n); if (!q.equals(w)) continue; double s = Commands.like(r, Commands.squash(rough(n))); if (w.length() < 3 && s < 0.45) continue; if (s > score + 0.02) { score = s; top = n; two = false; } else if (s > score - 0.02) two = true; }
    return two || top == null ? null : top;
  }

  // ---- the name ----
  private static final Pattern WAKE = Pattern.compile("(?:(?:hey|hay|hei|he|ok|okay|hi|hello|oh|o|the|a|are|arey|ay|ey) )?(?:n[iye]+[ckqg]+h?[aeiou]+l+[aeisu]?|nick ?(?:hill|hell|ill|hal|hel|hil|kill|kel|kil)|(?:knee|nee|ni) ?kh?ill?|nikhil ?(?:ji|bhai|anna))");
  /** How many words at the start are Nikhil's name, in any of the spellings the recognisers use. 0 when it was not called. */
  static int wake(String t) {
    String[] w = t.trim().split("\\s+"); for (int k = Math.min(3, w.length); k > 0; k--) if (WAKE.matcher(latin(String.join(" ", Arrays.copyOf(w, k))).toLowerCase(Locale.ROOT).replaceAll("[^a-z ]", "")).matches()) return k; return 0;
  }
  /** What is left after the name. */
  static String strip(String t) { int k = wake(t); if (k == 0) return t.trim(); String[] w = t.trim().split("\\s+"); return String.join(" ", Arrays.copyOfRange(w, k, w.length)); }

  // ---- words ----
  private static final String LOAN = "OPEN=op[ea]n;SHUT=klo[sj];PLAY=ple|pley|play;STOP=st[ao]p;PAUSE=p[ao]j|paus;NEXT=nekst|neks|next;PREV=pr[ie]viy?[aou]s|previous;MUSIC=my?u[sj]ik|music|s[ao]ng|s[ao]ngs;VOLUME=v[ao]l[iy]?um|volume|s[ao]u?nd|savund|sound;MUTE=my?ut|mute;TORCH=t[ao]rc|t[ao]rs|tac|flas|flasl[ai]+t|lait|light;ON=[ao]n;OFF=[ao]f;START=st[ao]rt|stat"
      + ";TIME=t[ai]+m|taimu|time;DATE=det|date;BATTERY=b[y]?ai?t[ae]?r[iy]|c[ae]rj|c[ae]rjing|cargin?g?e?;BACK=by?ai?k;HOME=hom|home;SCROLL=s[kc]r[aou]l;SHOT=s[kc]rins[ao]t|s[ao]t;SCREEN=s[kc]rin;UNLOCK=[aeu]n ?l[ao]k\\w*;LOCK=l[ao]k;NOTIF=notifi[kc]\\w*;FILL=plij|plis|pliz|please|nikhil|nikil|hey|ok|oke";
  private static final Map<String, String[][]> WORDS = new HashMap<>(); private static final Map<String, Set<String>> USUAL = new HashMap<>();
  private static String[][] table(String s) { String[] a = s.split(";"); String[][] o = new String[a.length][]; for (int i = 0; i < a.length; i++) o[i] = a[i].split("=", 2); return o; }
  private static void lang(String l, String own, String usual, String more) { WORDS.put(l, table(own)); Set<String> s = new HashSet<>(Arrays.asList(usual.split(" "))); for (String w : more.split(" ")) s.add(rough(w)); USUAL.put(l, s); }
  private static final String[][] LOANS = table(LOAN);
  static {
    lang("te", "AND=cesi|terici|terci|peti|veli|mariyu|taruvata;DO=ce[ys]\\w*|kotu|koti|kotey\\w*|kotava|kotara|kotandi;OPEN=ter\\w+;PLAY=pet\\w*|vey\\w*|vinipin\\w*;STOP=ap|ap[ue]\\w*|apandi|agu|agandi|nilip\\w*;ENOUGH=calu|vadu;NEXT=tarvat\\w*|taruvat\\w*;PREV=munupati|mundu|mundati|venakati;MUSIC=pata|patalu|patanu|patani|patalni;UP=penc\\w*|ekuv\\w*;DOWN=tagi\\w*|takuv\\w*;ABOVE=pai|paiki|paina;BELOW=kind\\w*"
        + ";TIME=samay\\w*|gantal?\\w*;WHAT=enta\\w*|eni|em|enti|emiti|e|cepu|cepandi;BE=ayindi|aindi|avutondi|avutundi|undi|undo|unadi;TODAY=iroju|ivala|ivalti|nedu;DATE=tedi|tariku;DAY=roju|varam;GO=velu|velipo|velandi|po|ra|jarup\\w*|jarug\\w*;BACK=venak\\w*;SHOW=cupin\\w*|cupu;OFF=arp\\w*;TAKE=tiyi|tiy|tisuko|tiyandi;CALL=k[ao]l|fon;VOLUME=sabdam;IN=lo|loni|loki"
        + ";FILL=oka|okati|koncem|koncam|na|naku|ma|maku|nuvu|ipudu|iga|ika|anna|i|konni|edaina|manci|ni|nu|ki|ku|sare|di",
        "nenu miru idi adi ekada epudu enduku ela evaru unna unnaru unnadi kavali kani lekunda gurinci cepandi cudu caduvu rayi pampu pampincu mesej vatsap yutyub pilu nundi varaku repu ninna nuvvu niku miku mana vadu ledu avunu kadu dayacesi vidiyo foto serc ceyava cestava istava telusa anukuntuna",
        "మొదటి రెండో మూడో చివరి రేపు నిన్న మొన్న ఎల్లుండి ఉదయం పొద్దున సాయంత్రం రాత్రి మధ్యాహ్నం వర్షం వాన ఎండ చలి వాతావరణం పడుతుందా పడుతుంది వస్తుందా వస్తుంది వస్తాడు వస్తారా వచ్చింది వచ్చాడు వచ్చారు రావాలి వెళ్ళాలి వెళ్ళు వెళ్తున్నాను ఉంటుంది ఉంటుందా ఉందా ఉన్నారా ఉన్నావా చేయాలి చేసి చేస్తావా చేస్తుంది చేశాడు చేసాను చెప్పు చెప్పండి చెప్పాలి చూపించు చూడు చూడాలి చూసి అడుగు తెలుసా తెలియదు అంటే అంటున్నారు అని అయితే అయ్యింది కాబట్టి కూడా మాత్రమే చాలా కొత్త పాత పెద్ద చిన్న మంచి బాగుంది బాగా ఎలా ఎంత ఎవరు ఎవరికి ఎక్కడ ఎక్కడికి ఎప్పుడు ఎందుకు ఏమిటి ఏది ఏంటి ఏమైంది నాకు నీకు మీకు అతనికి ఆమెకు వాళ్ళు వాళ్ళకి అమ్మ అమ్మకి నాన్న నాన్నకి అన్న అక్క తమ్ముడు చెల్లి భార్య భర్త ఇల్లు ఇంటికి ఇంట్లో ఆఫీస్ పని డబ్బు డబ్బులు ధర రేటు బంగారం సినిమా పాట వార్తలు పేరు నంబర్ తర్వాత ముందు పక్కన దగ్గర దూరం దారి ఊరు హైదరాబాద్ హైదరాబాద్‌లో బెంగళూరు విజయవాడ భారత్ క్రికెట్ మ్యాచ్ స్కోర్ గెలిచారు ప్రధానమంత్రి ముఖ్యమంత్రి భోజనం అన్నం నీళ్ళు కాఫీ వంట గుర్తు గుర్తుచేయి అలారం నిమిషాలు నిమిషాల గంటలు గంటలకు రోజులు ఒకటి రెండు మూడు నాలుగు ఐదు ఆరు ఏడు ఎనిమిది తొమ్మిది పది ఫోన్ కాల్ మెసేజ్ పంపు పంపించు నువ్వు చేస్తున్నావు చేస్తున్నారు ఆపు పెట్టు తీసుకో కావాలి వద్దు లేదు అవును");
    lang("kn", "AND=matu|mate|teredu|nantara;DO=mad\\w*;OPEN=tere\\w*|tege\\w*|tegi\\w*;PLAY=hak\\w*|nudis\\w*|kelis\\w*;STOP=nilis\\w*|nils\\w*|nilu|band;ENOUGH=saku|beda;NEXT=mundin\\w*|munde;PREV=hindin\\w*;MUSIC=hadu|had|hadugalu|hadanu|hadugalanu|sangita;UP=jasti|jast|hec\\w*|jor\\w*;DOWN=kadime|kadme|kami|kam|tagis\\w*;ABOVE=mele|melak\\w*|melge;BELOW=kelag\\w*|kelak\\w*"
        + ";TIME=samay\\w*|gante;WHAT=est\\w*|enu|en|yav(?!ud[ae]d?a)\\w*|helu|heli;BE=ide|aytu|ayitu|agide|untu;TODAY=ivat\\w*|ivot\\w*|indu|indina;DATE=dinank\\w*|tarik\\w*;DAY=dina|vara;GO=hogu|hogi|hogona|ba|saris\\w*|jarug\\w*;BACK=hinde|hindak\\w*|vapas\\w*;SHOW=toris\\w*;ON=hac\\w*;OFF=aris\\w*;CALL=k[ao]l|fon;VOLUME=sabda|dvani|vayu|valum;IN=ali|nali|olage"
        + ";FILL=ondu|svalpa|nana|nanage|nange|iga|dayavitu|guru|anna|ri|a|i|kelavu|yavudadru|yavudadaru|yavudaru|oleya|ole|ge|ondole\\w*|ondol\\w*|sari",
        "nanu ninu nivu idu adu avaru yaru yake hege eli yavaga beku bekagide ila idare illa haudu nodu odu bare kalisu kalsu mesej vatsap yutyub inda tanaka nale nine namage nimage bage gotu gota madtira kodu heltira vidiyo foto serc",
        "ಮೊದಲ ಮೊದಲನೇ ಎರಡನೇ ಮೂರನೇ ಕೊನೆಯ ನಾಳೆ ನಿನ್ನೆ ಮೊನ್ನೆ ನಾಡಿದ್ದು ಬೆಳಿಗ್ಗೆ ಬೆಳಗ್ಗೆ ಸಂಜೆ ರಾತ್ರಿ ಮಧ್ಯಾಹ್ನ ಮಳೆ ಬಿಸಿಲು ಚಳಿ ಹವಾಮಾನ ಬರುತ್ತಾ ಬರುತ್ತೆ ಬರುತ್ತದೆ ಬಂತು ಬಂದ ಬಂದರು ಬರಬೇಕು ಹೋಗಬೇಕು ಹೋಗುತ್ತೇನೆ ಇದೆಯಾ ಇದ್ದಾರಾ ಇದೆ ಇಲ್ಲ ಇರುತ್ತೆ ಮಾಡಬೇಕು ಮಾಡ್ತೀಯಾ ಮಾಡಿದ ಮಾಡುತ್ತಿದ್ದೀಯಾ ಮಾಡುತ್ತಿದ್ದೀರಾ ಹೇಳು ಹೇಳಿ ಹೇಳಬೇಕು ತೋರಿಸು ನೋಡಬೇಕು ಕೇಳು ಗೊತ್ತಾ ಗೊತ್ತಿಲ್ಲ ಅಂದ್ರೆ ಅಂತ ಆದರೆ ಆಯ್ತು ಕೂಡ ಮಾತ್ರ ತುಂಬಾ ಹೊಸ ಹಳೆಯ ದೊಡ್ಡ ಚಿಕ್ಕ ಒಳ್ಳೆಯ ಚೆನ್ನಾಗಿದೆ ಚೆನ್ನಾಗಿ ಹೇಗೆ ಹೇಗಿದೆ ಎಷ್ಟು ಯಾರು ಯಾರಿಗೆ ಎಲ್ಲಿ ಎಲ್ಲಿಗೆ ಎಲ್ಲಿದೆ ಯಾವಾಗ ಯಾಕೆ ಏನು ಯಾವುದು ಏನಾಯ್ತು ನೀನು ನೀವು ನಾನು ನನಗೆ ನಿನಗೆ ನಿಮಗೆ ಅವನಿಗೆ ಅವಳಿಗೆ ಅವರಿಗೆ ಅಮ್ಮ ಅಮ್ಮನಿಗೆ ಅಪ್ಪ ಅಪ್ಪನಿಗೆ ಅಣ್ಣ ಅಕ್ಕ ತಮ್ಮ ತಂಗಿ ಹೆಂಡತಿ ಗಂಡ ಮನೆ ಮನೆಗೆ ಮನೆಯಲ್ಲಿ ಆಫೀಸ್ ಕೆಲಸ ದುಡ್ಡು ಹಣ ಬೆಲೆ ರೇಟ್ ಚಿನ್ನ ಚಿನ್ನದ ಸಿನಿಮಾ ಹಾಡು ಸುದ್ದಿ ಹೆಸರು ನಂಬರ್ ಆಮೇಲೆ ಮುಂದೆ ಹಿಂದೆ ಪಕ್ಕ ಹತ್ತಿರ ದೂರ ದಾರಿ ಊರು ಬೆಂಗಳೂರು ಬೆಂಗಳೂರಿನಲ್ಲಿ ಮೈಸೂರು ಹೈದರಾಬಾದ್ ಭಾರತ ಕ್ರಿಕೆಟ್ ಮ್ಯಾಚ್ ಸ್ಕೋರ್ ಗೆದ್ದರು ಪ್ರಧಾನಿ ಮುಖ್ಯಮಂತ್ರಿ ಊಟ ಅನ್ನ ನೀರು ಕಾಫಿ ಅಡುಗೆ ನೆನಪಿಸು ನೆನಪು ಅಲಾರಂ ನಿಮಿಷ ಗಂಟೆ ಗಂಟೆಗೆ ದಿನ ಒಂದು ಎರಡು ಮೂರು ನಾಲ್ಕು ಐದು ಆರು ಏಳು ಎಂಟು ಒಂಬತ್ತು ಹತ್ತು ಫೋನ್ ಕಾಲ್ ಮೆಸೇಜ್ ಕಳಿಸು ಕಳುಹಿಸು ನಿಲ್ಲಿಸು ಹಾಕು ಬೇಕು ಬೇಡ ಹೌದು");
    lang("hi", "AND=aur|fir|karke|or;DO=kar\\w*|kij\\w*|do|de|dena|dijiye|dijie|dijie;OPEN=khol\\w*;PLAY=cala\\w*|baja\\w*|laga\\w*|suna\\w*;STOP=rok\\w*|band|ruk\\w*;ENOUGH=bas|cup;NEXT=agl[aei];PREV=picl[aei]|pical[aei];MUSIC=gan[ae]|gano|git|sangit;UP=bada\\w*|tej|jyada|jada|unc[ai];DOWN=kam|gata\\w*|dim[aei];ABOVE=upar|uper;BELOW=nice;TIME=samay|vakt|baje|baj"
        + ";WHAT=kya|kitn[aei]|kaun|kaunsa|kaunsi|konsa|batao|bata|bataiye;BE=he|hai|hain|hen|hua|hui|ho|raha|rahe|rahi|gaya|gaye;TODAY=aj;DATE=tarikh|tarik;DAY=din|var;GO=jao|ja|jaiye|calo|kisk\\w*|sark\\w*;BACK=vapas|pice;SHOW=dikha\\w*;ON=jala\\w*;OFF=buja\\w*;START=calu|suru;TAKE=lo|le|lijiye|kinc\\w*;CALL=kol|fon;VOLUME=avaj;IN=me|men|mein|par|pe|sa"
        + ";FILL=ek|koi|mera|mere|meri|muje|mujko|jara|toda|todi|abi|ab|krupaya|kripaya|yar|bai|to|na|bi|ka|ki|ke|ko|se|vala|vali|vale|aca|kuc|hi|ji|cahie|cahiye|caiye",
        "main tum ap ham yah vah ye vo kahan kab kaise kyun kaun nahi nahin cahiye cahte sakte sakta sakti hun tha thi the iska uska apna liye bare sath bejo likho padho dekho mesej vatsap yutyub kal parso vidiyo foto sarc malum pata samaj",
        "पहला पहली दूसरा दूसरी तीसरा आखिरी कल परसों आज सुबह शाम रात दोपहर बारिश धूप ठंड मौसम होगी होगा होंगे आएगा आएगी आया आयी जाना जाऊंगा जाएगा था करना करूं करेगा किया बताओ बोलो दिखाओ देखना सुनो पता मालूम मतलब कि लेकिन अगर तो भी सिर्फ बहुत नया नई पुराना बड़ा छोटा अच्छा अच्छी कैसे कैसा कितना कौन किसको कहाँ कब क्यों क्या कौनसा मुझे तुम्हें आपको उसको उनको मम्मी पापा भाई बहन पत्नी पति दोस्त घर ऑफिस काम पैसा पैसे दाम भाव सोना सोने फिल्म गाना खबर समाचार नाम नंबर बाद पहले पास दूर रास्ता शहर गाँव दिल्ली मुंबई बैंगलोर हैदराबाद भारत क्रिकेट मैच स्कोर जीता प्रधानमंत्री मुख्यमंत्री खाना चावल पानी कॉफी चाय बनाना बनाओ बना याद दिलाना दिलाओ अलार्म मिनट घंटे दिन एक दो तीन चार पांच छह सात आठ नौ दस फोन कॉल मैसेज भेजो भेजना रुको हाँ नहीं चाहिए");
  }
  private static final Set<String> ENGLISH = new HashSet<>(Arrays.asList(("a about after again ago all also am an and any app apps are as ask at back battery be because been before best better big book bring but buy by call camera can cancel change chat check clear click close come cook could day delete did do does done down email enter every find first for forward from get give go going gold good had has have he hello help her here him his home hot how i if in into is it its just keep know last later let like listen little long look love make many maps me meet message more morning music my name near need new news next night no not note now of off office ok okay old on one open or order other our out over page pause phone photo photos picture play please price put read remember remind reply right room save say screen scroll search second see send set settings she should show some something song songs start stop story sun swipe take talk tap tell than thank thanks that the their them then there these they thing this those time timer to today told tomorrow torch tonight train translate turn two type up update us use video videos voice volume want was watch water way we weather week what whatsapp when where which who why will with work would write yes yesterday you your youtube alarm answer address location hours minutes percent google instagram files gallery notifications "
      + "able above accept account across actually add address airplane airport album already always amazon another anything app arrive article ask attach audio august autumn available average away baby bad bag balance ball bank bar bath beach beautiful bed beside between bill bird birthday bit black block blue bluetooth body bottom box boy break breakfast bright brightness bring brother brown browser building bus business busy button cab cake calculate calculator calendar car card care carefully case cat celsius centre certain channel charge charger charging cheap child children chocolate choose city clean clock cloud cloudy coffee cold college colour comment company compare computer connect contact contacts continue convert copy corner correct cost could count country couple course cricket cross cut dad dance dark data daughter dead decrease deep degrees delay delhi describe details dictionary did difference different difficult dinner direction directions dish display distance disturb doctor document does dog dollar door double download draw drink drive driver driving drop dry during each early earth easy eat education egg eight eighteen eighty either election electric eleven else email empty end energy engine english enough entertainment enable disable even evening event ever everyone everything exact exam example exercise exit explain express eye face fact family famous far fast father favourite feel fifteen fifty fight figure file fill film final fine finish fire fish fit five fix flash flashlight flight floor flower fly folder follow food foot football forecast forget forty four fourteen free fresh friday friend friends front fruit full fun funny game games garden gas general girl glass god government great green grey ground group grow guide half hall hand happen happy hard hate head headphones health hear heart heavy height here high hill hindi history hit hold holiday hospital hotel hotspot hour house hundred hungry hurry hurt husband idea important inch include increase india indian information inside install instead internet interesting introduce island january japan job join joke july jump june kannada keyboard kid kids kilometres kind king kitchen kitna lady land language laptop large late latest laugh law lead learn least leave left lesson level library life lift likes line link list live loud louder low lower lunch machine main man manager map march market match matter may maybe mean meaning meat media medicine medium meeting member men menu metre metres middle midnight mile milk million mind mine minus minute missed mistake mix mobile mode model moment monday money month moon most mother mountain mouse move movie much mumbai multiply mum museum must mute names nearby nearest neck never nice nine nineteen ninety nobody noise none noon normal north nothing november number numbers october offline often oil once online only opposite orange ordinary outside own pack paid pair paper parents park parking part party pass past pay pen people perfect person petrol pick piece place plan plane plant player playing playlist plus pocket point police poor popular population position possible post power practice prepare present president press pretty previous prime minister print private problem profile programme project public pull purple push quarter question quick quickly quiet quite radio rain raining rains reach ready real really reason receive recent recipe record recording red reduce refresh reject remove repeat replace report request restaurant restart result results return rice rich ride ring ringtone rise river road rock rotate round route run rupees sad safe salt same saturday say saying school science score screenshot season seat seconds seconds select self sell sentence september serious service seven seventeen seventy several shape share shirt shoe shop shopping short shorts shut sick side sign silent similar simple since sing singer single sister sit six sixteen sixty size skip sky sleep slow slowly small smile snooze snow social sort sound south space speaker special speed spell spend sport sports spring square staff stand star state station status stay step still stock stone storage straight strange street strong student study subscribe subtitles subtract such sugar suggest summer sunday sunny sunrise sunset support sure surprise sweet switch system table tab team teach teacher telugu temperature ten test text than that'll theatre thing things think third thirteen thirty thousand three through throw thunderstorm thursday ticket tickets till times tiny tired title together too top total touch tour towards town traffic trailer transfer travel tree trip true try tuesday tv twelve twenty twice twitter under understand undo university unlock unmute until upload upon used useful usual vacation vegetable version very vibrate vibration view village visit wait walk wallpaper wall war warm wash watching watermelon weak wear wednesday weekend weight welcome well west wet what's wheel white whole whose wide wifi wife win wind window winner winter without woman women won word words working world worry worse worth writer wrong year years yellow yet young zero zoom i'm it's don't can't let's where's who's i'll didn't doesn't isn't wasn't won't you're he's she's we're they're").split(" ")));
  static String meaning(String l, String w) { String k = l + w, v = MEANT.get(k); return v != null ? v : keep(MEANT, k, meant(l, w)); }
  private static String meant(String l, String w) { for (String[][] t : new String[][][]{WORDS.get(l), LOANS}) for (String[] x : t) if (Commands.is(w, x[1])) return x[0]; return Commands.is(w, "\\d+") ? "NUM" : ""; }

  /** A short command in Telugu, Kannada or Hindi as a command from the fixed list, or null. Every word has to be understood, so a longer request goes to Claude. */
  static String[] parse(String l, String text) {
    if (!WORDS.containsKey(l)) return null; String[] w = text.trim().split("\\s+"); if (text.trim().isEmpty() || w.length > 9) return null; String who = voice(w); if (who != null) return c("voice", who); Set<String> k = new HashSet<>(); int from = -1, to = -1, verb = -1; String num = ""; boolean own = !of(text).equals("en");
    for (int i = 0; i < w.length; i++) {
      String r = rough(w[i]), m = r.isEmpty() ? "FILL" : meaning(l, r); if (m.equals("AND")) return null; if (m.equals("NUM")) num = r; if (m.isEmpty()) { if (from >= 0 && to != i - 1) return null; if (from < 0) from = i; to = i; continue; }
      if (!own) for (String[] x : WORDS.get(l)) if (r.matches(x[1]) && !x[0].matches("FILL|BE|IN|TIME|CALL")) own = true; if (m.matches("DO|OPEN|PLAY|STOP|GO|SHOW|SHUT|TAKE")) { if (verb >= 0 && !has(k, "DO") && m.equals("DO") || verb < 0) verb = i; } if (!m.matches("FILL|BE|DO")) k.add(m); else if (m.equals("DO")) k.add("DO");
    }
    boolean did = k.remove("DO"); if (!own) return null; if (from >= 0) {
      String what = String.join(" ", Arrays.copyOfRange(w, from, to + 1)); if (verb >= 0 && verb < from) return null; k.remove("FILL");
      if (only(k, "OPEN SHOW") || did && only(k, "START ON")) return new String[]{"open", bare(l, what)}; if (only(k, "MUSIC PLAY START ON") && k.contains("MUSIC") && kind(what) != null) return c("play", kind(what)); if (only(k, "MUSIC PLAY START ON") && k.contains("MUSIC") && k.size() > 1) return new String[]{"play", what};
      if ((has(k, "UP") || has(k, "DOWN")) && only(k, "UP DOWN NUM") && (Commands.like(rough(what), l.equals("hi") ? "avaj" : l.equals("kn") ? "saund" : "sound") >= 0.55 || rough(what).matches("sev[ae]n|s[oau]n?k[a-z]{0,5}|san|som|sam|s[ou]n|sand|sound|sound[a-z]"))) return c("volume", has(k, "UP") ? "up" : "down"); // पावर थोड़ी कम करो was आवाज़ थोड़ी कम करो
      if (k.size() == 1 && k.contains("CALL") && (did || has(k, "PLAY")) || only(k, "CALL PLAY") && k.size() == 2) return new String[]{"call", bare(l, what)}; return null;
    }
    boolean up = has(k, "UP") || has(k, "ABOVE"), down = has(k, "DOWN") || has(k, "BELOW");
    if (has(k, "TIME") && only(k, "TIME WHAT")) return c("time"); if ((has(k, "DATE") || has(k, "TODAY") && has(k, "DAY")) && only(k, "DATE DAY TODAY WHAT")) return c("date"); if (has(k, "BATTERY") && only(k, "BATTERY WHAT CALL")) return c("battery");
    if (has(k, "SHOT") && only(k, "SHOT SCREEN OPEN TAKE")) return c("screenshot"); if (has(k, "UNLOCK") && only(k, "UNLOCK CALL SCREEN OPEN") || has(k, "LOCK") && (has(k, "OPEN") || has(k, "TAKE")) && only(k, "LOCK OPEN TAKE CALL SCREEN")) return c("unlock"); if (has(k, "LOCK") && only(k, "LOCK CALL SCREEN")) return c("lock"); if (has(k, "NOTIF") && only(k, "NOTIF SHOW OPEN")) return c("notifications");
    if (has(k, "MUTE") && only(k, "MUTE VOLUME")) return c("volume", "mute"); if (has(k, "VOLUME") && !num.isEmpty() && only(k, "VOLUME NUM PLAY")) return c("volume", num); if (has(k, "VOLUME") && (up || down) && only(k, "VOLUME UP DOWN PLAY")) return c("volume", up ? "up" : "down");
    if (has(k, "TORCH") && only(k, "TORCH ON PLAY START OPEN") && k.size() > 1) return c("torch", "on"); if (has(k, "TORCH") && only(k, "TORCH OFF STOP SHUT")) return c("torch", k.size() > 1 ? "off" : "on");
    if (has(k, "NEXT") && only(k, "NEXT MUSIC PLAY")) return c("media", "next"); if (has(k, "PREV") && has(k, "MUSIC") && only(k, "PREV MUSIC PLAY")) return c("media", "previous");
    if (has(k, "MUSIC") && only(k, "MUSIC STOP OFF PAUSE SHUT") && k.size() > 1) return c("media", "pause"); if (has(k, "MUSIC") && only(k, "MUSIC PLAY START ON OPEN") && k.size() > 1) return c("play", "");
    if (only(k, "MUSIC") && w.length > 1 && w.length < 5) return c("play", ""); // "some song"
    if (has(k, "HOME") && only(k, "HOME GO SCREEN IN")) return c("home"); if (has(k, "BACK") && only(k, "BACK GO IN")) return c("back");
    if ((has(k, "ABOVE") || has(k, "BELOW") || has(k, "SCROLL")) && only(k, "SCROLL SCREEN GO ABOVE BELOW SHOW") && (did || k.size() > 1)) return c("scroll", has(k, "ABOVE") ? "up" : "down");
    if ((up || down) && only(k, "UP DOWN NUM")) return c("volume", up ? "up" : "down"); // "a little louder", also when the word sound came out as the number seven
    if (only(k, "STOP ENOUGH")) return c("stop"); if (k.size() == 1 && k.contains("PAUSE")) return c("media", "pause"); return null;
  }
  private static final String[][] SWITCH = {{"wifi", "v[ai]+ ?f[ai]+y?(?:ni|nu)?|vaya? ?fay?"}, {"bluetooth", "blu\\w* ?t[uo]+t?h?(?:ni|nu)?"}, {"hotspot", "hot?a?t? ?s?p[ao]t(?:ni|nu)?|h[ao]ta? ?s?p[ao]t(?:ni|nu)?"}, {"saver", "b[ye]*a?i?t[ae]r[iy] sev[ae]r|pav[ae]r seving"}, {"data", "(?:mobail |mobil )?(?:deta|data)(?:ni|nu)?|int[ae]rnet|net"}, {"airplane", "eroplen(?: mod)?|e[iy]+ra?plen(?: mod)?|flait mod"}, {"dark", "dark mod|dark tim"}, {"rotation", "[ao]t[ou]m?\\w* ?rotet\\w*|rotesan"}, {"location", "lokesan|jipies|gps"}, {"dnd", "du ?n[ao]t dist[ae]rb"}, {"silent", "sail[ea]nt(?: mod)?"}, {"vibrate", "vaibre\\w+(?: mod)?|vaibr\\w+(?: mod)?"}};
  private static final String HELP = "ce[ys]\\w*|cesey\\w*|mad\\w*|kar\\w*|do|de|dena|dijiye|dijie|pet\\w*|hak\\w*|id[iu]|na|nana|mera|meri|mere|naku|nanage|muje|fona?|mobail|ka|ki|ko|ke|ku|ni|nu|ge|lo|loki|loni|lonci|nundi|nunci|ali|nali|inda|me|men|mein|se|par|pe|plij|plis|oka|ondu|ek|koncem|svalpa|jara|toda|todi|ab|abi|ipudu|iga|lu|galu|vi|nikil|hai|hain|he|undi|ide";
  private static String without(String[] w, String re) { StringBuilder s = new StringBuilder(); for (String x : w) if (!Commands.is(rough(x), re)) s.append(s.length() > 0 ? " " : "").append(x); return s.toString(); }
  /** Switches, lists, notes, messages and "say it again" in these languages. */
  private static String[] extra(String l, String t) {
    if (!WORDS.containsKey(l)) return null; String[] w = t.trim().split("\\s+"); if (w.length < 2 || w.length > 14) return null; String r = rough(t).replaceAll("\\s+", " ").trim();
    if (Commands.is(r, "(?:nikil )?(?:(?:mal[iu]|marosari|inkosari|inkoka sari|maro ?sari)(?: ce[py]\\w*)|(?:mate|matome|inome|inond ?u?sala|inondu sala)(?: hel\\w*)|(?:fir se|dobara|dubara|ek bar (?:aur|or|fir)|vapas)(?: (?:bol\\w*|bata\\w*|kaho|suna\\w*))|emana\\w*|emi? cepa\\w*|enande|enu (?:helide|ande)\\w*|kya (?:kaha|bola|kah|bol)(?: tumne| apne| rahe ho)?)")) return c("again");
    for (String[] x : SWITCH) { Matcher m = Pattern.compile("(?:^| )(?:" + x[1] + ")(?= |$)").matcher(r); if (!m.find()) continue; boolean on = false, off = false; for (String y : (r.substring(0, m.start()) + " " + r.substring(m.end())).trim().split(" ")) { if (y.isEmpty() || Commands.is(y, HELP)) continue; if (Commands.is(y, "[ao]n|calu|cala\\w*|start|hac\\w*|jala\\w*|pet\\w*|laga\\w*")) on = true; else if (Commands.is(y, "[ao]f|ap\\w*|arp\\w*|band|bandh|nilis\\w*|aris\\w*|kloj|buja\\w*|teg\\w*|tis\\w*|hata\\w*")) off = true; else { on = off = false; break; } }
      if (on == off) { if (x[0].matches("silent|vibrate") && !off && Commands.is(r.substring(0, m.start()).trim() + r.substring(m.end()), "(?:(?: ?)(?:" + HELP + "))*")) return c("ringer", x[0]); continue; } return x[0].matches("silent|vibrate") ? c("ringer", on ? x[0] : "normal") : c("switch", x[0], on ? "on" : "off"); }
    { int i = 0; if (Commands.is(rough(w[0]), "oka|ondu|ek")) i++; if (i + 2 < w.length && Commands.is(rough(w[i]), "n[ao]t|n[ao]ts|n[ao]tu")) { int k = ++i; while (i < w.length && Commands.is(rough(w[i]), l.equals("te") ? "ras\\w*|rayi|rayandi|ce[ys]\\w*|cey\\w*|pet\\w*|ani|lo" : l.equals("kn") ? "bar\\w*|mad\\w*|itko|anta" : "kar\\w*|likh?\\w*|bana\\w*|lo|do|le|ki|kijiye")) i++; if (i > k && i < w.length) return c("list", "add", String.join(" ", Arrays.copyOfRange(w, i, w.length)), "notes"); } }
    boolean list = has1(r, "list\\w*|jabita\\w*|suci") && !has1(r, "ple|play"), shop = has1(r, "s[ao]pi?ng|kirana|grosari"), note = has1(r, "n[ao]t|n[ao]ts|n[ao]tu"); if (list || shop || note) {
      String name = note && !list && !shop ? "notes" : r.matches(".*\\b(?:tu ?du|to ?do)\\b.*") ? "to do" : "shopping", box = "list\\w*|jabita\\w*|suci|s[ao]pi?ng|kirana|grosari|n[ao]t|n[ao]ts|n[ao]tu|tu|du|to", add = l.equals("te") ? "yad|ad|cerc\\w*|rayi|ras\\w*|rasu\\w*|pet\\w*|vey\\w*|cesuko\\w*" : l.equals("kn") ? "yad|ad|seris\\w*|hak\\w*|bar[ei]\\w*|barko\\w*|madko\\w*|madiko\\w*" : "aid|ed|ad|jod\\w*|dal\\w*|likh?\\w*|lik\\w*", cut = l.equals("te") ? "tis\\w*|tolagi\\w*|dilit" : l.equals("kn") ? "teg\\w*|dilit" : "hata\\w*|nikal\\w*|dilit", read = l.equals("te") ? "cad\\w*|ce[p]\\w*|cupin\\w*|cudu|em\\w*|una\\w*" : l.equals("kn") ? "od[iu]\\w*|hel\\w*|toris\\w*|en\\w*|nod\\w*" : "pad\\w*|bata\\w*|dikha\\w*|suna\\w*|kya";
      if (has1(r, "kh?ali|kliy?ar")) return without(w, box + "|" + HELP + "|kh?ali|kliy?ar|mot\\w*|sab|ela").isEmpty() ? c("list", "clear", "", name) : null;
      if (has1(r, cut)) { String x = without(w, box + "|" + HELP + "|" + cut); return x.isEmpty() ? null : c("list", "remove", x, name); } String rest = without(w, box + "|" + HELP + "|" + read); if (has1(r, read) && rest.isEmpty()) return c("list", "read", "", name);
      if (has1(r, add) || note && has1(r, "ce[ys]\\w*|mad\\w*|kar\\w*")) { String x = without(w, box + "|" + HELP + "|" + add); return x.isEmpty() ? null : c("list", "add", x, name); } }
    if (has1(r, "m[ea]+i?s[ei]j\\w*|sandes\\w*|v?h?[vw]?[ao]?h?ats ?a[ei]*p\\w*|vatsap\\w*|v[oh]+a?tsa[ei]*p|notifi[kc]\\w*|es[ae]*[mn]\\w*s") || r.matches("(?:.* )?mis(?:d|ed)? (?:kal|kol)\\w*(?: .*)?")) {
      String kind = r.matches("(?:.* )?mis(?:d|ed)? (?:kal|kol)\\w*(?: .*)?") ? "calls" : has1(r, "v?h?[vw]?[ao]?h?ats ?a[ei]*p\\w*|vatsap\\w*|v[oh]+a?tsa[ei]*p") ? "whatsapp" : has1(r, "notifi[kc]\\w*") ? "" : has1(r, "es[ae]*[mn]\\w*s") ? "sms" : "messages", see = l.equals("te") ? "cad\\w*|cep\\w*|vac\\w*|una\\w*|em\\w*" : l.equals("kn") ? "od[iu]\\w*|hel\\w*|band\\w*|ide\\w*|en\\w*|yavudad\\w*" : "pad\\w*|bata\\w*|suna\\w*|ay[aei]|ae|koi|kya";
      if (has1(r, see) && without(w, HELP + "|" + see + "|m[ea]+i?s[ei]j\\w*|sandes\\w*|v?h?[vw]?[ao]?h?ats ?a[ei]*p\\w*|vatsap\\w*|v[oh]+a?tsa[ei]*p|notifi[kc]\\w*|es[ae]*[mn]\\w*s|mis|misd|mised|kals?|kols?|kot\\w*|hos[ae]\\w*|nay[aei]|sab|ani|ela").isEmpty()) return c("read", kind); }
    if (has1(r, "storej") && without(w, HELP + "|storej|enta|khali|kh?ali|kit[ae]?n[ai]|est\\w*|migil\\w*|baki|bac\\w*|speys|speis").isEmpty()) return c("storage");
    if (Commands.is(r, "(?:i|idi)(?: (?:e|em|emiti))? pata(?: (?:emiti|em|enti|per\\w*))?(?: enti| emiti)?|idu yava hadu|i hadu yavudu|i hadina hesar\\w*(?: enu)?|(?:ye|yah|yeh|is) (?:k[ao]u?na? ?sa )?gan[ae]?(?: ka nam)?(?: k[ao]u?na? ?sa| kya)?(?: hai| he)?") && !r.matches("(?:i|idi|ye|yah|yeh) (?:pata|gan[ae])")) return c("playing");
    if (Commands.is(r, "na (?:fon|mobail) ek[a]?da(?: undi)?|nana (?:fon|mobail) eli(?:de| ide)?|mera (?:fona?|mobail\\w*) k[a]?h?an?h?a?n?(?: hai| he)?")) return c("ring"); return null;
  }
  private static final String TELL = "(?:kya|enti|emiti|em|cepu\\w*|cepandi|cadu\\w*|enu|helu|heli|odu|odi|batao|bata\\w*|suna\\w*|dikha\\w*|cupin\\w*|toris\\w*|ela|enta|undi|unai|unaya|unt\\w*|undab\\w*|unda|hege|hegide|hegir\\w*|irut\\w*|irat\\w*|iruv\\w*|raheg\\w*|hog[ai]|ide|est\\w*|kaisa|kaisi|kitna|hai|he|hain|hua|do|de|naku|nanage|muje|ivala|iroju|ivat\\w*|ivot\\w*|indu|indina|aj|ka|ki|ke|na|taja|taza|latest|letest|konni|ipudu|iga|ab|abi|lo|li|ali|men|me|mein|plij|plis|konca\\w*|koncem|svalpa|jara|toda|todi)";
  /** Alarms, timers, reminders, brightness, weather, news and scores in these languages. */
  private static String[] more(String l, String t) {
    if (!WORDS.containsKey(l)) return null; String[] w = t.trim().split("\\s+"); if (w.length < 1 || w.length > 16) return null; String r = " " + rough(t).replace("le pu", "lepu") + " "; boolean own = !of(t).equals("en");
    boolean alarm = has1(r, "al[ae]?r[ae]?m\\w*|alaral\\w*"), wake = has1(r, l.equals("te") ? "lepu|lepandi|lepava|lepagalava|nidralep\\w*|melkol\\w*|lepali" : l.equals("kn") ? "y?ebis\\w*|ebsu|elis\\w*|edb?bis\\w*" : "jaga\\w*|uta|utana|utao|utadena|utado"), timer = has1(r, "taim[ae]r\\w*|timer"), remind = has1(r, "rimaind\\w*|rimain\\w*|reminder") || l.equals("te") && has1(r, "gurtu\\w*") && !has1(r, "pet\\w*") || l.equals("kn") && has1(r, "nenap\\w*") && !has1(r, "itko\\w*|ituko\\w*|irali") || l.equals("hi") && has1(r, "yad") && has1(r, "dila\\w*|kara\\w*|dilv\\w*");
    if (alarm || wake || timer || remind) {
      boolean mine = has1(r, (l.equals("kn") ? "nenap\\w*|id[iu]|itu|" : l.equals("te") ? "gurtu\\w*|" : "yad|") + "tis\\w*|teg[ei]\\w*|hata\\w*|k[aeiy]+ns[aie]l\\w*|dilit|rada?|radu|radd"); for (String x : r.trim().split(" ")) for (String[] y : WORDS.get(l)) if (!Commands.is(y[0], "FILL|CALL|IN|BE") && Commands.is(x, y[1])) mine = true; if (!mine && !wake) return null; // only English words in other letters
      When q = When.find(t); if (timer) return has1(r, "ap\\w*|tis\\w*|k[aeiy]+ns[aie]l\\w*|rada?|radu|radd|nilis\\w*|teg[ei]\\w*|band|hata\\w*|rok\\w*") ? c("countdown", "cancel", "") : q != null && q.span == 0 ? null : c("countdown", q == null ? "" : "" + q.span, "");
      if (remind) { List<String> x = new ArrayList<>(Arrays.asList((q == null ? t : q.rest).trim().split("\\s+"))); String out = l.equals("te") ? "gurtu\\w*|ce[iy]i?|ceyandi|ceyava|ces\\w*|rimaind\\w*|rimain\\w*|reminder|naku|nanu|nenu|pet\\w*|oka|ki|ku|ani" : l.equals("kn") ? "nenap\\w*|mad[iu]|madiri|madisu|nanage|nange|rimaind\\w*|rimain\\w*|reminder|ondu|anta|antha|endu|id[ui]|hak\\w*|ge|a?damele|adamel|admele|agi|ada|bitu" : "yad|dila\\w*|kara\\w*|dilv\\w*|den[aei]|de|do|dijiye|dijie|muje|mujko|ki|ko|ke|ka|lie|liye|rimaind\\w*|rimain\\w*|reminder|ek|laga\\w*|set|kar\\w*|par|pe";
        while (!x.isEmpty() && (x.get(0).isEmpty() || Commands.is(rough(x.get(0)), out))) x.remove(0); while (!x.isEmpty() && Commands.is(rough(x.get(x.size() - 1)), out)) x.remove(x.size() - 1); String what = String.join(" ", x).replaceAll("ాలని$", "ాలి").replaceAll("ಬೇಕಂತ$", "ಬೇಕು"); return c("remind", what, q == null ? "" : q.toString()); }
      if (alarm && has1(r, "ap\\w*|tis\\w*|teg[ei]\\w*|nilis\\w*|band|hata\\w*|k[aeiy]+ns[aie]l\\w*|dilit|rada?|radu|radd")) return c("alarm", "cancel", q == null || q.hour < 0 ? "" : q.hour % 12 + ":" + (q.minute < 10 ? "0" : "") + q.minute); if (q == null && alarm && has1(r, "cup\\w*|toris\\w*|dikha\\w*|em\\w*|enu|kya|undi\\w*|unai\\w*|ide\\w*|he|hai|hain")) return c("alarm", "show", ""); if (q == null && wake && !alarm && w.length > 3 || q != null && q.span == 0 && q.hour < 0 && q.day < 0 && q.week == 0) return null; return c("alarm", q == null ? "" : q.toString(), "");
    }
    if (w.length < 4 && r.matches(" (?:subodayam|subodaya|subhodayam?|suprabat\\w*|suba prabatam?|gud (?:marning|maning|morning|mornin|marnig|ivning|aftarnun)) ")) return c("brief");
    boolean up = has1(r, l.equals("te") ? "penc\\w*|ekuv\\w*" : l.equals("kn") ? "jasti|jast|hec\\w*" : "bada\\w*|tej|jyada|jada"), down = has1(r, l.equals("te") ? "tagi\\w*|takuv\\w*" : l.equals("kn") ? "kadime|kadme|kam\\w*|tagis\\w*" : "kam|gata\\w*|dim[aei]"); if (has1(r, "br?ait\\w*|brigt\\w*|velugu|velutur\\w*|belaku|rosni|camak") && !has1(r, "tarc|tars") && (up || down) && w.length < 7) return c("bright", up ? "up" : "down");
    String topic = has1(r, "vatavaran\\w*|vedar|vether|havaman\\w*|mausam|mosam|mosum") ? "weather" : has1(r, "vartalu|vartal|varta|nyus|nyuj|sudi\\w*|varte\\w*|kh?aba?r\\w*|samacar\\w*") ? "news" : has1(r, "s[kc]or\\w*") && (w.length < 4 || has1(r, "[kc]riket|kirket|my?ac|ipl")) ? "score" : null; if (topic == null) return null;
    String place = ""; for (String x : w) { String z = rough(x); if (z.isEmpty() || Commands.is(z, TELL + "|vatavaran\\w*|vedar|vether|havaman\\w*|mausam|mosam|mosum|vartalu|vartal|varta|nyus|nyuj|sudi\\w*|varte\\w*|kh?aba?r\\w*|samacar\\w*|s[kc]or\\w*|[kc]riket|kirket|my?ac|ipl|telugu|kanada|hindi|repu|nale|kal")) continue; if (!place.isEmpty()) return null; place = x; }
    if (topic.equals("score")) return place.isEmpty() || Commands.is(rough(place), "india|indiya|barat|bharat|imgland|ingland|astreliya|austreliya|pakist[ha]\\w*|srilanka|nyujil\\w*|sautafrika") ? c("score", "") : null; if (topic.equals("news")) return place.isEmpty() ? c("news", "") : null; if (!place.isEmpty() && !own) return null; return c("weather", place.replaceFirst("(?<=[ರಳ])ಲ್ಲಿ$", "ು").replaceFirst("(?:‌?లో|‌?లోని|ನಲ್ಲಿ|ದಲ್ಲಿ|ಲ್ಲಿ)$", ""));
  }
  private static final Pattern LATER = Pattern.compile("(?i)\\b(?:snooze|snoo[sz]\\w*|later|more (?:minutes?|mins?|time)|(?:minutes?|mins?) more|after (?:some|a) (?:time|while)|not now|wait)\\b|స్నూజ్|తర్వాత|తరువాత|ఇంకో|మళ్ళీ|మళ్లీ|ಸ್ನೂಜ್|ಆಮೇಲೆ|ನಂತರ|ಇನ್ನೊಂದು|ಇನ್ನೂ|स्नूज़|स्नूज|बाद में|थोड़ी देर|और सोने|मिनट और|फिर से"), ENOUGH = Pattern.compile("(?i)\\b(?:stop\\w*|okay|ok|thanks?|thank you|turn (?:it )?off|switch (?:it )?off|dismiss|enough|quiet|silence|shut up|i(?:'m| am) (?:up|awake)|got it|done|cancel|close|fine|alright|yes)\\b|ఆపు|ఆపే|సరే|చాలు|లేచా|ఆఫ్|స్టాప్|ఓకే|ನಿಲ್ಲಿಸ|ಸಾಕು|ಸರಿ|ಆಫ್|ಸ್ಟಾಪ್|ಓಕೆ|ಎದ್ದ|बंद|रुक|रोक|ठीक|बस|उठ गय|ऑफ|ऑफ़|स्टॉप|ओके|हो गया");
  private static final Pattern I_SAID = Pattern.compile("(?:(?:no|nope|wrong|not that) )*(?:i (?:said|meant)|i(?: a)?m (?:saying|telling)|i told you) (?:to )?(.+)|(?:(?:కాదు|లేదు) ?)*(?:నేను )?(?:అన్నది|చెప్పింది|చెప్పినది|అడిగింది) (.+)|(?:(?:ಇಲ್ಲ|ಅಲ್ಲ) ?)*(?:ನಾನು )?(?:ಹೇಳಿದ್ದು|ಅಂದಿದ್ದು|ಅಂದದ್ದು|ಕೇಳಿದ್ದು) (.+)|(?:(?:नहीं|नही) ?)*(?:मैंने|मैने) (?:कहा|बोला|बोली)(?: था| थी)?(?: कि)? (.+)", Pattern.CASE_INSENSITIVE);
  /** "No, I said open the camera": the words that were meant, or null. */
  static String iSaid(String t) { Matcher m = I_SAID.matcher(t.trim()); if (!m.matches()) return null; for (int i = 1; i <= m.groupCount(); i++) if (m.group(i) != null) return m.group(i).trim().length() < 3 ? null : m.group(i).trim(); return null; }
  /** While something rings: 0 means stop it, more means ring again after so many seconds, -1 means you said something else. */
  static int bell(Collection<String> heard, int nap) {
    for (String x : heard) if (LATER.matcher(x).find()) { Matcher m = Pattern.compile("(\\d{1,3})").matcher(x); int n = m.find() ? Integer.parseInt(m.group(1)) : 0; When w = n > 0 ? null : When.find("in " + x.toLowerCase(Locale.ROOT).replaceAll("\\b(?:snooze|for|more|it|another|please)\\b", " ").replaceAll("\\s+", " ").trim()); if (n == 0 && w != null) n = (int) (w.span / 60); return n > 0 && n <= 180 ? n * 60 : nap; }
    for (String x : heard) if (x.split("\\s+").length < 6 && ENOUGH.matcher(x).find()) return 0; return -1;
  }
  private static final String[] KINDS = "telugu telugu,kanada kannada,hindi hindi,tamil tamil,tamila tamil,ing?lis english,malayalam malayalam,panjabi punjabi,punjabi punjabi,marati marathi,bakti devotional,bajan\\w* devotional,devotional devotional,mas mass,melodi melody,sad sad,lav love,prem love,prema love,romantik romantic,kot\\w* new,hosa new,naya new,nayi new,naye new,letest new,latest new,pata old,patavi old,hale old,haleya old,purana old,purane old,purani old,dans dance,dj dj,rap rap,rok rock,film movie,filmi movie,sinima movie,sinema movie".split(",");
  /** Kinds of songs in English, which finds the most: తెలుగు is "telugu songs". Null when it is a name. */
  static String kind(String what) { StringBuilder s = new StringBuilder(); for (String w : rough(what).split(" ")) { String as = null; for (String k : KINDS) { String[] p = k.split(" "); if (Commands.is(w, p[0])) { as = p[1]; break; } } if (as == null) return null; s.append(as).append(' '); } return s + "songs"; }
  private static boolean has1(String r, String re) { for (String x : r.trim().split(" ")) if (Commands.is(x, re)) return true; return false; }
  private static final String[] SPEAKER = {"v[ao]y?i?s|voice|gontu\\w*|svara\\w*|kant[ha]\\w*|avaj|dvani\\w*|dani\\w*", "cenj\\w*|cange|marc\\w*|bada?l\\w*|vere|inko|inkoka|bere|inondu|dusr[aei]|nay[aei]", "ama?yi\\w*|ada|adavari|stri|mahila|hudugi\\w*|henu|hengas\\w*|ladki\\w*|aurat\\w*|ledi\\w*|lady|fimel|female|garl|girl|v[ou]m[ae]n", "maga|magavari|aba?yi\\w*|purus\\w*|huduga|hudugan\\w*|gandu|gandas\\w*|ladk[ae]|admi|mard|mel|male|man|boy|jents?",
    "n[iu]|nikil|mi|nina|nima|nuvu|ninu|apn[aei]|tumhar[aei]|ter[aei]|ap|ki|ka|ke|ko|me|men|mein|lo|ali|nali|se|li|to|your|yor|yur|the|a|in|laga|tara|plij|plis|pliz|please|do|ce[ys]\\w*|mad\\w*|kar\\w*|pet\\w*|hak\\w*|lagao|lagado|matlad\\w*|mat[an]*d\\w*|bol\\w*|bat|kavali|beku|cahiye|naku|nanage|muje|ondu|oka|ek|iga|ipudu|ab"};
  /** "Change your voice" or "speak like a woman" in these languages: next, woman, man, or null. Every word has to fit. */
  private static String voice(String[] words) {
    boolean[] is = new boolean[5]; for (String x : words) { String r = rough(x); if (r.isEmpty()) continue; int k = 0; while (k < 5 && !r.matches(SPEAKER[k])) k++; if (k == 5) return null; is[k] = true; }
    return !is[0] || !is[1] && !is[2] && !is[3] ? null : is[2] ? "woman" : is[3] ? "man" : "next";
  }
  /** The song in "kesariya play cheyyi" or "प्ले तुम ही हो". Null when it may mean a video, a game or something on the screen. */
  static String song(String l, String t) {
    if (l.equals("en")) return null; String[] w = strip(t).split("\\s+"); int from = 0, to = w.length; if (w.length < 2) return null; // only the word "play" itself: "put" and "start" can also mean an alarm
    while (to > 1 && meaning(l, rough(w[to - 1])).matches("DO|FILL") && !rough(w[to - 1]).matches(PLAY)) to--; if (rough(w[0]).matches(PLAY)) { from = 1; to = w.length; } else if (rough(w[to - 1]).matches(PLAY)) to--; else return null;
    List<String> name = new ArrayList<>(); for (int i = from; i < to; i++) { String r = rough(w[i]); if (r.matches("vidiyo\\w*|yutyub\\w*|gem|gemu|sinima\\w*|muvi\\w*|pilm\\w*|film\\w*|modati\\w*|modal\\w*|pahl[aei]|rend\\w*|erad\\w*|dusr[aei]|rils?|stetas\\w*|idi|idu|adi|adu|yah|yeh|ye|vah|vo|isko|usko")) return null; if (!meaning(l, r).equals("MUSIC")) name.add(w[i]); }
    return !name.isEmpty() && name.size() < 7 ? String.join(" ", name) : null;
  }
  private static final String PLAY = "ple|pley|play";
  private static boolean has(Set<String> k, String x) { return k.contains(x); }
  private static boolean only(Set<String> k, String allowed) { return !k.isEmpty() && Arrays.asList(allowed.split(" ")).containsAll(k); }
  private static String[] c(String... a) { return a; }
  /** Takes "to" and "the" off the end of a name: రవికి is Ravi. */
  static String bare(String l, String t) { String r = latin(t).toLowerCase(Locale.ROOT); if (l.equals("te")) r = r.replaceAll("(?<=[a-z]{3})(?:kki|ki|ku|ni|nu)$", ""); else if (l.equals("kn")) r = r.replaceAll("(?<=[a-z]{2}a)ni?ge$", "").replaceAll("(?<=[a-z]{3})(?:annu|nnu|ge|kke)$", ""); return r.trim(); }

  /** 1 for a clear yes, -1 for a clear no, 0 for neither, in any of the four languages. */
  static int yes(String l, String text) {
    if (text.trim().isEmpty()) return 0; if (l.equals("en")) { String s = text.toLowerCase(Locale.ROOT); return Commands.yes(s) ? 1 : s.matches("(?:.* )?(?:no|not|don't|stop|cancel|wait|nope)\\b.*") ? -1 : 0; }
    String yes = l.equals("te") ? "avunu|avnu|ha|haa|sare|pampu|pampinc\\w*|pampey\\w*|pampandi|ce[ys]\\w*|kani\\w*" : l.equals("kn") ? "haudu|hudu|ha|sari|mad[ui]|madapa|kalis[ui]|kals[ui]" : "ha|han|haan|hanji|ji|tik|bej\\w*|karo|kar|do|bilkul|jarur", no = l.equals("te") ? "vadu|vadandi|kadu|ledu|ceyaku\\w*|pampaku\\w*|ap\\w*" : l.equals("kn") ? "beda|bedi|ila|madbeda|kalisbeda|nilis\\w*" : "nahi|nahin|mat|na|ruko|rehne|rahne";
    boolean good = false, all = true; for (String w : text.trim().split("\\s+")) { String r = rough(w); if (r.matches(no) || r.matches("no|nov|kansal|kyansal|stap|stop")) return -1; if (r.matches(yes) || r.matches("yes|es|yas|ok|oke")) good = true; else if (!meaning(l, r).equals("FILL") && !meaning(l, r).equals("BE")) all = false; }
    return good && all ? 1 : 0;
  }

  // ---- which language was it ----
  /** What one phrase was: the words, the language, and the command when it is a known one. */
  static final class Said { String lang = "en", text = ""; List<String[]> steps; final Map<String, String> all = new LinkedHashMap<>(); final List<String> near = new ArrayList<>(); boolean sure, called; }
  private static volatile Set<String> frame; private static volatile Collection<String> framed; private static volatile int frames; // the bones of the app names
  /** How much of a text consists of words we know, from 0 to 1. A recogniser for the wrong language writes nonsense or leaves words out. */
  static double fit(String l, String t, Collection<String> names) {
    int good = 0, sum = 0; Set<String> b = frame; if (names != framed || names.size() != frames) { b = new HashSet<>(); for (String n : names) for (String p : n.split("\\s+")) if (bones(p).length() > 1) b.add(bones(p)); frame = b; framed = names; frames = names.size(); }
    for (String w : t.trim().split("\\s+")) { String r = rough(w); int n = Math.max(1, r.length()); sum += n; if (r.isEmpty()) continue; if (l.equals("en") ? ENGLISH.contains(w.toLowerCase(Locale.ROOT)) || w.matches("\\d+") : !meaning(l, r).isEmpty() || USUAL.get(l).contains(r)) good += n; else if (b.contains(bones(w))) good += n; }
    return sum == 0 ? 0 : (double) good / sum;
  }
  private static String plain(String t) { return Commands.squash(rough(t)); }
  /** A first word that can only be the name, in a spelling WAKE does not know. */
  private static boolean named(String g) { if (wake(g) > 0) return true; String w = g.trim().split("\\s+")[0]; return Commands.like(plain(w), "nikil") >= 0.6; }
  /** What each recogniser heard after the name. Some write the name as other words, such as "technical" or నీకు, and what the others wrote after it tells how much of a sentence that is. called: Nikhil knows by the sound that the phrase starts with its name. */
  static Map<String, List<String>> after(Map<String, List<String>> heard, boolean called) {
    boolean yes = called; for (String l : heard.keySet()) if (!heard.get(l).isEmpty() && plain(heard.get(l).get(0)).matches("(?:gugu?a?l|gogle).{3,}")) for (String o : heard.keySet()) if (!o.equals(l) && !heard.get(o).isEmpty() && Commands.like(plain(less(heard.get(l).get(0), 1)), plain(heard.get(o).get(0))) >= 0.7) yes = true; // the name often comes out as "google"
    List<String> rest = new ArrayList<>(); for (List<String> l : heard.values()) for (int j = 0; j < l.size() && j < 3; j++) { String g = l.get(j); if (j == 0 && wake(g) > 0) yes = true; if (named(g)) rest.add(plain(wake(g) > 0 ? strip(g) : less(g, 1))); } if (!yes || rest.isEmpty()) { String core = core(heard); if (core != null) { yes = true; rest.add(core); } } if (!yes) return heard;
    Map<String, List<String>> out = new LinkedHashMap<>(); for (String l : heard.keySet()) { List<String> o = new ArrayList<>(); for (String g : heard.get(l)) {
      String t = strip(g); if (wake(g) == 0) { int n = g.trim().split("\\s+").length, k = 0; double top = -1; if (rest.isEmpty()) { String x = plain(less(g, 0).split("\\s+")[0]); k = Commands.like(x, "nikil") >= 0.5 || called && LIKE.matcher(x).matches() || x.matches("gugu?a?l|gogle") && (called || n > 2) ? 1 : 0; }
        else for (int i = 0; i <= Math.min(n, 2); i++) { String x = plain(less(g, i)); double v = 0; for (String r : rest) v = Math.max(v, r.isEmpty() && x.isEmpty() ? 1 : Commands.like(x, r)); if (v > top + (i == 0 ? 0 : 0.04)) { top = v; k = i; } } t = less(g, k); }
      if (!t.isEmpty() && !o.contains(t)) o.add(t); } if (!o.isEmpty()) out.put(l, o); }
    return out;
  }
  /** What the recognisers wrote instead of the name in front of a command, in tests with the user's voice. */
  private static final Pattern LIKE = Pattern.compile("(?:lit[ei]?l[ei]?|hotel|e?r?airtel|ertel|n[ei]k[iu]?|nikal|niklo?|te[ck]ni[ck]al|[ck]emi[ck]al|t[iy]pi[ck]al|gugu?a?l|dek[iu]e|lekin|e?akil|akele?|mi[kc]il|maikal|kati?l|ikada|ikd|ika|eke|[aei]t? ?v[ie]l|yu ?vil|ritel|[py]?en[ie]ke?l?)");
  /** The words without the name, also when it came out as another word. */
  static String bare(String t) { String x = strip(t).trim(); if (wake(t) > 0) return x; int k = x.indexOf(' '); return LIKE.matcher(plain(k < 0 ? x : x.substring(0, k))).matches() ? k < 0 ? "" : x.substring(k + 1) : x; }
  /** A command that needs nothing more, so what stands in front of it is no part of it. */
  private static boolean complete(String l, String t) { List<String[]> c = steps(l, t); if (c == null || c.size() != 1) return false; String[] s = c.get(0); return s[0].matches("play|media|volume|time|date|battery|home|back|torch|weather|news|score|scroll|recents|notifications|screenshot|lock|brief") && (s.length < 2 || s[1].isEmpty() || !s[0].equals("play")); }
  /** Nobody wrote the name, but there is a complete command, and others wrote one or two words in front of it on which no two languages agree: "little play song", ఇక్కడ ప్లే సాంగ్ and "play song". Those words were the name. */
  private static String core(Map<String, List<String>> heard) {
    for (String l : heard.keySet()) for (int j = 0; j < heard.get(l).size() && j < 3; j++) { String g = heard.get(l).get(j).trim(); int n = g.split("\\s+").length; for (int k = 1; k <= 2 && n - k > 1; k++) { String rest = less(g, k); if (LIKE.matcher(plain(g.substring(0, g.length() - rest.length()))).matches() && complete(l, rest)) return plain(rest); } }
    for (String l : heard.keySet()) for (int j = 0; j < heard.get(l).size() && j < 4; j++) {
      String g = heard.get(l).get(j), r = plain(g), b = joined(g); int n = g.trim().split("\\s+").length; if (n < 2 || n > 6) continue; List<String> odd = new ArrayList<>(); boolean first = false;
      for (String o : heard.keySet()) for (int i = 0; i < heard.get(o).size() && i < 4; i++) { String x = heard.get(o).get(i).trim(), y; int k = x.split("\\s+").length - n; if (k < 1 || k > 2) continue; y = less(x, k); if (Commands.like(plain(y), r) < .8 && Commands.like(joined(y), b) < .9) continue; first |= i == 0; odd.add(plain(x.substring(0, x.length() - y.length()))); }
      if (!first || odd.size() == 1 && j > 0) continue; int most = 0; for (String x : odd) { int c = 0; for (String y : odd) if (Commands.like(x, y) >= .6) c++; most = Math.max(most, c); } if (odd.size() > 1 && most > odd.size() / 2) continue; // they agree, so it was a word
      if (complete(l, g)) return r; }
    return null;
  }
  private static String less(String t, int k) { String[] w = t.trim().split("\\s+"); return k >= w.length ? "" : String.join(" ", Arrays.copyOfRange(w, k, w.length)); }
  /** The app that is meant, by its real name, or null. */
  private static final Map<String, String> CALLED = new HashMap<>(); private static Collection<String> calledIn; private static int calledOf; // the same few names are asked again and again while you talk
  static String app(String want, Collection<String> names) {
    synchronized (CALLED) { if (calledIn != names || calledOf != names.size() || CALLED.size() > 400) { CALLED.clear(); calledIn = names; calledOf = names.size(); } if (CALLED.containsKey(want)) return CALLED.get(want); }
    String a = Commands.best(want, names, 0.93); if (a == null) a = match(want, names); synchronized (CALLED) { if (calledIn == names) CALLED.put(want, a); } return a;
  }
  /** Chooses between what each recogniser heard. now: the language of the last request. */
  static Said choose(Map<String, List<String>> heard, String now, Collection<String> names) { return choose(heard, now, names, false); }
  static Said choose(Map<String, List<String>> all, String now, Collection<String> names, boolean called) {
    Map<String, List<String>> heard = hours(after(all, called));
    Said s = new Said(); double top = 0, best = -1, second = 0; Map<String, Double> score = new HashMap<>();
    for (String l : heard.keySet()) { List<String> h = heard.get(l); if (h.isEmpty() || h.get(0).trim().isEmpty()) continue; h = heard.put(l, better(l, h, names)) == null ? h : heard.get(l); String t = strip(h.get(0).trim()); s.all.put(l, t); boolean cmd = steps(l, t) != null; double f = cmd ? 1 : fit(l, t, names), v = Commands.squash(rough(t)).length() * (0.25 + 0.75 * f); score.put(l, v); top = Math.max(top, v); }
    for (String l : s.all.keySet()) { double v = score.get(l) + (l.equals(now) ? 1 : 0) + (l.equals("en") ? 0.5 : 0); if (v > best) { second = Math.max(second, best); best = v; s.lang = l; s.text = s.all.get(l); } else second = Math.max(second, v); }
    double win = -1; String en0 = s.all.get("en"); boolean clear = en0 != null && en0.trim().split("\\s+").length > 2 && steps("en", en0) == null && fit("en", en0, names) >= .8; // good English that is no command: then the others, who heard nearly the same, are not to make one of it
    for (String l : s.all.keySet()) if (score.get(l) >= 0.7 * top) { // a command only counts when no other language heard clearly more
      List<String> h = heard.get(l); String first = strip(h.get(0).trim()); int words = first.split("\\s+").length;
      for (int j = 0; j < h.size(); j++) { String t = strip(h.get(j).trim()); if (j > 0 && t.split("\\s+").length < words) continue; List<String[]> c = steps(l, t); if (c == null || clear && !l.equals("en") && own(l, t) == null && Commands.like(rough(en0), rough(t)) >= .5) continue; boolean lost = false; for (String[] x : c) if (x[0].equals("open")) { String a = app(x[1], names); if (a != null) x[1] = a.toLowerCase(Locale.ROOT); else lost = true; } if (lost && !l.equals("en")) continue; double v = score.get(l) - (lost ? 3 : 0) + (l.equals(now) ? 1 : 0) + (l.equals("en") && !t.toLowerCase(Locale.ROOT).matches(".* open(?: it| please| now)*") && Commands.steps(t) != null ? 2 : 0) - j * 0.1; if (v > win) { win = v; s.steps = c; s.lang = l; s.text = t; } break; }
    }
    if (s.steps != null && s.steps.size() == 1 && s.steps.get(0)[0].equals("open") && app(s.steps.get(0)[1], names) == null) { String[] a = rescue(heard, names); if (a != null) { s.steps = Collections.singletonList(c("open", a[1].toLowerCase(Locale.ROOT))); s.lang = a[0]; s.text = a[2]; } }
    if (s.steps == null && !s.lang.equals("en") && s.text.trim().split("\\s+").length > 2 && fit(s.lang, s.text, names) < .5) { String e = meant(s.text); if (e != null) { s.lang = "en"; s.text = e; } } // no command, but plain English: Claude gets it in English and answers in English
    s.sure = s.steps != null || best > second * 1.35 && !s.text.isEmpty() && fit(s.lang, s.text, names) >= 0.4; if (s.lang.equals("en") && s.steps != null && Commands.steps(s.text) == null) for (String l : new String[]{"hi", "te", "kn"}) if (parse(l, s.text) != null) { s.lang = l; break; }
    if (s.steps != null && !s.lang.equals("en")) { boolean own = !s.steps.get(0)[0].equals("voice") && own(s.lang, s.text) == null; String en = own || s.steps.get(0)[0].equals("voice") ? english(s.text) : null; if (en == null) { en = command(s.text); if (!own && !spoken(en)) en = null; } if (en != null) { List<String[]> c = Commands.steps(en); if (c != null && c.get(0)[0].equals(s.steps.get(0)[0])) { s.lang = "en"; s.text = en; if (!c.get(0)[0].equals("open")) s.steps = c; } } }
    if (s.steps != null) for (String[] c : s.steps) if (c[0].matches("play|songs") && c.length > 1 && !c[1].isEmpty()) c[1] = vote(c[1], s.lang, s.all); return s;
  }
  private static final Pattern TIME = Pattern.compile("(?<![\\d:.])(\\d{1,2})[:.](\\d{2})(?![\\d:.])"), LONE = Pattern.compile("(?<![\\d:.])(?<!\\d )(\\d{2})(?![\\d:.%])");
  /** One of them wrote "30 in the morning", another one 6:30: then only the hour was swallowed. */
  static Map<String, List<String>> hours(Map<String, List<String>> heard) {
    Map<String, String> full = new HashMap<>(); for (List<String> h : heard.values()) for (String x : h) for (Matcher m = TIME.matcher(x); m.find(); ) { String y = m.group(1) + ":" + m.group(2), old = full.get(m.group(2)); full.put(m.group(2), old == null || old.equals(y) ? y : "?"); }
    if (!full.isEmpty()) for (List<String> h : heard.values()) for (int i = 0; i < h.size(); i++) { String x = h.get(i); if (TIME.matcher(x).find()) continue; Matcher m = LONE.matcher(x); String y = m.find() ? full.get(m.group(1)) : null; if (y != null && !y.equals("?") && !m.group(1).equals("00")) h.set(i, x.substring(0, m.start()) + y + x.substring(m.end())); }
    return heard;
  }
  /** Somebody wrote "open site", but another one ಯೂಟ್ಯೂಬ್ ಓಪನ್ ಸೈನಿ: that has an app in it. Language, app and words, or null when there is none, or more than one. */
  private static String[] rescue(Map<String, List<String>> heard, Collection<String> names) {
    String[] found = null; for (String l : heard.keySet()) for (String t : heard.get(l)) { String[] w = t.trim().split("\\s+"); if (w.length > 5) continue; boolean open = false; for (String x : w) open |= rough(x).matches("op[ea]n|ofan|kol\\w{0,3}|ter[aiue]\\w{0,3}"); if (!open) continue;
      for (int i = 0; i < w.length; i++) for (int k = 1; k <= 2 && i + k <= w.length; k++) { String x = String.join(" ", Arrays.copyOfRange(w, i, i + k)); if (bones(x).length() < 3) continue; String a = app(x, names); if (a == null) continue; if (found != null && !found[1].equals(a)) return null; if (found == null) found = new String[]{l, a, t}; } }
    return found;
  }
  /** Is there an app with that name? */
  static boolean lost(List<String[]> steps, Collection<String> names) { if (steps != null) for (String[] c : steps) if (c[0].equals("open") && c.length > 1 && app(c[1], names) == null && Commands.best(c[1], names, .72) == null) return true; return false; }
  /** The first guess, unless it is nonsense and another one is not: "inke diwali mein little" was "increase the volume a little". */
  private static List<String> better(String l, List<String> h, Collection<String> names) {
    if (h.size() < 2 || steps(l, h.get(0)) != null) return h; double f = fit(l, h.get(0), names); if (f >= 0.7) return h; int n = plain(h.get(0)).length(); for (int j = 1; j < h.size(); j++) if (fit(l, h.get(j), names) > f + 0.3 && plain(h.get(j)).length() > n * 0.6) { List<String> o = new ArrayList<>(h); o.add(0, o.remove(j)); return o; } return h;
  }
  /** A name that one recogniser wrote in its own way while two others agree: కేసరిగా becomes Kesariya. */
  static String vote(String name, String l, Map<String, String> all) {
    String[] w = name.split("\\s+"); for (int i = 0; i < w.length; i++) { String b = bones(w[i]); if (b.length() < 3) continue; Map<String, Integer> n = new HashMap<>(); Map<String, String> as = new HashMap<>(); int same = 0;
      for (String k : all.keySet()) if (!k.equals(l)) { String best = null; double top = 0.6; for (String x : all.get(k).split("\\s+")) { double v = Commands.like(bones(x), b); if (v >= top) { top = v; best = x; } } if (best == null) continue; String c = bones(best); if (c.equals(b)) same++; else { n.merge(c, 1, Integer::sum); if (k.equals("en") || !as.containsKey(c)) as.put(c, best); } }
      for (String c : n.keySet()) if (n.get(c) > 1 && n.get(c) > same) w[i] = as.get(c); }
    return String.join(" ", w);
  }
  /** English also takes the other languages in English letters, such as "youtube kholo". */
  static List<String[]> steps(String l, String t) {
    if (l.equals("en")) { List<String[]> e = Commands.steps(t.toLowerCase(Locale.ROOT)); if (e != null) return e; for (String x : new String[]{"hi", "te", "kn"}) { String[] c = extra(x, t); if (c == null) c = more(x, t); if (c == null) c = More.other(x, t); if (c == null) c = parse(x, t); if (c == null) c = More.facts(x, t); if (c != null) return Collections.singletonList(c); } return null; }
    String[] c = own(l, t); if (c == null) { String e = english(t); if (e != null) c = Commands.parse(e); if (c == null && (e = command(t)) != null) { List<String[]> k = Commands.steps(e); if (k != null) return k; } } if (c == null) { String[] w = t.trim().split("\\s+"); if (w.length > 1 && w.length < 5 && rough(w[0]).matches("op[ea]n|lanc")) c = c("open", less(t, 1)); } if (c != null && c[0].equals("play") && c.length > 1 && rough(c[1]).matches("(?:(?:yu|vil|vud|kud|kyan|kan|ken|plij|plis|pliz|mi|e|da|di|de|sam|somthing) ?)+")) c = c("play", ""); return c == null ? null : Collections.singletonList(c); // ఓపెన్ యూట్యూబ్, the English order. यू विल प्ले सॉन्ग is "you will play song"
  }
  /** A command in that language itself, not English in its letters. */
  private static String[] own(String l, String t) { String[] c = Chat.exact(t); if (c == null) c = extra(l, t); if (c == null) c = more(l, t); if (c == null) c = More.other(l, t); if (c == null) c = Chat.order(t); if (c == null) c = parse(l, t); if (c == null) c = Chat.other(l, t); if (c == null) c = Chat.near(t); if (c == null) c = More.facts(l, t); return c; }
  private static final String[] FIXED = "go back|go home|scroll down|scroll up|swipe up|swipe down|next song|previous song|next video|play music|play some music|play the song|stop the music|pause the music|pause|volume up|volume down|turn up the volume|turn down the volume|mute|what time is it|what is the time|what is the date|battery|take a screenshot|screenshot|lock the phone|lock the screen|unlock|unlock the phone|unlock my phone|unlock my mobile|turn on the torch|turn off the torch|torch on|torch off|turn on the flashlight|turn off the flashlight|show notifications|open notifications|recent apps|change your voice|change the voice|stop|stop listening".split("\\|");
  /** An English command that only the other recognisers wrote down, in their own letters: गो बैक is "go back". */
  static String english(String t) {
    if (of(t).equals("en") || t.trim().split("\\s+").length > 6) return null; String b = joined(t), r = rough(t).replace(" ", ""), best = null; double top = 0;
    for (String x : FIXED) { double v = Commands.like(b, joined(x)), w = Commands.like(r, rough(x).replace(" ", "")); if ((v >= 0.85 && w >= 0.6 || v == 1 && w >= 0.5 && b.length() > 4) && v + w > top) { top = v + w; best = x; } } return best;
  }
  private static final Pattern FREE = Pattern.compile("(?:please |can you |could you )?(?:remind me (?:to|about)|search(?: for)?|play|call|message|open|google|find|text|navigate to)\\b.*");
  /** English that a recogniser for another language wrote in its own letters, word by word: प्ले द नेक्स्ट सॉन्ग is "play the next song". The most likely sentence first, then others, because a "touch" may also be a torch. Empty when a word is no English at all. After a beginning such as "remind me to call" any word may follow. */
  static List<String> inEnglish(String t) {
    String of = of(t); if (of.equals("en")) return Collections.emptyList(); String[] w = t.trim().split("\\s+"); if (w.length < 2 || w.length > 14) return Collections.emptyList(); List<List<String>> each = new ArrayList<>(); StringBuilder s = new StringBuilder(); double sum = 0, all = 0; int odd = 0, strange = 0;
    for (String x : w) {
      List<String> c = new ArrayList<>(); String r = rough(x), small = SMALL.get(r); double v = 0, n = Math.max(1, r.length()); List<Words.Found> l = Words.near(r); double like = l.isEmpty() ? 0 : l.get(0).like; if (x.matches("[a-zA-Z0-9:]+")) { c.add(x.toLowerCase(Locale.ROOT)); v = 1; }
      else { if (of.equals("hi") && r.matches("kal|hain?|men|ko|ka|ki|ke|kya|nahin?|aur|ye|vo|ta|ti|te|ab|bi|hi|pe|par") || of.equals("hi") && r.equals("se") && each.size() > 0 || small == null && (like < .85 && USUAL.get(of).contains(r) || like < .95 && native_(of, r))) { if (w.length > 5 && each.size() > 1 && ++strange < 2 && !r.equals("kal")) continue; return Collections.emptyList(); } // a word of that language: कल is tomorrow, not a call. In a long sentence one small word may be misheard: सेट एन अलार्म का 6:30
        boolean free = FREE.matcher(s).matches(); if (small != null) { c.add(small); v = 1; } v = Math.max(v, like); if (free && v < .84) { c.add(latin(x).toLowerCase(Locale.ROOT)); if (v < .78) { odd++; v = .85; } } for (Words.Found f : l) if (f.like >= Math.max(.78, v - .1) && !c.contains(f.word)) c.add(f.word); }
      if (c.isEmpty() || odd > (s.toString().matches("(?:please )?(?:call|message|open|text)\\b.*") ? 1 : 3)) return Collections.emptyList(); each.add(c); sum += v * n; all += n; s.append(s.length() > 0 ? " " : "").append(c.get(0));
    }
    if (sum / all < .86) return Collections.emptyList(); List<String> out = new ArrayList<>(); out.add(s.toString());
    for (int k = 1; k < 4 && out.size() < 9; k++) for (int i = 0; i < each.size() && out.size() < 9; i++) if (each.get(i).size() > k) { StringBuilder b = new StringBuilder(); for (int m = 0; m < each.size(); m++) b.append(m > 0 ? " " : "").append(each.get(m).get(m == i ? k : 0)); out.add(b.toString()); }
    return out;
  }
  /** Is it a word of that language itself, not an English one it borrowed? */
  private static boolean native_(String l, String r) { for (String[] x : WORDS.get(l)) if (Commands.is(r, x[1])) return true; return false; }
  /** Plain English in foreign letters, such as टेल मी अ जोक, or null. */
  static String meant(String t) {
    double sum = 0, all = 0; for (String x : t.trim().split("\\s+")) { String r = rough(x); double n = Math.max(1, r.length()), v = x.matches("[a-zA-Z0-9:]+") || SMALL.containsKey(r) ? 1 : 0; for (Words.Found f : Words.near(r)) v = Math.max(v, f.like); sum += v * n; all += n; } if (sum / all < .9) return null; List<String> l = inEnglish(t); return l.isEmpty() || !spoken(l.get(0)) ? null : l.get(0);
  }
  private static final Map<String, String> SAID = new HashMap<>(); // the same guesses come again and again while you talk
  /** The English command in these foreign letters, or null. */
  static String command(String t) {
    synchronized (SAID) { if (SAID.containsKey(t)) return SAID.get(t); if (SAID.size() > 600) SAID.clear(); } String best = null; for (String e : inEnglish(t)) if (Commands.steps(e) != null) { best = e; break; } synchronized (SAID) { SAID.put(t, best); } return best;
  }
  /** Is it English as people speak it, with its little words? యూట్యూబ్ ఓపెన్ could be any of the four languages. */
  private static boolean spoken(String e) { return e != null && e.matches(".*\\b(?:the|what|what's|is|for|me|my|in|to|a|an|of|how|please|you|some|this|that|off)\\b.*") && e.trim().indexOf(' ') > 0; }
  private static final Map<String, String> SMALL = new HashMap<>();
  static { for (String x : "et at,ten ten,d the,da the,di the,de the,ti the,ta the,e a,a a,en an,in in,on on,an on,of off,af off,tu to,far for,for for,is is,ij is,it it,mi me,mai my,ap up,and and,end and,at at,ov of,af of,dis this,yur your,yor your,u you,ar are,vat what,vats what's,no no,yes yes,go go,gou go,inkrij increase,inkris increase,inkrej increase,dikrij decrease,dikris decrease,ridyus reduce,redyus reduce,ridus reduce,litil little,lital little,letil little,litl little,braitnes brightness,brait bright,lait light,nait night,sel cell,cenj change,ples place,mai my,vis voice,vays voice".split(",")) { String[] p = x.split(" "); if (!SMALL.containsKey(p[0])) SMALL.put(p[0], p[1]); } }
  private static String joined(String t) { StringBuilder s = new StringBuilder(); for (String w : t.trim().split("\\s+")) s.append(bones(w)); return s.toString(); }

  /** A sentence that clearly goes on, such as "open youtube and" or రేపు ఉదయం 6 గంటలకు. */
  static boolean goesOn(String g) {
    String t = strip(g).toLowerCase(Locale.ROOT); if (t.isEmpty()) return false; String l = of(t), w = t.substring(t.lastIndexOf(' ') + 1);
    if (l.equals("en")) return w.matches("and|or|the|a|an|my|with|of|saying") && t.indexOf(' ') > 0 || w.matches("to|for|in|from|that|open|search|call|message|tell|send|then|at|about|play") && Commands.steps(t) == null || w.matches("some|any|good|nice|new|latest|your|his|her") && t.matches("(?:play|put|find|show|search|open|get|give|sing|read|i want|can you|please)\\b.*") && Commands.steps(t) == null || w.equals("on") && t.matches("(?:please |can you )?(?:search|play|find|look|open|show|watch)\\b.*") && !t.matches("play on|(?:.* )?(?:turn|switch|light|torch|wi ?fi|bluetooth) on") || alarm(t) && When.find(t) == null; // "a new song on" waits for YouTube
    return l.equals("te") ? w.matches("మరియు|చేసి|అని|ఒక|మంచి|ఏదైనా|ఏదో|కొత్త|నా|ఈ|ఆ|.{2,}(?:కు|కి|లో|తో|నుంచి|మీద)") : l.equals("kn") ? w.matches("ಮತ್ತು|ಅಂತ|ಒಂದು|ಒಂದ್|ಒಳ್ಳೆ|ಒಳ್ಳೆಯ|ಒಂದೊಳ್ಳೆ|ಯಾವುದಾದರೂ|ಯಾವ್ದಾದ್ರೂ|ಹೊಸ|ನನ್ನ|ಈ|ಆ|.{2,}(?:ಗೆ|ಕ್ಕೆ|ಲ್ಲಿ|ಜೊತೆ)") : w.matches("और|को|का|की|के|में|पर|कि|एक|से|बजे|कोई|अच्छा|अच्छी|अच्छे|नया|नई|नए|मेरा|मेरी|मेरे"); // "one good ..." waits for the song
  }
  private static boolean alarm(String t) { return t.matches("(?:set|put|keep|start|create|make|add)(?: (?:an?|the|my|one))? (?:alarm|timer|reminder)|remind me(?: to)?|wake me(?: up)?|alarm|timer"); }
  /** Half a sentence that is no request yet. It waits for the other half longer, so only the clear cases count. */
  static boolean half(String t) { String x = t.toLowerCase(Locale.ROOT); return alarm(x) || goesOn(x) && !x.matches("(?:what|who|where|which|why|how|when|is|are|do|does|did|can|could|will|was|were|whose)\\b.*") && !x.matches(".* (?:of|in|with|from|about|at)") && x.split("\\s+").length > 1; }

  // ---- answers ----
  static volatile boolean woman = true; // the voice that speaks now
  /** In Hindi a woman says कर रही हूँ of herself, not कर रहा हूँ. Telugu, Kannada and English make no difference. */
  static String her(String t) { return t.replace("ूँगा", "ूँगी").replace("रहा हूँ", "रही हूँ").replace("रुक गया", "रुक गई").replace("नहीं पाया", "नहीं पाई").replace("नहीं रखता", "नहीं रखती").replace("सब भूल गया", "सब भूल गई"); }
  /** A few words to try a voice with. */
  static final String[] HELLO = {"Hi, I'm Nikhil. Tell me, what can I do for you?", "హాయ్, నేను నిఖిల్. చెప్పండి, మీకు ఏం చేసి పెట్టాలి?", "ಹಾಯ್, ನಾನು ನಿಖಿಲ್. ಹೇಳಿ, ನಿಮಗೆ ಏನು ಮಾಡಿಕೊಡಲಿ?", "हाय, मैं निखिल हूँ। बताइए, आपके लिए क्या करना है?"};
  private static final String[][] SAY = {
    {"Delete all (\\d+) alarms\\? Yes or no\\?", "$1 అలారాలు తీసేయనా? అవునా, వద్దా?", "$1 ಅಲಾರಂ ತೆಗೀಲಾ? ಹೌದಾ, ಬೇಡವಾ?", "$1 अलार्म हटा दूँ? हाँ या नहीं?"},
    {"Delete all (\\d+) timers\\? Yes or no\\?", "$1 టైమర్లు ఆపేయనా? అవునా, వద్దా?", "$1 ಟೈಮರ್ ನಿಲ್ಲಿಸಲಾ? ಹೌದಾ, ಬೇಡವಾ?", "$1 टाइमर रद्द करूँ? हाँ या नहीं?"},
    {"Delete all (\\d+) reminders\\? Yes or no\\?", "$1 రిమైండర్లు తీసేయనా? అవునా, వద్దా?", "$1 ರಿಮೈಂಡರ್ ತೆಗೀಲಾ? ಹೌದಾ, ಬೇಡವಾ?", "$1 रिमाइंडर हटा दूँ? हाँ या नहीं?"},
    {"Clear your (.+)\\? Yes or no\\?", "లిస్ట్ మొత్తం తీసేయనా? అవునా, వద్దా?", "ಲಿಸ್ಟ್ ಪೂರ್ತಿ ತೆಗೀಲಾ? ಹೌದಾ, ಬೇಡವಾ?", "पूरी लिस्ट हटा दूँ? हाँ या नहीं?"},
    {"Reply to (.+?) on (.+?): (.+)\\? Yes or no\\?", "$1 కి $2 లో రిప్లై: $3. పంపనా? అవునా, వద్దా?", "$1 ಗೆ $2 ನಲ್ಲಿ ರಿಪ್ಲೈ: $3. ಕಳಿಸಲಾ? ಹೌದಾ, ಬೇಡವಾ?", "$1 को $2 पर जवाब: $3. भेज दूँ? हाँ या नहीं?"},
    {"Nobody is calling right now\\.", "ఇప్పుడు ఎవరూ కాల్ చేయడం లేదు.", "ಈಗ ಯಾರೂ ಕಾಲ್ ಮಾಡ್ತಿಲ್ಲ.", "अभी कोई कॉल नहीं कर रहा।"},
    {"I don't keep passwords, codes or long numbers\\.", "పాస్‌వర్డ్‌లు, కోడ్‌లు నేను దాచను.", "ಪಾಸ್‌ವರ್ಡ್, ಕೋಡ್ ನಾನು ಇಟ್ಟುಕೊಳ್ಳಲ್ಲ.", "मैं पासवर्ड, कोड या लंबे नंबर नहीं रखता।"},
    {"Nikhil is ready\\.", "నిఖిల్ సిద్ధంగా ఉంది.", "ನಿಖಿಲ್ ಸಿದ್ಧವಾಗಿದೆ.", "निखिल तैयार है।"},
    {"Okay\\. Say Nikhil when you need me\\.", "సరే. కావాలంటే నిఖిల్ అని పిలవండి.", "ಸರಿ. ಬೇಕಾದಾಗ ನಿಖಿಲ್ ಅಂತ ಕರೆಯಿರಿ.", "ठीक है। ज़रूरत हो तो निखिल बोलिए।"},
    {"I couldn't reach my brain\\..*", "క్లాడ్‌ని చేరుకోలేకపోయాను. మళ్ళీ చెప్పండి.", "ಕ್ಲಾಡ್ ಸಿಗಲಿಲ್ಲ. ಮತ್ತೊಮ್ಮೆ ಹೇಳಿ.", "क्लॉड से जुड़ नहीं पाया। फिर से बोलिए।"},
    {"Something went wrong with that\\.", "ఏదో తప్పు జరిగింది. మళ్ళీ చెప్పండి.", "ಏನೋ ತಪ್ಪಾಯಿತು. ಮತ್ತೊಮ್ಮೆ ಹೇಳಿ.", "कुछ गड़बड़ हो गई। फिर से बोलिए।"},
    {"Claude (?:didn't answer|is taking too long)\\..*", "క్లాడ్ నుంచి జవాబు రాలేదు. మళ్ళీ అడగండి.", "ಕ್ಲಾಡ್‌ನಿಂದ ಉತ್ತರ ಬರಲಿಲ್ಲ. ಮತ್ತೊಮ್ಮೆ ಕೇಳಿ.", "क्लॉड से जवाब नहीं आया। फिर से पूछिए।"},
    {"Claude isn't running on your phone\\..*", "క్లాడ్ నడవడం లేదు. ఒకసారి Termux ఓపెన్ చేసి మళ్ళీ అడగండి.", "ಕ್ಲಾಡ್ ಓಡುತ್ತಿಲ್ಲ. ಒಮ್ಮೆ Termux ಓಪನ್ ಮಾಡಿ, ಮತ್ತೆ ಕೇಳಿ.", "क्लॉड चल नहीं रहा। एक बार Termux खोलिए, फिर पूछिए।"},
    {"Your Claude subscription has reached its limit for now\\.", "మీ క్లాడ్ పరిమితి ఇప్పటికి అయిపోయింది.", "ನಿಮ್ಮ ಕ್ಲಾಡ್ ಮಿತಿ ಈಗ ಮುಗಿದಿದೆ.", "आपकी क्लॉड की सीमा अभी पूरी हो गई है।"},
    {"I opened ViTune, but the song didn't start\\..*", "ViTune ఓపెన్ చేశాను, కానీ పాట మొదలవ్వలేదు. ఇంటర్నెట్ చూడండి.", "ViTune ಓಪನ್ ಮಾಡಿದೆ, ಆದರೆ ಹಾಡು ಶುರುವಾಗಲಿಲ್ಲ. ಇಂಟರ್ನೆಟ್ ನೋಡಿ.", "ViTune खोला, पर गाना शुरू नहीं हुआ। इंटरनेट देख लीजिए।"},
    {"It's (\\d+:\\d+) [AP]M", "టైమ్ $1 అయింది.", "ಸಮಯ $1 ಆಗಿದೆ.", "अभी $1 हुए हैं।"},
    {"Your battery is at (\\d+) percent\\.", "బ్యాటరీ $1 శాతం ఉంది.", "ಬ್ಯಾಟರಿ $1 ಪರ್ಸೆಂಟ್ ಇದೆ.", "बैटरी $1 प्रतिशत है।"},
    {"(.+) is a payment or banking app, so I leave that to you\\.", "$1 పేమెంట్ లేదా బ్యాంక్ యాప్, అది మీరే ఓపెన్ చేయండి.", "$1 ಪೇಮೆಂಟ್ ಅಥವಾ ಬ್ಯಾಂಕ್ ಆಪ್, ಅದನ್ನು ನೀವೇ ಓಪನ್ ಮಾಡಿ.", "$1 पेमेंट या बैंक का ऐप है, उसे आप खुद खोलिए।"},
    {"Call (.+)\\? Yes or no\\?", "$1 కి కాల్ చేయనా? అవునా, వద్దా?", "$1 ಗೆ ಕಾಲ್ ಮಾಡಲಾ? ಹೌದಾ, ಬೇಡವಾ?", "$1 को कॉल करूँ? हाँ या नहीं?"},
    {"Okay, I won't call\\.", "సరే, కాల్ చేయను.", "ಸರಿ, ಕಾಲ್ ಮಾಡಲ್ಲ.", "ठीक है, कॉल नहीं करूँगा।"},
    {"Calling (.+)\\.", "$1 కి కాల్ చేస్తున్నాను.", "$1 ಗೆ ಕಾಲ್ ಮಾಡ್ತಿದ್ದೀನಿ.", "$1 को कॉल कर रहा हूँ।"},
    {"What should I say to (.+)\\?", "$1 కి ఏమి చెప్పాలి?", "$1 ಗೆ ಏನು ಹೇಳಲಿ?", "$1 को क्या कहूँ?"},
    {"I didn't hear a message, so I stopped\\.", "మెసేజ్ వినపడలేదు, అందుకే ఆపేశాను.", "ಮೆಸೇಜ್ ಕೇಳಿಸಲಿಲ್ಲ, ಹಾಗಾಗಿ ನಿಲ್ಲಿಸಿದೆ.", "मैसेज सुनाई नहीं दिया, इसलिए रुक गया।"},
    {"Send (.+?) (on WhatsApp|by SMS): (.+)\\? Yes or no\\?", "$1 కి ఇది పంపనా: $3. అవునా, వద్దా?", "$1 ಗೆ ಇದನ್ನು ಕಳಿಸಲಾ: $3. ಹೌದಾ, ಬೇಡವಾ?", "$1 को यह भेजूँ: $3. हाँ या नहीं?"},
    {"Okay, I won't send it\\.", "సరే, పంపను.", "ಸರಿ, ಕಳಿಸಲ್ಲ.", "ठीक है, नहीं भेजूँगा।"},
    {"Sent to (.+)\\.", "$1 కి పంపాను.", "$1 ಗೆ ಕಳಿಸಿದೆ.", "$1 को भेज दिया।"},
    {"I pressed send, but please check that it went\\.", "పంపాను, కానీ వెళ్ళిందో లేదో ఒకసారి చూడండి.", "ಕಳಿಸಿದೆ, ಆದರೆ ಹೋಗಿದೆಯಾ ಅಂತ ಒಮ್ಮೆ ನೋಡಿ.", "भेज दिया, पर एक बार देख लीजिए कि गया या नहीं।"},
    {".*didn't show the send button, so nothing was sent\\.", "సెండ్ బటన్ రాలేదు, కాబట్టి ఏమీ పంపలేదు.", "ಸೆಂಡ್ ಬಟನ್ ಬರಲಿಲ್ಲ, ಏನೂ ಕಳಿಸಿಲ್ಲ.", "भेजने का बटन नहीं आया, इसलिए कुछ नहीं भेजा।"},
    {"Tap (.+)\\? Yes or no\\?", "$1 నొక్కనా? అవునా, వద్దా?", "$1 ಒತ್ತಲಾ? ಹೌದಾ, ಬೇಡವಾ?", "$1 दबाऊँ? हाँ या नहीं?"},
    {"Press enter to send\\? Yes or no\\?", "పంపనా? అవునా, వద్దా?", "ಕಳಿಸಲಾ? ಹೌದಾ, ಬೇಡವಾ?", "भेज दूँ? हाँ या नहीं?"},
    {"Okay, I (?:won't|stopped there)\\.", "సరే, ఆపేశాను.", "ಸರಿ, ನಿಲ್ಲಿಸಿದೆ.", "ठीक है, रुक गया।"},
    {"Say Nikhil after each beep, .*", "ప్రతి బీప్ తర్వాత నిఖిల్ అని ఐదు సార్లు చెప్పండి, మీరు ఎప్పుడూ పిలిచేలా.", "ಪ್ರತಿ ಬೀಪ್ ಆದ ಮೇಲೆ ನಿಖಿಲ್ ಅಂತ ಐದು ಸಲ ಹೇಳಿ, ನೀವು ಯಾವಾಗಲೂ ಕರೆಯುವ ಹಾಗೆ.", "हर बीप के बाद पाँच बार निखिल बोलिए, जैसे आप हमेशा बुलाते हैं।"},
    {"Got it\\. I know how you say Nikhil\\.", "సరే, మీరు నిఖిల్ అని ఎలా పిలుస్తారో ఇప్పుడు నాకు తెలుసు.", "ಸರಿ, ನೀವು ನಿಖಿಲ್ ಅಂತ ಹೇಗೆ ಕರೆಯುತ್ತೀರಿ ಅಂತ ಈಗ ನನಗೆ ಗೊತ್ತು.", "ठीक है, अब मुझे पता है आप निखिल कैसे बोलते हैं।"},
    {"I couldn't hear that clearly\\. .*", "సరిగ్గా వినిపించలేదు. కొంచెం దగ్గరగా మళ్ళీ ప్రయత్నించండి.", "ಸರಿಯಾಗಿ ಕೇಳಿಸಲಿಲ್ಲ. ಸ್ವಲ್ಪ ಹತ್ತಿರದಿಂದ ಮತ್ತೆ ಪ್ರಯತ್ನಿಸಿ.", "ठीक से सुनाई नहीं दिया। थोड़ा पास से फिर कोशिश कीजिए।"},
    {"That sounded different each time\\. .*", "ప్రతిసారి వేరేగా వినిపించింది. దయచేసి మళ్ళీ ప్రయత్నించండి.", "ಪ್ರತಿ ಸಲ ಬೇರೆ ಬೇರೆ ಥರ ಕೇಳಿಸಿತು. ದಯವಿಟ್ಟು ಮತ್ತೆ ಪ್ರಯತ್ನಿಸಿ.", "हर बार अलग सुनाई दिया। कृपया एक बार फिर कोशिश कीजिए।"},
    {"Please unlock your phone\\.", "ఫోన్ అన్‌లాక్ చేయండి.", "ಫೋನ್ ಅನ್‌ಲಾಕ್ ಮಾಡಿ.", "फ़ोन अनलॉक कीजिए।"},
    {"Okay, your phone is still locked\\.", "సరే, ఫోన్ ఇంకా లాక్‌లోనే ఉంది.", "ಸರಿ, ಫೋನ್ ಇನ್ನೂ ಲಾಕ್ ಆಗಿದೆ.", "ठीक है, फ़ोन अभी भी लॉक है।"},
    {"Your phone is already unlocked\\.", "ఫోన్ ఇప్పటికే అన్‌లాక్‌లో ఉంది.", "ಫೋನ್ ಈಗಾಗಲೇ ಅನ್‌ಲಾಕ್ ಆಗಿದೆ.", "फ़ोन पहले से अनलॉक है।"},
    {"Please unlock your phone first\\.", "ముందు ఫోన్ అన్‌లాక్ చేయండి.", "ಮೊದಲು ಫೋನ್ ಅನ್‌ಲಾಕ್ ಮಾಡಿ.", "पहले फ़ोन अनलॉक कीजिए।"},
    {"Screen control is off\\..*", "స్క్రీన్ కంట్రోల్ ఆఫ్‌లో ఉంది. నిఖిల్ యాప్‌లో ఆన్ చేయండి.", "ಸ್ಕ್ರೀನ್ ಕಂಟ್ರೋಲ್ ಆಫ್ ಆಗಿದೆ. ನಿಖಿಲ್ ಆಪ್‌ನಲ್ಲಿ ಆನ್ ಮಾಡಿ.", "स्क्रीन कंट्रोल बंद है। निखिल ऐप में चालू कीजिए।"},
    {"Your phone switches off screen control in .*", "సెట్టింగ్స్, ప్లే స్టోర్, Termux లో ఫోన్ నన్ను ఆపేస్తుంది. బయటకు వచ్చి మళ్ళీ అడగండి.", "ಸೆಟ್ಟಿಂಗ್ಸ್, ಪ್ಲೇ ಸ್ಟೋರ್, Termux ನಲ್ಲಿ ಫೋನ್ ನನ್ನನ್ನು ನಿಲ್ಲಿಸುತ್ತೆ. ಹೊರಗೆ ಬಂದು ಮತ್ತೆ ಕೇಳಿ.", "सेटिंग्स, प्ले स्टोर और Termux में फ़ोन मुझे रोक देता है। बाहर आकर फिर पूछिए।"},
    {"I'll remember that\\.", "గుర్తుపెట్టుకుంటాను.", "ನೆನಪಿಟ್ಟುಕೊಳ್ತೀನಿ.", "याद रखूँगा।"},
    {"I've forgotten everything .*", "మీరు గుర్తుపెట్టుకోమన్నవన్నీ మర్చిపోయాను.", "ನೆನಪಿಟ್ಟುಕೊಂಡಿದ್ದನ್ನೆಲ್ಲಾ ಮರೆತಿದ್ದೇನೆ.", "जो याद रखने को कहा था, सब भूल गया।"},
    {"I don't keep passwords, codes or long numbers\\.", "పాస్‌వర్డ్‌లు, కోడ్‌లు నేను గుర్తుపెట్టుకోను.", "ಪಾಸ್‌ವರ್ಡ್, ಕೋಡ್‌ಗಳನ್ನು ನಾನು ಇಟ್ಟುಕೊಳ್ಳಲ್ಲ.", "मैं पासवर्ड या कोड याद नहीं रखता।"},
    {"Which city are you in\\?", "మీరు ఏ ఊరిలో ఉన్నారు?", "ನೀವು ಯಾವ ಊರಲ್ಲಿ ಇದ್ದೀರಿ?", "आप किस शहर में हैं?"},
    {"In (.+) it's (-?\\d+) degrees and .+\\. Tomorrow, (-?\\d+) to (-?\\d+) degrees with a (\\d+) percent chance of rain\\.", "$1 లో ఇప్పుడు $2 డిగ్రీలు. రేపు $3 నుంచి $4 డిగ్రీలు, వాన పడే అవకాశం $5 శాతం.", "$1 ನಲ್ಲಿ ಈಗ $2 ಡಿಗ್ರಿ. ನಾಳೆ $3 ರಿಂದ $4 ಡಿಗ್ರಿ, ಮಳೆ ಬರುವ ಸಾಧ್ಯತೆ $5 ಪರ್ಸೆಂಟ್.", "$1 में अभी $2 डिग्री है। कल $3 से $4 डिग्री, बारिश की संभावना $5 प्रतिशत।"},
    {"You have (\\d+) contacts called (.+)\\. Say the full name\\.", "$2 పేరుతో $1 కాంటాక్ట్స్ ఉన్నాయి. పూర్తి పేరు చెప్పండి.", "$2 ಹೆಸರಿನಲ್ಲಿ $1 ಕಾಂಟ್ಯಾಕ್ಟ್ಸ್ ಇವೆ. ಪೂರ್ತಿ ಹೆಸರು ಹೇಳಿ.", "$2 नाम के $1 कॉन्टैक्ट हैं। पूरा नाम बोलिए।"},
    {"(.+) has more than one number, so please choose it yourself\\.", "$1 కి ఒకటి కంటే ఎక్కువ నంబర్లు ఉన్నాయి, మీరే ఎంచుకోండి.", "$1 ಗೆ ಒಂದಕ್ಕಿಂತ ಹೆಚ್ಚು ನಂಬರ್ ಇದೆ, ನೀವೇ ಆರಿಸಿ.", "$1 के एक से ज़्यादा नंबर हैं, आप खुद चुनिए।"},
    {"I heard (.+), but that's not in your contacts\\.", "$1 అని వినిపించింది, కానీ అది మీ కాంటాక్ట్స్‌లో లేదు.", "$1 ಅಂತ ಕೇಳಿಸಿತು, ಆದರೆ ಅದು ನಿಮ್ಮ ಕಾಂಟ್ಯಾಕ್ಟ್ಸ್‌ನಲ್ಲಿ ಇಲ್ಲ.", "$1 सुनाई दिया, पर वह आपके कॉन्टैक्ट में नहीं है।"},
    {"Setting an alarm for (.+)\\.", "$1 కి అలారం పెడుతున్నాను.", "$1 ಗೆ ಅಲಾರಂ ಇಡ್ತಿದ್ದೀನಿ.", "$1 का अलार्म लगा रहा हूँ।"},
    {"Opening a (\\d+) minute timer\\.", "$1 నిమిషాల టైమర్ పెడుతున్నాను.", "$1 ನಿಮಿಷದ ಟೈಮರ್ ಇಡ್ತಿದ್ದೀನಿ.", "$1 मिनट का टाइमर लगा रहा हूँ।"},
    {"That's as far as I got\\..*", "ఇంతవరకు చేశాను. కొనసాగించమంటే చెప్పండి.", "ಇಲ್ಲಿಯವರೆಗೆ ಮಾಡಿದೆ. ಮುಂದುವರಿಸಲು ಹೇಳಿ.", "यहाँ तक हो गया। आगे करना हो तो बोलिए।"},
  };
  /** Nikhil's own fixed sentences in your language. Anything else stays as it is. */
  static String say(String l, String t) {
    int k = Arrays.asList(ALL).indexOf(l); if (k < 1 || !of(t).equals("en")) return t;
    for (String[] x : SAY) { Matcher m = Pattern.compile(x[0], Pattern.DOTALL).matcher(t); if (m.matches()) return m.replaceFirst(l.equals("hi") && woman ? her(x[k]) : x[k]); } return t;
  }
}
