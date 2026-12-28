package com.jarvis.phone;
import java.util.*;
import java.util.regex.*;

/** English, Telugu, Kannada and Hindi: which one was spoken, what a short command in it means, and how to answer in it. Plain Java, so it can be tested on the PC. */
final class Tongue {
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
  static String rough(String s) {
    s = latin(s).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]", " ").replaceAll("\\bcall\\b", "kol").replace("chh", "c").replace("ch", "c").replace("sh", "s").replace("ph", "f").replace("th", "t").replaceAll("([gjdb])h", "$1").replace("ee", "i").replace("oo", "u").replace('w', 'v').replace('z', 'j').replace("ck", "k").replace('q', 'k');
    return s.replaceAll("([a-z])\\1+", "$1").replaceAll("\\s+", " ").trim();
  }
  /** Only the sounds that carry a name, the same for YouTube and యూట్యూబ్. */
  static String bones(String s) {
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
    lang("te", "AND=cesi|terici|terci|peti|veli|mariyu|taruvata;DO=ce[ys]\\w*;OPEN=ter\\w+;PLAY=pet\\w*|vey\\w*|vinipin\\w*;STOP=ap|ap[ue]\\w*|apandi|agu|agandi|nilip\\w*;ENOUGH=calu|vadu;NEXT=tarvat\\w*|taruvat\\w*;PREV=munupati|mundu|mundati|venakati;MUSIC=pata|patalu|patanu|patani|patalni;UP=penc\\w*|ekuv\\w*;DOWN=tagi\\w*|takuv\\w*;ABOVE=pai|paiki|paina;BELOW=kind\\w*"
        + ";TIME=samay\\w*|gantal?\\w*;WHAT=enta\\w*|eni|em|enti|emiti|e|cepu|cepandi;BE=ayindi|aindi|avutondi|avutundi|undi|undo|unadi;TODAY=iroju|ivala|ivalti|nedu;DATE=tedi|tariku;DAY=roju|varam;GO=velu|velipo|velandi|po|ra;BACK=venak\\w*;SHOW=cupin\\w*|cupu;OFF=arp\\w*;TAKE=tiyi|tiy|tisuko|tiyandi;CALL=k[ao]l|fon;VOLUME=sabdam;IN=lo|loni|loki"
        + ";FILL=oka|okati|koncem|koncam|na|naku|ma|maku|nuvu|ipudu|iga|ika|anna|i|konni|edaina|manci|ni|nu|ki|ku|sare|di",
        "nenu miru idi adi ekada epudu enduku ela evaru unna unnaru unnadi kavali kani lekunda gurinci cepandi cudu caduvu rayi pampu pampincu mesej vatsap yutyub pilu nundi varaku repu ninna nuvvu niku miku mana vadu ledu avunu kadu dayacesi vidiyo foto serc ceyava cestava istava telusa anukuntuna",
        "మొదటి రెండో మూడో చివరి రేపు నిన్న మొన్న ఎల్లుండి ఉదయం పొద్దున సాయంత్రం రాత్రి మధ్యాహ్నం వర్షం వాన ఎండ చలి వాతావరణం పడుతుందా పడుతుంది వస్తుందా వస్తుంది వస్తాడు వస్తారా వచ్చింది వచ్చాడు వచ్చారు రావాలి వెళ్ళాలి వెళ్ళు వెళ్తున్నాను ఉంటుంది ఉంటుందా ఉందా ఉన్నారా ఉన్నావా చేయాలి చేసి చేస్తావా చేస్తుంది చేశాడు చేసాను చెప్పు చెప్పండి చెప్పాలి చూపించు చూడు చూడాలి చూసి అడుగు తెలుసా తెలియదు అంటే అంటున్నారు అని అయితే అయ్యింది కాబట్టి కూడా మాత్రమే చాలా కొత్త పాత పెద్ద చిన్న మంచి బాగుంది బాగా ఎలా ఎంత ఎవరు ఎవరికి ఎక్కడ ఎక్కడికి ఎప్పుడు ఎందుకు ఏమిటి ఏది ఏంటి ఏమైంది నాకు నీకు మీకు అతనికి ఆమెకు వాళ్ళు వాళ్ళకి అమ్మ అమ్మకి నాన్న నాన్నకి అన్న అక్క తమ్ముడు చెల్లి భార్య భర్త ఇల్లు ఇంటికి ఇంట్లో ఆఫీస్ పని డబ్బు డబ్బులు ధర రేటు బంగారం సినిమా పాట వార్తలు పేరు నంబర్ తర్వాత ముందు పక్కన దగ్గర దూరం దారి ఊరు హైదరాబాద్ హైదరాబాద్‌లో బెంగళూరు విజయవాడ భారత్ క్రికెట్ మ్యాచ్ స్కోర్ గెలిచారు ప్రధానమంత్రి ముఖ్యమంత్రి భోజనం అన్నం నీళ్ళు కాఫీ వంట గుర్తు గుర్తుచేయి అలారం నిమిషాలు నిమిషాల గంటలు గంటలకు రోజులు ఒకటి రెండు మూడు నాలుగు ఐదు ఆరు ఏడు ఎనిమిది తొమ్మిది పది ఫోన్ కాల్ మెసేజ్ పంపు పంపించు నువ్వు చేస్తున్నావు చేస్తున్నారు ఆపు పెట్టు తీసుకో కావాలి వద్దు లేదు అవును");
    lang("kn", "AND=matu|mate|teredu|nantara;DO=mad\\w*;OPEN=tere\\w*|tege\\w*|tegi\\w*;PLAY=hak\\w*|nudis\\w*|kelis\\w*;STOP=nilis\\w*|nils\\w*|nilu|band;ENOUGH=saku|beda;NEXT=mundin\\w*|munde;PREV=hindin\\w*;MUSIC=hadu|hadugalu|hadanu|hadugalanu|sangita;UP=jasti|jast|hec\\w*|jor\\w*;DOWN=kadime|kadme|kami|kam|tagis\\w*;ABOVE=mele|melak\\w*|melge;BELOW=kelag\\w*|kelak\\w*"
        + ";TIME=samay\\w*|gante;WHAT=est\\w*|enu|en|yav\\w*|helu|heli;BE=ide|aytu|ayitu|agide|untu;TODAY=ivat\\w*|ivot\\w*|indu|indina;DATE=dinank\\w*|tarik\\w*;DAY=dina|vara;GO=hogu|hogi|hogona|ba;BACK=hinde|hindak\\w*|vapas\\w*;SHOW=toris\\w*;ON=hac\\w*;OFF=aris\\w*;CALL=k[ao]l|fon;VOLUME=sabda|dvani|vayu|valum;IN=ali|nali|olage"
        + ";FILL=ondu|svalpa|nana|nanage|nange|iga|dayavitu|guru|anna|ri|a|i|kelavu|yavudadru|oleya|sari",
        "nanu ninu nivu idu adu avaru yaru yake hege eli yavaga beku bekagide ila idare illa haudu nodu odu bare kalisu kalsu mesej vatsap yutyub inda tanaka nale nine namage nimage bage gotu gota madtira kodu heltira vidiyo foto serc",
        "ಮೊದಲ ಮೊದಲನೇ ಎರಡನೇ ಮೂರನೇ ಕೊನೆಯ ನಾಳೆ ನಿನ್ನೆ ಮೊನ್ನೆ ನಾಡಿದ್ದು ಬೆಳಿಗ್ಗೆ ಬೆಳಗ್ಗೆ ಸಂಜೆ ರಾತ್ರಿ ಮಧ್ಯಾಹ್ನ ಮಳೆ ಬಿಸಿಲು ಚಳಿ ಹವಾಮಾನ ಬರುತ್ತಾ ಬರುತ್ತೆ ಬರುತ್ತದೆ ಬಂತು ಬಂದ ಬಂದರು ಬರಬೇಕು ಹೋಗಬೇಕು ಹೋಗುತ್ತೇನೆ ಇದೆಯಾ ಇದ್ದಾರಾ ಇದೆ ಇಲ್ಲ ಇರುತ್ತೆ ಮಾಡಬೇಕು ಮಾಡ್ತೀಯಾ ಮಾಡಿದ ಮಾಡುತ್ತಿದ್ದೀಯಾ ಮಾಡುತ್ತಿದ್ದೀರಾ ಹೇಳು ಹೇಳಿ ಹೇಳಬೇಕು ತೋರಿಸು ನೋಡಬೇಕು ಕೇಳು ಗೊತ್ತಾ ಗೊತ್ತಿಲ್ಲ ಅಂದ್ರೆ ಅಂತ ಆದರೆ ಆಯ್ತು ಕೂಡ ಮಾತ್ರ ತುಂಬಾ ಹೊಸ ಹಳೆಯ ದೊಡ್ಡ ಚಿಕ್ಕ ಒಳ್ಳೆಯ ಚೆನ್ನಾಗಿದೆ ಚೆನ್ನಾಗಿ ಹೇಗೆ ಹೇಗಿದೆ ಎಷ್ಟು ಯಾರು ಯಾರಿಗೆ ಎಲ್ಲಿ ಎಲ್ಲಿಗೆ ಎಲ್ಲಿದೆ ಯಾವಾಗ ಯಾಕೆ ಏನು ಯಾವುದು ಏನಾಯ್ತು ನೀನು ನೀವು ನಾನು ನನಗೆ ನಿನಗೆ ನಿಮಗೆ ಅವನಿಗೆ ಅವಳಿಗೆ ಅವರಿಗೆ ಅಮ್ಮ ಅಮ್ಮನಿಗೆ ಅಪ್ಪ ಅಪ್ಪನಿಗೆ ಅಣ್ಣ ಅಕ್ಕ ತಮ್ಮ ತಂಗಿ ಹೆಂಡತಿ ಗಂಡ ಮನೆ ಮನೆಗೆ ಮನೆಯಲ್ಲಿ ಆಫೀಸ್ ಕೆಲಸ ದುಡ್ಡು ಹಣ ಬೆಲೆ ರೇಟ್ ಚಿನ್ನ ಚಿನ್ನದ ಸಿನಿಮಾ ಹಾಡು ಸುದ್ದಿ ಹೆಸರು ನಂಬರ್ ಆಮೇಲೆ ಮುಂದೆ ಹಿಂದೆ ಪಕ್ಕ ಹತ್ತಿರ ದೂರ ದಾರಿ ಊರು ಬೆಂಗಳೂರು ಬೆಂಗಳೂರಿನಲ್ಲಿ ಮೈಸೂರು ಹೈದರಾಬಾದ್ ಭಾರತ ಕ್ರಿಕೆಟ್ ಮ್ಯಾಚ್ ಸ್ಕೋರ್ ಗೆದ್ದರು ಪ್ರಧಾನಿ ಮುಖ್ಯಮಂತ್ರಿ ಊಟ ಅನ್ನ ನೀರು ಕಾಫಿ ಅಡುಗೆ ನೆನಪಿಸು ನೆನಪು ಅಲಾರಂ ನಿಮಿಷ ಗಂಟೆ ಗಂಟೆಗೆ ದಿನ ಒಂದು ಎರಡು ಮೂರು ನಾಲ್ಕು ಐದು ಆರು ಏಳು ಎಂಟು ಒಂಬತ್ತು ಹತ್ತು ಫೋನ್ ಕಾಲ್ ಮೆಸೇಜ್ ಕಳಿಸು ಕಳುಹಿಸು ನಿಲ್ಲಿಸು ಹಾಕು ಬೇಕು ಬೇಡ ಹೌದು");
    lang("hi", "AND=aur|fir|karke|or;DO=kar\\w*|kij\\w*|do|de|dena|dijiye|dijie|dijie;OPEN=khol\\w*;PLAY=cala\\w*|baja\\w*|laga\\w*|suna\\w*;STOP=rok\\w*|band|ruk\\w*;ENOUGH=bas|cup;NEXT=agl[aei];PREV=picl[aei]|pical[aei];MUSIC=gan[ae]|gano|git|sangit;UP=bada\\w*|tej|jyada|jada|unc[ai];DOWN=kam|gata\\w*|dim[aei];ABOVE=upar|uper;BELOW=nice;TIME=samay|vakt|baje|baj"
        + ";WHAT=kya|kitn[aei]|kaun|kaunsa|kaunsi|konsa|batao|bata|bataiye;BE=he|hai|hain|hen|hua|hui|ho|raha|rahe|rahi|gaya|gaye;TODAY=aj;DATE=tarikh|tarik;DAY=din|var;GO=jao|ja|jaiye|calo;BACK=vapas|pice;SHOW=dikha\\w*;ON=jala\\w*;OFF=buja\\w*;START=calu|suru;TAKE=lo|le|lijiye|kinc\\w*;CALL=kol|fon;VOLUME=avaj;IN=me|men|mein|par|pe|sa"
        + ";FILL=ek|koi|mera|mere|meri|muje|mujko|jara|toda|todi|abi|ab|krupaya|kripaya|yar|bai|to|na|bi|ka|ki|ke|ko|se|vala|vali|vale|aca|kuc|hi|ji",
        "main tum ap ham yah vah ye vo kahan kab kaise kyun kaun nahi nahin cahiye cahte sakte sakta sakti hun tha thi the iska uska apna liye bare sath bejo likho padho dekho mesej vatsap yutyub kal parso vidiyo foto sarc malum pata samaj",
        "पहला पहली दूसरा दूसरी तीसरा आखिरी कल परसों आज सुबह शाम रात दोपहर बारिश धूप ठंड मौसम होगी होगा होंगे आएगा आएगी आया आयी जाना जाऊंगा जाएगा था करना करूं करेगा किया बताओ बोलो दिखाओ देखना सुनो पता मालूम मतलब कि लेकिन अगर तो भी सिर्फ बहुत नया नई पुराना बड़ा छोटा अच्छा अच्छी कैसे कैसा कितना कौन किसको कहाँ कब क्यों क्या कौनसा मुझे तुम्हें आपको उसको उनको मम्मी पापा भाई बहन पत्नी पति दोस्त घर ऑफिस काम पैसा पैसे दाम भाव सोना सोने फिल्म गाना खबर समाचार नाम नंबर बाद पहले पास दूर रास्ता शहर गाँव दिल्ली मुंबई बैंगलोर हैदराबाद भारत क्रिकेट मैच स्कोर जीता प्रधानमंत्री मुख्यमंत्री खाना चावल पानी कॉफी चाय बनाना बनाओ बना याद दिलाना दिलाओ अलार्म मिनट घंटे दिन एक दो तीन चार पांच छह सात आठ नौ दस फोन कॉल मैसेज भेजो भेजना रुको हाँ नहीं चाहिए");
  }
  private static final Set<String> ENGLISH = new HashSet<>(Arrays.asList(("a about after again ago all also am an and any app apps are as ask at back battery be because been before best better big book bring but buy by call camera can cancel change chat check clear click close come cook could day delete did do does done down email enter every find first for forward from get give go going gold good had has have he hello help her here him his home hot how i if in into is it its just keep know last later let like listen little long look love make many maps me meet message more morning music my name near need new news next night no not note now of off office ok okay old on one open or order other our out over page pause phone photo photos picture play please price put read remember remind reply right room save say screen scroll search second see send set settings she should show some something song songs start stop story sun swipe take talk tap tell than thank thanks that the their them then there these they thing this those time timer to today told tomorrow torch tonight train translate turn two type up update us use video videos voice volume want was watch water way we weather week what whatsapp when where which who why will with work would write yes yesterday you your youtube alarm answer address location hours minutes percent google instagram files gallery notifications "
      + "able above accept account across actually add address airplane airport album already always amazon another anything app arrive article ask attach audio august autumn available average away baby bad bag balance ball bank bar bath beach beautiful bed beside between bill bird birthday bit black block blue bluetooth body bottom box boy break breakfast bright brightness bring brother brown browser building bus business busy button cab cake calculate calculator calendar car card care carefully case cat celsius centre certain channel charge charger charging cheap child children chocolate choose city clean clock cloud cloudy coffee cold college colour comment company compare computer connect contact contacts continue convert copy corner correct cost could count country couple course cricket cross cut dad dance dark data daughter dead decrease deep degrees delay delhi describe details dictionary did difference different difficult dinner direction directions dish display distance disturb doctor document does dog dollar door double download draw drink drive driver driving drop dry during each early earth easy eat education egg eight eighteen eighty either election electric eleven else email empty end energy engine english enough entertainment enable disable even evening event ever everyone everything exact exam example exercise exit explain express eye face fact family famous far fast father favourite feel fifteen fifty fight figure file fill film final fine finish fire fish fit five fix flash flashlight flight floor flower fly folder follow food foot football forecast forget forty four fourteen free fresh friday friend friends front fruit full fun funny game games garden gas general girl glass god government great green grey ground group grow guide half hall hand happen happy hard hate head headphones health hear heart heavy height here high hill hindi history hit hold holiday hospital hotel hotspot hour house hundred hungry hurry hurt husband idea important inch include increase india indian information inside install instead internet interesting introduce island january japan job join joke july jump june kannada keyboard kid kids kilometres kind king kitchen kitna lady land language laptop large late latest laugh law lead learn least leave left lesson level library life lift likes line link list live loud louder low lower lunch machine main man manager map march market match matter may maybe mean meaning meat media medicine medium meeting member men menu metre metres middle midnight mile milk million mind mine minus minute missed mistake mix mobile mode model moment monday money month moon most mother mountain mouse move movie much mumbai multiply mum museum must mute names nearby nearest neck never nice nine nineteen ninety nobody noise none noon normal north nothing november number numbers october offline often oil once online only opposite orange ordinary outside own pack paid pair paper parents park parking part party pass past pay pen people perfect person petrol pick piece place plan plane plant player playing playlist plus pocket point police poor popular population position possible post power practice prepare present president press pretty previous prime minister print private problem profile programme project public pull purple push quarter question quick quickly quiet quite radio rain raining rains reach ready real really reason receive recent recipe record recording red reduce refresh reject remove repeat replace report request restaurant restart result results return rice rich ride ring ringtone rise river road rock rotate round route run rupees sad safe salt same saturday say saying school science score screenshot season seat seconds seconds select self sell sentence september serious service seven seventeen seventy several shape share shirt shoe shop shopping short shorts shut sick side sign silent similar simple since sing singer single sister sit six sixteen sixty size skip sky sleep slow slowly small smile snooze snow social sort sound south space speaker special speed spell spend sport sports spring square staff stand star state station status stay step still stock stone storage straight strange street strong student study subscribe subtitles subtract such sugar suggest summer sunday sunny sunrise sunset support sure surprise sweet switch system table tab team teach teacher telugu temperature ten test text than that'll theatre thing things think third thirteen thirty thousand three through throw thunderstorm thursday ticket tickets till times tiny tired title together too top total touch tour towards town traffic trailer transfer travel tree trip true try tuesday tv twelve twenty twice twitter under understand undo university unlock unmute until upload upon used useful usual vacation vegetable version very vibrate vibration view village visit wait walk wallpaper wall war warm wash watching watermelon weak wear wednesday weekend weight welcome well west wet what's wheel white whole whose wide wifi wife win wind window winner winter without woman women won word words working world worry worse worth writer wrong year years yellow yet young zero zoom i'm it's don't can't let's where's who's i'll didn't doesn't isn't wasn't won't you're he's she's we're they're").split(" ")));
  private static String meaning(String l, String w) { for (String[][] t : new String[][][]{WORDS.get(l), LOANS}) for (String[] x : t) if (w.matches(x[1])) return x[0]; return w.matches("\\d+") ? "NUM" : ""; }

  /** A short command in Telugu, Kannada or Hindi as a command from the fixed list, or null. Every word has to be understood, so a longer request goes to Claude. */
  static String[] parse(String l, String text) {
    if (!WORDS.containsKey(l)) return null; String[] w = text.trim().split("\\s+"); if (text.trim().isEmpty() || w.length > 9) return null; String who = voice(w); if (who != null) return c("voice", who); Set<String> k = new HashSet<>(); int from = -1, to = -1, verb = -1; String num = ""; boolean own = !of(text).equals("en");
    for (int i = 0; i < w.length; i++) {
      String r = rough(w[i]), m = r.isEmpty() ? "FILL" : meaning(l, r); if (m.equals("AND")) return null; if (m.equals("NUM")) num = r; if (m.isEmpty()) { if (from >= 0 && to != i - 1) return null; if (from < 0) from = i; to = i; continue; }
      if (!own) for (String[] x : WORDS.get(l)) if (r.matches(x[1]) && !x[0].matches("FILL|BE|IN|TIME|CALL")) own = true; if (m.matches("DO|OPEN|PLAY|STOP|GO|SHOW|SHUT|TAKE")) { if (verb >= 0 && !has(k, "DO") && m.equals("DO") || verb < 0) verb = i; } if (!m.matches("FILL|BE|DO")) k.add(m); else if (m.equals("DO")) k.add("DO");
    }
    boolean did = k.remove("DO"); if (!own) return null; if (from >= 0) {
      String what = String.join(" ", Arrays.copyOfRange(w, from, to + 1)); if (verb >= 0 && verb < from) return null; k.remove("FILL");
      if (only(k, "OPEN SHOW") || did && only(k, "START ON")) return new String[]{"open", bare(l, what)}; if (only(k, "MUSIC PLAY START ON") && k.contains("MUSIC") && k.size() > 1) return new String[]{"play", what};
      if (k.size() == 1 && k.contains("CALL") && (did || has(k, "PLAY")) || only(k, "CALL PLAY") && k.size() == 2) return new String[]{"call", bare(l, what)}; return null;
    }
    boolean up = has(k, "UP") || has(k, "ABOVE"), down = has(k, "DOWN") || has(k, "BELOW");
    if (has(k, "TIME") && only(k, "TIME WHAT")) return c("time"); if ((has(k, "DATE") || has(k, "TODAY") && has(k, "DAY")) && only(k, "DATE DAY TODAY WHAT")) return c("date"); if (has(k, "BATTERY") && only(k, "BATTERY WHAT CALL")) return c("battery");
    if (has(k, "SHOT") && only(k, "SHOT SCREEN OPEN TAKE")) return c("screenshot"); if (has(k, "UNLOCK") && only(k, "UNLOCK CALL SCREEN OPEN") || has(k, "LOCK") && (has(k, "OPEN") || has(k, "TAKE")) && only(k, "LOCK OPEN TAKE CALL SCREEN")) return c("unlock"); if (has(k, "LOCK") && only(k, "LOCK CALL SCREEN")) return c("lock"); if (has(k, "NOTIF") && only(k, "NOTIF SHOW OPEN")) return c("notifications");
    if (has(k, "MUTE") && only(k, "MUTE VOLUME")) return c("volume", "mute"); if (has(k, "VOLUME") && !num.isEmpty() && only(k, "VOLUME NUM PLAY")) return c("volume", num); if (has(k, "VOLUME") && (up || down) && only(k, "VOLUME UP DOWN")) return c("volume", up ? "up" : "down");
    if (has(k, "TORCH") && only(k, "TORCH ON PLAY START OPEN") && k.size() > 1) return c("torch", "on"); if (has(k, "TORCH") && only(k, "TORCH OFF STOP SHUT")) return c("torch", k.size() > 1 ? "off" : "on");
    if (has(k, "NEXT") && only(k, "NEXT MUSIC PLAY")) return c("media", "next"); if (has(k, "PREV") && has(k, "MUSIC") && only(k, "PREV MUSIC PLAY")) return c("media", "previous");
    if (has(k, "MUSIC") && only(k, "MUSIC STOP OFF PAUSE SHUT") && k.size() > 1) return c("media", "pause"); if (has(k, "MUSIC") && only(k, "MUSIC PLAY START ON OPEN") && k.size() > 1) return c("play", "");
    if (has(k, "HOME") && only(k, "HOME GO SCREEN")) return c("home"); if (has(k, "BACK") && only(k, "BACK GO")) return c("back");
    if ((has(k, "ABOVE") || has(k, "BELOW") || has(k, "SCROLL")) && only(k, "SCROLL SCREEN GO ABOVE BELOW") && (did || k.size() > 1)) return c("scroll", has(k, "ABOVE") ? "up" : "down");
    if (k.size() == 1 && (k.contains("STOP") || k.contains("ENOUGH"))) return c("stop"); if (k.size() == 1 && k.contains("PAUSE")) return c("media", "pause"); return null;
  }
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
  private static String bare(String l, String t) { String r = latin(t).toLowerCase(Locale.ROOT); if (l.equals("te")) r = r.replaceAll("(?<=[a-z]{3})(?:kki|ki|ku|ni|nu)$", ""); else if (l.equals("kn")) r = r.replaceAll("(?<=[a-z]{3})(?:annu|nnu|ge|kke)$", ""); return r.trim(); }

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
  /** How much of a text consists of words we know, from 0 to 1. A recogniser for the wrong language writes nonsense or leaves words out. */
  static double fit(String l, String t, Collection<String> names) {
    int good = 0, sum = 0; Set<String> b = new HashSet<>(); for (String n : names) for (String p : n.split("\\s+")) if (bones(p).length() > 1) b.add(bones(p));
    for (String w : t.trim().split("\\s+")) { String r = rough(w); int n = Math.max(1, r.length()); sum += n; if (r.isEmpty()) continue; if (l.equals("en") ? ENGLISH.contains(w.toLowerCase(Locale.ROOT)) || w.matches("\\d+") : !meaning(l, r).isEmpty() || USUAL.get(l).contains(r)) good += n; else if (b.contains(bones(w))) good += n; }
    return sum == 0 ? 0 : (double) good / sum;
  }
  /** Chooses between what each recogniser heard. now: the language of the last request. */
  static Said choose(Map<String, List<String>> heard, String now, Collection<String> names) {
    Said s = new Said(); double top = 0, best = -1, second = 0; Map<String, Double> score = new HashMap<>();
    for (String l : heard.keySet()) { List<String> h = heard.get(l); if (h.isEmpty() || h.get(0).trim().isEmpty()) continue; String t = strip(h.get(0).trim()); s.all.put(l, t); boolean cmd = steps(l, t) != null; double f = cmd ? 1 : fit(l, t, names), v = Commands.squash(rough(t)).length() * (0.25 + 0.75 * f); score.put(l, v); top = Math.max(top, v); }
    for (String l : s.all.keySet()) { double v = score.get(l) + (l.equals(now) ? 1 : 0) + (l.equals("en") ? 0.5 : 0); if (v > best) { second = Math.max(second, best); best = v; s.lang = l; s.text = s.all.get(l); } else second = Math.max(second, v); }
    double win = -1; for (String l : s.all.keySet()) if (score.get(l) >= 0.7 * top) { // a command only counts when no other language heard clearly more
      List<String> h = heard.get(l); String first = strip(h.get(0).trim()); int words = first.split("\\s+").length;
      for (int j = 0; j < h.size(); j++) { String t = strip(h.get(j).trim()); if (j > 0 && t.split("\\s+").length < words) continue; List<String[]> c = steps(l, t); if (c == null) continue; double v = score.get(l) + (l.equals(now) ? 1 : 0) + (l.equals("en") && !t.toLowerCase(Locale.ROOT).matches(".* open(?: it| please| now)*") && Commands.steps(t) != null ? 2 : 0) - j * 0.1; if (v > win) { win = v; s.steps = c; s.lang = l; s.text = t; } break; }
    }
    s.sure = s.steps != null || best > second * 1.35 && !s.text.isEmpty() && fit(s.lang, s.text, names) >= 0.4; if (s.lang.equals("en") && s.steps != null && Commands.steps(s.text) == null) for (String l : new String[]{"hi", "te", "kn"}) if (parse(l, s.text) != null) { s.lang = l; break; }
    String en = s.steps != null && !s.lang.equals("en") && (s.steps.get(0)[0].equals("voice") || parse(s.lang, s.text) == null) ? english(s.text) : null; if (en != null) { s.lang = "en"; s.text = en; }
    if (s.steps != null) for (String[] c : s.steps) if (c[0].matches("play|songs") && c.length > 1 && !c[1].isEmpty()) c[1] = vote(c[1], s.lang, s.all); return s;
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
    if (l.equals("en")) { List<String[]> e = Commands.steps(t.toLowerCase(Locale.ROOT)); if (e != null) return e; for (String x : new String[]{"hi", "te", "kn"}) { String[] c = parse(x, t); if (c != null) return Collections.singletonList(c); } return null; }
    String[] c = parse(l, t); if (c == null) { String e = english(t); if (e != null) c = Commands.parse(e); } return c == null ? null : Collections.singletonList(c);
  }
  private static final String[] FIXED = "go back|go home|scroll down|scroll up|swipe up|swipe down|next song|previous song|next video|play music|play some music|play the song|stop the music|pause the music|pause|volume up|volume down|turn up the volume|turn down the volume|mute|what time is it|what is the time|what is the date|battery|take a screenshot|screenshot|lock the phone|lock the screen|unlock|unlock the phone|unlock my phone|unlock my mobile|turn on the torch|turn off the torch|torch on|torch off|turn on the flashlight|turn off the flashlight|show notifications|open notifications|recent apps|change your voice|change the voice|stop|stop listening".split("\\|");
  /** An English command that only the other recognisers wrote down, in their own letters: गो बैक is "go back". */
  static String english(String t) {
    if (of(t).equals("en") || t.trim().split("\\s+").length > 6) return null; String b = joined(t), r = rough(t).replace(" ", ""), best = null; double top = 0;
    for (String x : FIXED) { double v = Commands.like(b, joined(x)), w = Commands.like(r, rough(x).replace(" ", "")); if ((v >= 0.85 && w >= 0.6 || v == 1 && w >= 0.5 && b.length() > 4) && v + w > top) { top = v + w; best = x; } } return best;
  }
  private static String joined(String t) { StringBuilder s = new StringBuilder(); for (String w : t.trim().split("\\s+")) s.append(bones(w)); return s.toString(); }

  // ---- answers ----
  static volatile boolean woman = true; // the voice that speaks now
  /** In Hindi a woman says कर रही हूँ of herself, not कर रहा हूँ. Telugu, Kannada and English make no difference. */
  static String her(String t) { return t.replace("ूँगा", "ूँगी").replace("रहा हूँ", "रही हूँ").replace("रुक गया", "रुक गई").replace("नहीं पाया", "नहीं पाई").replace("नहीं रखता", "नहीं रखती").replace("सब भूल गया", "सब भूल गई"); }
  /** A few words to try a voice with. */
  static final String[] HELLO = {"Hi, I'm Nikhil. Tell me, what can I do for you?", "హాయ్, నేను నిఖిల్. చెప్పండి, మీకు ఏం చేసి పెట్టాలి?", "ಹಾಯ್, ನಾನು ನಿಖಿಲ್. ಹೇಳಿ, ನಿಮಗೆ ಏನು ಮಾಡಿಕೊಡಲಿ?", "हाय, मैं निखिल हूँ। बताइए, आपके लिए क्या करना है?"};
  private static final String[][] SAY = {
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
