package com.jarvis.phone;
import android.app.*;
import android.content.*;
import android.hardware.camera2.CameraManager;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.provider.*;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.*;

/** The everyday things Nikhil does by itself, at once and without Claude: alarms, timers, reminders, lists, news, scores, your messages, and the switches of the phone. */
final class Deeds {
  private final JarvisService s; Deeds(JarvisService s) { this.s = s; }
  private String by(String en, String te, String kn, String hi) { String l = s.tongue(); return l.equals("te") ? te : l.equals("kn") ? kn : l.equals("hi") ? Tongue.woman ? Tongue.her(hi) : hi : en; }

  /** Does it, and returns what to say. Null when this is not one of its commands. */
  String act(String[] c, String heard) throws Exception {
    String a = c.length > 1 ? c[1] : "", b = c.length > 2 ? c[2] : "", d = c.length > 3 ? c[3] : ""; AudioManager am = s.getSystemService(AudioManager.class);
    switch (c[0]) {
      case "alarm": return alarm(a, b);
      case "timer": return a.matches("\\d{1,4}(\\.\\d+)?") ? countdown("" + Math.round(Double.parseDouble(a) * 60), b) : countdown("", b);
      case "countdown": return countdown(a, b);
      case "remind": return remind(a, b);
      case "list": return a.contains(" ") ? list(a, "", b) : list(a, b, d);
      case "news": return news(a);
      case "score": { List<String> l = Life.score(); return l.isEmpty() ? by("There's no match going on right now.", "ఇప్పుడు మ్యాచ్ ఏదీ జరగడం లేదు.", "ಈಗ ಯಾವ ಮ್ಯಾಚೂ ನಡೀತಿಲ್ಲ.", "अभी कोई मैच नहीं चल रहा।") : String.join(" ", l); }
      case "sum": { String x = Sum.answer(a); if (x == null) throw new JarvisService.Sorry(by("That has no answer.", "దానికి జవాబు లేదు.", "ಅದಕ್ಕೆ ಉತ್ತರ ಇಲ್ಲ.", "इसका कोई जवाब नहीं है।")); return by("That's " + x + ".", x + ".", x + ".", x + "।"); }
      case "meaning": { String x = Life.meaning(a); return x != null ? x : Brain.ask(s, "web", "What does the word \"" + a + "\" mean? One short sentence.", null); }
      case "storage": { StatFs f = new StatFs(Environment.getDataDirectory().getPath()); long free = f.getAvailableBytes() / 1000000000L, all = 1; while (all < f.getTotalBytes() / 1000000000L) all *= 2; return by("You have " + free + " gigabytes free of " + all + ".", all + " జీబీలో " + free + " జీబీ ఖాళీగా ఉంది.", all + " ಜಿಬಿಯಲ್ಲಿ " + free + " ಜಿಬಿ ಖಾಲಿ ಇದೆ.", all + " जीबी में से " + free + " जीबी खाली है।"); }
      case "playing": { String x = Notes.playing(s); if (x == null) return allow(); return x.isEmpty() ? by("Nothing is playing.", "ఏమీ ప్లే అవ్వడం లేదు.", "ಏನೂ ಪ್ಲೇ ಆಗ್ತಿಲ್ಲ.", "कुछ नहीं चल रहा।") : by("That's " + x + ".", x, x, x); }
      case "like": s.tune("like"); return "Done.";
      case "loop": s.tune("loop"); return "Done.";
      case "ring": return find();
      case "bright": return bright(a);
      case "switch": return flip(a, b.equals("on"));
      case "read": return read(a);
      case "reply": return reply(a, b);
      case "reject": return reject(am);
      case "photo": return photo(a);
      case "brief": return brief();
      case "again": { String x = s.last(); return x.isEmpty() ? by("I haven't said anything yet.", "నేను ఇంకా ఏమీ చెప్పలేదు.", "ನಾನು ಇನ್ನೂ ಏನೂ ಹೇಳಿಲ್ಲ.", "मैंने अभी कुछ नहीं कहा।") : x; }
      case "marks": { s.unlocked(); Hands h = s.hands(); if (a.equals("off")) { h.marks.hide(); return "Done."; } if (h.marks.show() == 0) throw new JarvisService.Sorry(empty(h)); return by("Say a number.", "నంబర్ చెప్పండి.", "ನಂಬರ್ ಹೇಳಿ.", "नंबर बोलिए।"); }
      case "mark": { Hands h = s.hands(); if (!h.marks.on()) { s.unlocked(); if (h.marks.show() == 0) throw new JarvisService.Sorry(empty(h)); return by("Here are the numbers. Say the one you want.", "ఇవిగో నంబర్లు. కావాల్సింది చెప్పండి.", "ನಂಬರ್‌ಗಳು ಇಲ್ಲಿವೆ. ಬೇಕಾದ್ದು ಹೇಳಿ.", "ये रहे नंबर। जो चाहिए वह बोलिए।"); } Hands.Item e = h.marks.get(Integer.parseInt(a)); if (e == null) throw new JarvisService.Sorry(by("There's no number " + a + ".", a + " నంబర్ లేదు.", a + " ನಂಬರ್ ಇಲ್ಲ.", a + " नंबर नहीं है।")); return s.press(e, b.equals("long")); }
      case "hold": { s.unlocked(); Hands h = s.hands(); List<Hands.Item> all = new ArrayList<>(); List<String> names = new ArrayList<>(); h.list(all); for (Hands.Item i : all) names.add(i.name); int k = Commands.pick(a, names); if (k < 0) k = Commands.pick("open " + a, names); if (k < 0) throw new JarvisService.Retry("I can't see " + a + " on the screen."); return s.press(all.get(k), true); }
      case "edit": { s.unlocked(); Hands h = s.hands(); if (a.equals("enter")) { if (h.chat() && !h.searching() && !s.confirm("Press enter to send?")) return "Okay, I stopped there."; if (!h.enter()) throw new JarvisService.Retry("there is no text box with the cursor."); return "Done."; } if (!h.edit(a)) throw new JarvisService.Retry("there is no text box to do that in."); return "Done."; }
      case "aloud": return aloud(a.equals("more"));
      case "lastapp": { s.unlocked(); Hands h = s.hands(); String was = h.front(); h.performGlobalAction(Hands.GLOBAL_ACTION_RECENTS); Thread.sleep(450); h.performGlobalAction(Hands.GLOBAL_ACTION_RECENTS); Thread.sleep(500); JarvisService.note("from " + was + " to " + h.front()); return "Done."; }
      case "split": {
        s.unlocked(); Hands h = s.hands(); if (a.equals("off")) { if (!h.whole()) throw new JarvisService.Sorry(by("The screen isn't split.", "స్క్రీన్ స్ప్లిట్‌లో లేదు.", "ಸ್ಕ್ರೀನ್ ಸ್ಪ್ಲಿಟ್ ಆಗಿಲ್ಲ.", "स्क्रीन स्प्लिट नहीं है।")); return "Done."; } String low = a;
        if (!b.isEmpty()) { String was = h.front(); s.act1(new String[]{"open", b}, b); for (int i = 0; i < 25 && (h.front().equals(was) || h.front().contains("launcher")); i++) Thread.sleep(100); Thread.sleep(700); }
        if (!h.split()) throw new JarvisService.Sorry(by("Open an app first. Then I can split the screen.", "ముందు ఒక యాప్ తెరవండి. తర్వాత స్క్రీన్ స్ప్లిట్ చేస్తాను.", "ಮೊದಲು ಒಂದು ಆಪ್ ತೆರೆಯಿರಿ. ಆಮೇಲೆ ಸ್ಕ್ರೀನ್ ಸ್ಪ್ಲಿಟ್ ಮಾಡ್ತೀನಿ.", "पहले कोई ऐप खोलिए। फिर मैं स्क्रीन स्प्लिट करूँगा।"));
        if (low.isEmpty()) { Tongue.Said x = s.answer(by("Which app should go below?", "కింద ఏ యాప్ కావాలి?", "ಕೆಳಗೆ ಯಾವ ಆಪ್ ಬೇಕು?", "नीचे कौन सा ऐप चाहिए?")); if (x == null || x.text.isEmpty()) return ""; List<String[]> c2 = Tongue.steps(x.lang, x.text); low = c2 != null && c2.get(0)[0].equals("open") ? c2.get(0)[1] : x.text; heard = x.text; }
        s.act1(new String[]{"open", low}, heard); return "Done."; }
      case "power": s.unlocked(); s.hands().performGlobalAction(Hands.GLOBAL_ACTION_POWER_DIALOG); return by("Press the one you want.", "కావాల్సింది నొక్కండి.", "ಬೇಕಾದ್ದನ್ನು ಒತ್ತಿ.", "जो चाहिए वह दबाइए।");
      case "translate": return translate(a, b);
      case "about": { String x = null; try { x = Life.about(s.tongue(), a); } catch (java.io.IOException e) { JarvisService.note("encyclopedia: " + e.getMessage()); } if (x == null) throw new JarvisService.Retry("the encyclopedia has no page for " + a + ", so answer it yourself."); return x; }
      case "money": { double n = Double.parseDouble(a), r = Life.rate(s, b, d); if (r <= 0) throw new JarvisService.Retry("that rate is not known, use web."); double v = n * r; String x = v >= 100 ? big(Math.round(v), d) : String.valueOf(Math.round(v * 100) / 100.0).replaceFirst("\\.0$", ""), f = n >= 1000 && n == Math.rint(n) ? big((long) n, b) : More.round(n), one = More.coin(b), other = More.coin(d); return by(f + " " + one + (n == 1 ? "" : "s") + " is " + x + " " + (other.equals("yen") || other.equals("yuan") || other.equals("baht") ? other : other + "s") + ".", f + " " + coin(b, "te") + " " + x + " " + coin(d, "te") + ".", f + " " + coin(b, "kn") + " " + x + " " + coin(d, "kn") + ".", f + " " + coin(b, "hi") + " " + x + " " + coin(d, "hi") + " है।"); }
      case "unit": return a + ".";
      case "near": s.go(new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(Tongue.of(a).equals("en") ? a + " near me" : a)))); return "Searching for " + a + ".";
      case "route": { String w = b.isEmpty() ? "driving" : b; s.go(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/dir/?api=1&destination=" + Uri.encode(a) + "&travelmode=" + w))); if (!d.equals("say")) return "Opening directions to " + a + "."; Object[] x = s.hands().way(); if (x == null) return "Opening directions to " + a + "."; int m = (int) x[0], hr = m / 60, mi = m % 60; String far = x[2] == null ? "" : ", " + x[2], road = x[1] == null ? "" : ", via " + x[1];
        return by((hr > 0 ? hr + (hr == 1 ? " hour" : " hours") : "") + (hr > 0 && mi > 0 ? " " : "") + (mi > 0 ? mi + (mi == 1 ? " minute" : " minutes") : "") + " by car" + far + road + ".", "కారులో " + (hr > 0 ? hr + (hr == 1 ? " గంట " : " గంటల ") : "") + (mi > 0 ? mi + " నిమిషాలు" : "") + far + ".", "ಕಾರಿನಲ್ಲಿ " + (hr > 0 ? hr + " ಗಂಟೆ " : "") + (mi > 0 ? mi + " ನಿಮಿಷ" : "") + far + ".", "कार से " + (hr > 0 ? hr + (hr == 1 ? " घंटा " : " घंटे ") : "") + (mi > 0 ? mi + " मिनट" : "") + far + "।"); }
      case "dial": {
        s.unlocked(); String who = s.person(a); boolean video = b.equals("video"); long id = Apps.whatsapp(s, who, video); List<String> n = Apps.contacts(s).get(who); if (id < 0 && (n == null || n.size() != 1)) throw new JarvisService.Sorry(by("I can't find " + who + " on WhatsApp.", who + " వాట్సాప్‌లో లేరు.", who + " ವಾಟ್ಸಾಪ್‌ನಲ್ಲಿ ಇಲ್ಲ.", who + " व्हाट्सएप पर नहीं मिले।"));
        if (!s.confirm((video ? "Video call " : "Call ") + who + " on WhatsApp?")) return "Okay, I won't call.";
        if (id >= 0) s.go(new Intent(Intent.ACTION_VIEW).setDataAndType(ContentUris.withAppendedId(ContactsContract.Data.CONTENT_URI, id), video ? Apps.VIDEO : Apps.VOICE).setPackage("com.whatsapp"));
        else { Hands h = s.hands(); String x = n.get(0).replaceAll("^[+0]+", ""); if (x.length() == 10) x = "91" + x; s.go(new Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + x)).setPackage("com.whatsapp")); if (!h.ringUp(video)) throw new JarvisService.Sorry(by("WhatsApp didn't show its call button, so please press it yourself.", "వాట్సాప్‌లో కాల్ బటన్ కనిపించలేదు, మీరే నొక్కండి.", "ವಾಟ್ಸಾಪ್‌ನಲ್ಲಿ ಕಾಲ್ ಬಟನ್ ಕಾಣಿಸಲಿಲ್ಲ, ನೀವೇ ಒತ್ತಿ.", "व्हाट्सएप में कॉल बटन नहीं दिखा, कृपया आप ही दबाइए।")); }
        return "Calling " + who + "."; }
      case "luck": { Random r = new Random(); if (a.equals("coin")) return r.nextBoolean() ? by("Heads.", "బొమ్మ.", "ಹೆಡ್ಸ್.", "हेड्स।") : by("Tails.", "బొరుసు.", "ಟೇಲ್ಸ್.", "टेल्स।"); int lo = a.equals("dice") ? 1 : Integer.parseInt(a), hi = a.equals("dice") ? 6 : Integer.parseInt(b); return (lo + r.nextInt(hi - lo + 1)) + "."; }
      case "days": case "weekday": return day(a, b, c[0].equals("days"));
      case "agenda": return agenda(a);
      default: return null;
    }
  }
  /** Rupees are counted in lakhs: 2,00,000. */
  private static String big(long n, String money) { return money.equals("INR") && n >= 100000 ? String.format(Locale.ENGLISH, "%,d", n / 1000).replace(",", "").replaceAll("(?<=\\d)(?=(\\d\\d)+$)", ",") + "," + String.format(Locale.ENGLISH, "%03d", n % 1000) : String.format(Locale.ENGLISH, "%,d", n); }
  private String empty(Hands h) { return h.root() == null ? by("This is a payment or banking app, so I leave it to you.", "ఇది పేమెంట్ లేదా బ్యాంక్ యాప్, కాబట్టి మీరే చేయండి.", "ಇದು ಪೇಮೆಂಟ್ ಅಥವಾ ಬ್ಯಾಂಕ್ ಆಪ್, ಆದ್ದರಿಂದ ನೀವೇ ಮಾಡಿ.", "यह पेमेंट या बैंक ऐप है, इसलिए यह आप ही कीजिए।") : by("I can't find anything to press here.", "ఇక్కడ నొక్కడానికి ఏమీ లేదు.", "ಇಲ್ಲಿ ಒತ್ತಲು ಏನೂ ಇಲ್ಲ.", "यहाँ दबाने के लिए कुछ नहीं है।"); }
  private static String coin(String code, String l) { String[] x = {"USD", "డాలర్", "ಡಾಲರ್", "डॉलर", "EUR", "యూరో", "ಯೂರೋ", "यूरो", "GBP", "పౌండ్", "ಪೌಂಡ್", "पाउंड", "INR", "రూపాయలు", "ರೂಪಾಯಿ", "रुपये", "AED", "దిర్హామ్", "ದಿರ್ಹಮ್", "दिरहम", "SAR", "రియాల్", "ರಿಯಾಲ್", "रियाल"}; for (int i = 0; i < x.length; i += 4) if (x[i].equals(code)) return x[i + (l.equals("te") ? 1 : l.equals("kn") ? 2 : 3)]; return code; }

  private final List<String> told = new ArrayList<>(); // what it has read aloud on this page
  /** Reads the page in front of you, piece by piece, until the end or until you say stop. "Read more" goes on further down. */
  private String aloud(boolean more) throws Exception {
    s.unlocked(); Hands h = s.hands(); if (h.root() == null) throw new JarvisService.Sorry(empty(h)); if (more) { h.scroll("down"); h.settle(); } else told.clear(); List<String> l = h.page(told); if (l.isEmpty()) return more ? by("That was all.", "అంతే.", "ಅಷ್ಟೇ.", "बस इतना ही।") : by("There's nothing to read here.", "ఇక్కడ చదవడానికి ఏమీ లేదు.", "ಇಲ್ಲಿ ಓದಲು ಏನೂ ಇಲ್ಲ.", "यहाँ पढ़ने के लिए कुछ नहीं है।");
    told.addAll(l); for (String x : l) { StringBuilder b = new StringBuilder(); for (String y : x.split("(?<=[.!?।])\\s+")) { if (b.length() > 0 && b.length() + y.length() > 280) { s.aloud(b.toString()); b.setLength(0); } b.append(b.length() > 0 ? " " : "").append(y); } if (b.length() > 0) s.aloud(b.toString()); } return "";
  }
  private String translate(String what, String to) throws Exception {
    boolean own = to.matches("Telugu|Kannada|Hindi|English"); String q = own ? "NEW REQUEST: Translate \"" + what + "\" into " + to + ", the way people say it every day. Return {\"say\": only the translation, in " + to + " letters, \"do\": []}, nothing else."
      : "NEW REQUEST: I am writing a note for myself. Return {\"say\": \"\", \"do\": [{\"do\": \"type\", \"text\": what people say every day in " + to + " for \"" + what + "\", spelled the way it sounds, in English letters}]}, nothing else."; // Nikhil's own voice only has four languages, so others are written the way they sound
    org.json.JSONObject o = Brain.plan(Brain.ask(s, "ask", q, null)); String x = o.optString("say").trim(); if (!own) { org.json.JSONArray l = o.optJSONArray("do"); x = l == null || l.length() == 0 || l.optJSONObject(0) == null ? "" : l.optJSONObject(0).optString("text").trim(); if (x.isEmpty()) x = Brain.ask(s, "web", "How do you say \"" + what + "\" in " + to + "? Answer only with the words, spelled the way they sound in English letters.", null).trim(); }
    if (x.isEmpty()) throw new JarvisService.Retry("the translation came back empty."); return x;
  }
  private String day(String a, String text, boolean left) {
    String[] p = a.split("-"); Calendar now = Calendar.getInstance(), t = Calendar.getInstance(); for (Calendar c : new Calendar[]{now, t}) { c.set(Calendar.HOUR_OF_DAY, 12); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0); } int y = Integer.parseInt(p[2]); t.set(y == 0 ? now.get(Calendar.YEAR) : y, Integer.parseInt(p[0]) - 1, Integer.parseInt(p[1])); if (y == 0 && t.before(now)) t.add(Calendar.YEAR, 1); long n = Math.round((t.getTimeInMillis() - now.getTimeInMillis()) / 86400000.0);
    String day = new java.text.SimpleDateFormat("EEEE", s.tongue().equals("en") ? Locale.ENGLISH : Locale.forLanguageTag(s.tongue() + "-IN")).format(t.getTime()), date = new java.text.SimpleDateFormat("d MMMM", Locale.ENGLISH).format(t.getTime()); if (!left) return date + (y > 0 ? " " + y : "") + (t.before(now) ? " was a " : " is a ") + day + ".";
    return n == 0 ? "That's today." : n < 0 ? "That was " + -n + " days ago." : n == 1 ? "One day. It's tomorrow." : n + " days. It's on a " + day + ".";
  }
  /** What is in your calendar. Read on the phone, only when you ask. */
  private String agenda(String a) throws Exception {
    if (s.checkSelfPermission(android.Manifest.permission.READ_CALENDAR) != android.content.pm.PackageManager.PERMISSION_GRANTED) { s.go(new Intent(s, MainActivity.class).putExtra("page", "permissions")); return by("Please allow the calendar on this page. Then I can tell you.", "ఈ పేజీలో క్యాలెండర్‌ని అనుమతించండి. అప్పుడు చెప్పగలను.", "ಈ ಪುಟದಲ್ಲಿ ಕ್ಯಾಲೆಂಡರ್ ಅನುಮತಿ ಕೊಡಿ. ಆಮೇಲೆ ಹೇಳ್ತೀನಿ.", "इस पेज पर कैलेंडर की अनुमति दीजिए। फिर मैं बता दूँगा।"); }
    s.unlocked(); Calendar f = Calendar.getInstance(), t = Calendar.getInstance(); if (a.equals("tomorrow")) { f.add(Calendar.DAY_OF_YEAR, 1); t.add(Calendar.DAY_OF_YEAR, 1); f.set(Calendar.HOUR_OF_DAY, 0); f.set(Calendar.MINUTE, 0); } if (a.matches("this week|next")) t.add(Calendar.DAY_OF_YEAR, 7); t.set(Calendar.HOUR_OF_DAY, 23); t.set(Calendar.MINUTE, 59);
    Uri.Builder u = CalendarContract.Instances.CONTENT_URI.buildUpon(); ContentUris.appendId(u, f.getTimeInMillis()); ContentUris.appendId(u, t.getTimeInMillis()); StringBuilder b = new StringBuilder(); int n = 0, most = a.equals("next") ? 1 : 6;
    try (android.database.Cursor q = s.getContentResolver().query(u.build(), new String[]{CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.ALL_DAY}, null, null, CalendarContract.Instances.BEGIN + " ASC")) { while (q != null && q.moveToNext()) { if (q.getString(0) == null || a.equals("next") && q.getInt(2) != 0) continue; if (n++ >= most) continue; Plan.Item i = new Plan.Item(); i.at = q.getLong(1); b.append(b.length() > 0 ? ". " : "").append(q.getInt(2) != 0 ? "" : at(i) + ": ").append(q.getString(0)); } }
    if (n == 0) return by("There's nothing in your calendar.", "మీ క్యాలెండర్‌లో ఏమీ లేదు.", "ನಿಮ್ಮ ಕ್ಯಾಲೆಂಡರ್‌ನಲ್ಲಿ ಏನೂ ಇಲ್ಲ.", "आपके कैलेंडर में कुछ नहीं है।"); return b + "." + (n > most && most > 1 ? by(" And " + (n - most) + " more.", " ఇంకా " + (n - most) + " ఉన్నాయి.", " ಇನ್ನೂ " + (n - most) + " ಇವೆ.", " और " + (n - most) + " हैं।") : "");
  }

  // ---- alarms, timers, reminders ----
  private String nothing() { return by("Okay, I didn't set anything.", "సరే, ఏమీ పెట్టలేదు.", "ಸರಿ, ಏನೂ ಇಟ್ಟಿಲ್ಲ.", "ठीक है, कुछ नहीं लगाया।"); }
  /** Asks for a time and understands the answer in any of your languages. */
  private When time(String q, boolean length) throws InterruptedException {
    Tongue.Said y = s.answer(q); if (y == null) return null; List<String> l = new ArrayList<>(); l.add(y.text); l.addAll(y.all.values()); for (String x : l) { When w = When.find(x); if (w == null || length && w.span == 0) w = When.find(length ? "in " + x + " minutes" : "at " + x); if (w != null && (length ? w.span > 0 : w.hour >= 0 || w.span > 0 || w.day >= 0)) return w; } return null;
  }
  private Plan.Item plan(String kind, String text, When w) { Calendar now = Calendar.getInstance(), t = w.next(now); if (!w.sure && w.hour >= 0 && w.hour < 12 && (w.day > 0 || w.week > 0 || !kind.equals(Plan.ALARM))) { if (w.hour < 7 && !(kind.equals(Plan.ALARM) && w.hour > 3) && t.get(Calendar.HOUR_OF_DAY) < 7) t.add(Calendar.HOUR_OF_DAY, 12); } return Plan.add(s, kind, text, t.getTimeInMillis(), w.daily ? "daily" : w.weekly ? "week" + w.week : "", w.span, s.tongue()); }
  private String at(Plan.Item i) { Calendar t = Calendar.getInstance(); t.setTimeInMillis(i.at); return When.at(s.tongue(), t, Calendar.getInstance(), i.again); }
  private String alarm(String a, String label) throws Exception {
    if (a.equals("show") || a.equals("next")) return planned(Plan.ALARM); if (a.equals("cancel")) return cancel(Plan.ALARM, label); When w = a.isEmpty() ? null : When.of(a); if (w == null) w = time(by("For what time?", "ఎన్ని గంటలకు?", "ಎಷ್ಟು ಗಂಟೆಗೆ?", "कितने बजे?"), false); if (w == null) return nothing();
    String t = at(plan(Plan.ALARM, label, w)); return by("Alarm set " + (t.startsWith("at ") ? "for" + t.substring(2) : "for " + t) + ".", t + " అలారం పెట్టాను.", t + " ಅಲಾರಂ ಇಟ್ಟಿದ್ದೀನಿ.", t + " का अलार्म लगा दिया है।");
  }
  private String countdown(String a, String label) throws Exception {
    if (a.equals("cancel")) return cancel(Plan.TIMER, label); if (a.equals("left")) return planned(Plan.TIMER); long n = a.matches("\\d{1,6}") ? Long.parseLong(a) : 0; if (n == 0) { When w = time(by("For how long?", "ఎంత సేపు?", "ಎಷ್ಟು ಹೊತ್ತು?", "कितनी देर का?"), true); if (w == null) return nothing(); n = w.span; }
    Plan.add(s, Plan.TIMER, label, System.currentTimeMillis() + n * 1000, "", n, s.tongue()); return by("Timer set for " + When.span("en", n, false) + ".", When.span("te", n, true) + " టైమర్ పెట్టాను.", When.span("kn", n, true) + " ಟೈಮರ್ ಇಟ್ಟಿದ್ದೀನಿ.", When.span("hi", n, true) + " का टाइमर लगा दिया है।");
  }
  private String remind(String a, String when) throws Exception {
    if (when.isEmpty() && a.equals("list")) return planned(Plan.REMIND); if (when.isEmpty() && a.equals("cancel")) return cancel(Plan.REMIND, ""); if (a.isEmpty()) a = s.words(by("What should I remind you about?", "ఏమి గుర్తు చేయాలి?", "ಏನು ನೆನಪಿಸಲಿ?", "क्या याद दिलाऊँ?")); if (a == null) return nothing();
    When w = when.isEmpty() ? null : When.of(when); if (w == null) w = time(by("When should I remind you?", "ఎప్పుడు గుర్తు చేయాలి?", "ಯಾವಾಗ ನೆನಪಿಸಲಿ?", "कब याद दिलाऊँ?"), false); if (w == null) return nothing(); String t = w.span > 0 ? null : at(plan(Plan.REMIND, a, w));
    if (t == null) { plan(Plan.REMIND, a, w); return by("Okay, I'll remind you in " + When.span("en", w.span, false) + ": " + a + ".", "సరే, " + When.span("te", w.span, true) + " తర్వాత గుర్తు చేస్తాను: " + a + ".", "ಸರಿ, " + When.span("kn", w.span, true) + " ನಂತರ ನೆನಪಿಸ್ತೀನಿ: " + a + ".", "ठीक है, " + When.span("hi", w.span, true) + " बाद याद दिला दूँगा: " + a + "।"); }
    return by("Okay, I'll remind you " + t + ": " + a + ".", "సరే, " + t + " గుర్తు చేస్తాను: " + a + ".", "ಸರಿ, " + t + " ನೆನಪಿಸ್ತೀನಿ: " + a + ".", "ठीक है, " + t + " याद दिला दूँगा: " + a + "।");
  }
  /** What is planned, in words. */
  private String planned(String kind) {
    List<Plan.Item> l = Plan.all(s, kind); StringBuilder b = new StringBuilder(); long now = System.currentTimeMillis();
    if (kind.equals(Plan.TIMER)) { if (l.isEmpty()) return by("There's no timer running.", "టైమర్ ఏదీ లేదు.", "ಯಾವ ಟೈಮರೂ ಇಲ್ಲ.", "कोई टाइमर नहीं चल रहा।"); for (Plan.Item i : l) { long left = Math.max(1, (i.at - now) / 1000); b.append(b.length() > 0 ? " " : "").append(by(When.span("en", left, false) + " left" + (i.text.isEmpty() ? "" : " for " + i.text) + ".", "ఇంకా " + When.span("te", left, false) + " ఉంది.", "ಇನ್ನೂ " + When.span("kn", left, false) + " ಇದೆ.", "अभी " + When.span("hi", left, false) + " बाकी है।")); } return b.toString(); }
    for (Plan.Item i : l) b.append(b.length() > 0 ? ". " : "").append(at(i)).append(i.text.isEmpty() ? "" : ": " + i.text); boolean alarm = kind.equals(Plan.ALARM); String other = "";
    if (alarm) { AlarmManager.AlarmClockInfo n = s.getSystemService(AlarmManager.class).getNextAlarmClock(); boolean mine = n == null; for (Plan.Item i : Plan.all(s)) mine |= n != null && Math.abs(i.at - n.getTriggerTime()) < 2000; if (!mine) { Plan.Item x = new Plan.Item(); x.at = n.getTriggerTime(); other = by(" Your clock app has one " + at(x) + ".", " మీ క్లాక్ యాప్‌లో ఒకటి " + at(x) + " ఉంది.", " ನಿಮ್ಮ ಕ್ಲಾಕ್ ಆಪ್‌ನಲ್ಲಿ " + at(x) + " ಒಂದು ಇದೆ.", " आपके क्लॉक ऐप में एक " + at(x) + " है।"); } }
    if (l.isEmpty()) return !other.isEmpty() ? other.trim() : alarm ? by("You have no alarms.", "అలారం ఏదీ లేదు.", "ಯಾವ ಅಲಾರಮೂ ಇಲ್ಲ.", "कोई अलार्म नहीं है।") : by("You have no reminders.", "రిమైండర్ ఏదీ లేదు.", "ಯಾವ ರಿಮೈಂಡರೂ ಇಲ್ಲ.", "कोई रिमाइंडर नहीं है।");
    int n = l.size(); return (alarm ? by(n == 1 ? "You have one alarm " : "You have " + n + " alarms: ", "అలారం: ", "ಅಲಾರಂ: ", "अलार्म: ") : by(n == 1 ? "You have one reminder, " : "You have " + n + " reminders: ", "రిమైండర్: ", "ರಿಮೈಂಡರ್: ", "रिमाइंडर: ")) + b + "." + other;
  }
  private String cancel(String kind, String which) throws Exception {
    List<Plan.Item> l = Plan.all(s, kind); if (l.isEmpty()) return planned(kind); When w = which.isEmpty() ? null : When.of(which); if (l.size() > 1 && !which.isEmpty()) { List<Plan.Item> f = new ArrayList<>(); for (Plan.Item i : l) { Calendar t = Calendar.getInstance(); t.setTimeInMillis(i.at); if (w != null ? w.hour % 12 == t.get(Calendar.HOUR) % 12 && w.minute == t.get(Calendar.MINUTE) : Commands.like(Commands.squash(i.text), Commands.squash(which)) > .6) f.add(i); } if (!f.isEmpty()) l = f; }
    if (l.size() > 1 && !s.confirm("Delete all " + l.size() + " " + (kind.equals(Plan.ALARM) ? "alarms" : kind.equals(Plan.TIMER) ? "timers" : "reminders") + "?")) return by("Okay, I left them.", "సరే, అలాగే ఉంచాను.", "ಸರಿ, ಹಾಗೇ ಬಿಟ್ಟಿದ್ದೀನಿ.", "ठीक है, रहने दिया।");
    for (Plan.Item i : l) Plan.remove(s, i.id); return kind.equals(Plan.TIMER) ? by("Timer cancelled.", "టైమర్ ఆపేశాను.", "ಟೈಮರ್ ನಿಲ್ಲಿಸಿದೆ.", "टाइमर रद्द कर दिया।") : kind.equals(Plan.ALARM) ? by("Alarm cancelled.", "అలారం తీసేశాను.", "ಅಲಾರಂ ತೆಗೆದಿದ್ದೀನಿ.", "अलार्म हटा दिया।") : by("Reminder deleted.", "రిమైండర్ తీసేశాను.", "ರಿಮೈಂಡರ್ ತೆಗೆದಿದ್ದೀನಿ.", "रिमाइंडर हटा दिया।");
  }

  // ---- lists, news, the morning ----
  private String list(String what, String item, String name) throws Exception {
    if (what.contains(" ")) { item = what.substring(what.indexOf(' ') + 1).trim(); what = what.substring(0, what.indexOf(' ')); } if (name.isEmpty() && item.matches("shopping|to do|notes")) { name = item; item = ""; } if (name.isEmpty()) name = "shopping"; // Claude writes "add milk" and the list
    List<String> l = Life.list(s, name); boolean notes = name.equals("notes"); String te = notes ? "నోట్స్" : name.equals("shopping") ? "షాపింగ్ లిస్ట్" : "పనుల లిస్ట్", kn = notes ? "ನೋಟ್ಸ್" : name.equals("shopping") ? "ಶಾಪಿಂಗ್ ಲಿಸ್ಟ್" : "ಕೆಲಸಗಳ ಲಿಸ್ಟ್", hi = notes ? "नोट्स" : name.equals("shopping") ? "शॉपिंग लिस्ट" : "काम की लिस्ट", en = notes ? "notes" : name + " list";
    if (what.equals("add")) { if (item.matches("(?i).*(password|passcode|\\bpin\\b|\\botp\\b|\\bcvv\\b|card number).*|.*\\d{10,}.*")) throw new JarvisService.Sorry("I don't keep passwords, codes or long numbers."); if (item.isEmpty()) item = s.words(by("What should I add?", "ఏమి రాయాలి?", "ಏನು ಸೇರಿಸಲಿ?", "क्या जोड़ूँ?")); if (item == null) return by("Okay, I added nothing.", "సరే, ఏమీ రాయలేదు.", "ಸರಿ, ಏನೂ ಸೇರಿಸಿಲ್ಲ.", "ठीक है, कुछ नहीं जोड़ा।"); for (String x : Life.parts(name, item)) if (!l.contains(x)) l.add(x); Life.keep(s, name, l); return notes ? by("Noted.", "రాసుకున్నాను.", "ಬರೆದಿಟ್ಟಿದ್ದೀನಿ.", "लिख लिया।") : by("Added " + item + " to your " + en + ".", item + " " + te + "లో రాశాను.", item + " " + kn + "‌ಗೆ ಸೇರಿಸಿದ್ದೀನಿ.", item + " " + hi + " में जोड़ दिया।"); }
    if (what.equals("clear")) { if (l.isEmpty()) return empty(en, te, kn, hi); if (!s.confirm("Clear your " + en + "?")) return by("Okay, I left it.", "సరే, అలాగే ఉంచాను.", "ಸರಿ, ಹಾಗೇ ಬಿಟ್ಟಿದ್ದೀನಿ.", "ठीक है, रहने दिया।"); Life.keep(s, name, new ArrayList<>()); return by("Your " + en + " is empty now.", te + " ఇప్పుడు ఖాళీ.", kn + " ಈಗ ಖಾಲಿ.", hi + " अब खाली है।"); }
    if (what.equals("remove")) { String x = Commands.best(item, l, 0.7); if (x == null) x = Tongue.match(item, l); if (x == null) return by(item + " isn't on your " + en + ".", item + " " + te + "లో లేదు.", item + " " + kn + "‌ನಲ್ಲಿ ಇಲ್ಲ.", item + " " + hi + " में नहीं है।"); l.remove(x); Life.keep(s, name, l); return by("Removed " + x + ".", x + " తీసేశాను.", x + " ತೆಗೆದಿದ್ದೀನಿ.", x + " हटा दिया।"); }
    if (l.isEmpty()) return empty(en, te, kn, hi); String all = l.size() == 1 ? l.get(0) : by(String.join(", ", l.subList(0, l.size() - 1)) + " and " + l.get(l.size() - 1), String.join(", ", l), String.join(", ", l), String.join(", ", l)); return by("Your " + en + ": " + all + ".", te + ": " + all + ".", kn + ": " + all + ".", hi + ": " + all + "।");
  }
  private String empty(String en, String te, String kn, String hi) { return by("Your " + en + (en.equals("notes") ? " are" : " is") + " empty.", te + " ఖాళీగా ఉంది.", kn + " ಖಾಲಿ ಇದೆ.", hi + " खाली है।"); }
  private String news(String topic) throws Exception { List<String> l = Life.news(s.tongue(), topic, 3); if (l.isEmpty()) return by("I found no news about that.", "దాని గురించి వార్తలు దొరకలేదు.", "ಅದರ ಬಗ್ಗೆ ಸುದ್ದಿ ಸಿಗಲಿಲ್ಲ.", "इस बारे में कोई खबर नहीं मिली।"); return by("Here's the news. ", "ముఖ్యమైన వార్తలు. ", "ಮುಖ್ಯ ಸುದ್ದಿಗಳು. ", "मुख्य समाचार। ") + String.join(". ", l) + "."; }
  /** Good morning: the time, the weather, what is planned today, and two headlines. */
  private String brief() {
    Calendar now = Calendar.getInstance(), t = Calendar.getInstance(); int h = now.get(Calendar.HOUR_OF_DAY); String l = s.tongue(), c = When.clock(l, now), city = Brain.prefs(s).getString("city", ""); StringBuilder b = new StringBuilder(by((h < 12 ? "Good morning! " : h < 17 ? "Good afternoon! " : "Good evening! ") + "It's " + c + ".", (h < 12 ? "శుభోదయం! " : "నమస్తే! ") + "టైమ్ " + c + " అయింది.", (h < 12 ? "ಶುಭೋದಯ! " : "ನಮಸ್ಕಾರ! ") + "ಸಮಯ " + c + " ಆಗಿದೆ.", (h < 12 ? "सुप्रभात! " : "नमस्ते! ") + c + " बजे हैं।"));
    if (!city.isEmpty()) try { b.append(' ').append(Tongue.say(l, Brain.weather(city))); } catch (java.io.IOException e) { /* without the weather then */ }
    int n = 0; for (Plan.Item i : Plan.all(s)) { t.setTimeInMillis(i.at); if (i.kind.equals(Plan.REMIND) && t.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR) && t.get(Calendar.YEAR) == now.get(Calendar.YEAR) && n++ < 4) b.append(' ').append(by("Today " + at(i) + ": ", "ఈరోజు " + at(i) + ": ", "ಇವತ್ತು " + at(i) + ": ", "आज " + at(i) + ": ")).append(i.text).append('.'); }
    int p = s.getSystemService(BatteryManager.class).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY); if (p < 25) b.append(' ').append(Tongue.say(l, "Your battery is at " + p + " percent.")); try { List<String> x = Life.news(l, "", 2); if (!x.isEmpty()) b.append(by(" In the news: ", " వార్తల్లో: ", " ಸುದ್ದಿಯಲ್ಲಿ: ", " खबरों में: ")).append(String.join(". ", x)).append('.'); } catch (java.io.IOException e) { /* without the news then */ } return b.toString();
  }

  // ---- your messages ----
  private volatile Notes.Msg latest; // the last message it read to you: "reply" means this one
  /** Opens Android's own page for it. You switch it on there, Nikhil cannot. */
  private String allow() throws JarvisService.Sorry { s.go(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, new ComponentName(s, Notes.class).flattenToString())); return by("Please allow notifications for Nikhil on this page. Then I can do that.", "ఈ పేజీలో నిఖిల్‌కి నోటిఫికేషన్లు అనుమతించండి. అప్పుడు చేయగలను.", "ಈ ಪುಟದಲ್ಲಿ ನಿಖಿಲ್‌ಗೆ ನೋಟಿಫಿಕೇಶನ್ ಅನುಮತಿ ಕೊಡಿ. ಆಮೇಲೆ ಮಾಡ್ತೀನಿ.", "इस पेज पर निखिल को नोटिफिकेशन की अनुमति दीजिए। फिर मैं कर दूँगा।"); }
  private String read(String kind) throws Exception {
    if (!Notes.allowed(s)) return allow(); s.unlocked(); Notes n = Notes.me; List<Notes.Msg> l = n == null ? new ArrayList<>() : n.recent(kind); if (l.isEmpty()) return kind.equals("calls") ? by("You have no missed calls.", "మిస్డ్ కాల్స్ ఏమీ లేవు.", "ಮಿಸ್ಡ್ ಕಾಲ್ ಯಾವುದೂ ಇಲ್ಲ.", "कोई मिस्ड कॉल नहीं है।") : by("You have nothing new.", "కొత్తగా ఏమీ లేవు.", "ಹೊಸದು ಏನೂ ಇಲ್ಲ.", "कुछ नया नहीं है।");
    StringBuilder b = new StringBuilder(); int k = 0; String was = ""; for (Notes.Msg m : l) { if (k++ == 5) break; b.append(b.length() > 0 ? " " : "").append(m.app.equals(was) ? "" : m.app + ". ").append(m.who).append(": ").append(m.text.length() > 160 ? m.text.substring(0, 160) + "…" : m.text).append(m.text.matches(".*[.!?।]$") ? "" : "."); was = m.app; if (latest == null || k == 1) latest = m; } if (l.size() > 5) b.append(by(" And " + (l.size() - 5) + " more.", " ఇంకా " + (l.size() - 5) + " ఉన్నాయి.", " ಇನ್ನೂ " + (l.size() - 5) + " ಇವೆ.", " और " + (l.size() - 5) + " हैं।")); return b.toString();
  }
  private String reply(String who, String text) throws Exception {
    if (!Notes.allowed(s)) return allow(); s.unlocked(); Notes n = Notes.me; List<Notes.Msg> l = n == null ? new ArrayList<>() : n.recent("messages"); l.removeIf(m -> m.reply == null); Notes.Msg to = null; if (who.isEmpty()) { Notes.Msg x = latest; for (Notes.Msg m : l) if (x != null && m.who.equals(x.who) && m.pkg.equals(x.pkg)) { to = m; break; } if (to == null && l.size() == 1) to = l.get(0); } else { List<String> names = new ArrayList<>(); for (Notes.Msg m : l) names.add(m.who); String f = Commands.best(who, names, 0.7); if (f == null) f = Tongue.match(who, names); for (Notes.Msg m : l) if (to == null && m.who.equals(f)) to = m; }
    if (to == null) { if (!who.isEmpty()) throw new JarvisService.Retry("there is no message from " + who + " to answer, use message instead."); return by("Who should I reply to?", "ఎవరికి రిప్లై ఇవ్వాలి?", "ಯಾರಿಗೆ ರಿಪ್ಲೈ ಮಾಡಲಿ?", "किसको जवाब दूँ?"); }
    if (text.isEmpty()) text = s.words("What should I say to " + to.who + "?"); if (text == null) return "I didn't hear a message, so I stopped."; if (!s.confirm("Reply to " + to.who + " on " + to.app + ": " + text + "?")) return "Okay, I won't send it."; return n.answer(to, text) ? "Sent to " + to.who + "." : by("That message can't be answered any more.", "ఆ మెసేజ్‌కి ఇప్పుడు రిప్లై ఇవ్వలేను.", "ಆ ಮೆಸೇಜ್‌ಗೆ ಈಗ ರಿಪ್ಲೈ ಮಾಡಕ್ಕಾಗಲ್ಲ.", "उस मैसेज का अब जवाब नहीं दे सकता।");
  }

  // ---- the phone itself ----
  private String reject(AudioManager am) throws Exception {
    if (am.getMode() != AudioManager.MODE_RINGTONE) throw new JarvisService.Sorry("Nobody is calling right now."); if (s.checkSelfPermission(android.Manifest.permission.ANSWER_PHONE_CALLS) != android.content.pm.PackageManager.PERMISSION_GRANTED) throw new JarvisService.Sorry(by("Please allow answering calls in the Nikhil app first.", "ముందు నిఖిల్ యాప్‌లో కాల్స్ అనుమతి ఇవ్వండి.", "ಮೊದಲು ನಿಖಿಲ್ ಆಪ್‌ನಲ್ಲಿ ಕಾಲ್ ಅನುಮತಿ ಕೊಡಿ.", "पहले निखिल ऐप में कॉल की अनुमति दीजिए।"));
    s.getSystemService(android.telecom.TelecomManager.class).endCall(); return "Done.";
  }
  /** Rings loudly for ten seconds, so that you find the phone, and lights the torch. */
  private String find() throws Exception {
    boolean quiet = JarvisService.still(s); JarvisService.note("rings so that you find the phone" + (quiet ? ", silently" : "")); if (quiet) return ""; AudioManager am = s.getSystemService(AudioManager.class); int was = am.getStreamVolume(AudioManager.STREAM_ALARM); CameraManager cam = s.getSystemService(CameraManager.class); Ringtone r = RingtoneManager.getRingtone(s, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM));
    try { am.setStreamVolume(AudioManager.STREAM_ALARM, am.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0); r.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()); r.play(); for (int i = 0; i < 20; i++) { try { cam.setTorchMode("0", i % 2 == 0); } catch (android.hardware.camera2.CameraAccessException | RuntimeException e) { /* no light */ } Thread.sleep(500); } } finally { r.stop(); am.setStreamVolume(AudioManager.STREAM_ALARM, was, 0); try { cam.setTorchMode("0", false); } catch (android.hardware.camera2.CameraAccessException | RuntimeException e) { /* no light */ } } return by("Here I am.", "నేను ఇక్కడే ఉన్నాను.", "ನಾನು ಇಲ್ಲೇ ಇದ್ದೀನಿ.", "मैं यहाँ हूँ।");
  }
  private String bright(String a) throws Exception {
    if (!Settings.System.canWrite(s)) { s.unlocked(); if (!s.hands().bright(a)) throw new JarvisService.Retry("I couldn't find the brightness slider, use quicksettings."); return "Done."; }
    ContentResolver r = s.getContentResolver(); int most = 255, now = Settings.System.getInt(r, Settings.System.SCREEN_BRIGHTNESS, 100); Settings.System.putInt(r, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL); Settings.System.putInt(r, Settings.System.SCREEN_BRIGHTNESS, a.equals("up") ? Math.min(most, now + Math.max(20, now / 2)) : a.equals("down") ? Math.max(4, now * 3 / 5) : Math.max(3, Integer.parseInt(a) * most / 100)); return "Done.";
  }
  static final Map<String, String> TILES = new HashMap<>(); static { for (String[] x : new String[][]{{"wifi", "wi-?fi-?|wlan|internet"}, {"bluetooth", "bluetooth"}, {"data", "(mobile|cellular) (data|network).*|data( network.*)?"}, {"hotspot", ".*hotspot.*"}, {"airplane", "(air|aero)plane( mode)?|flight mode"}, {"dnd", "do not disturb|dnd"}, {"rotation", ".*(rotat|orientation|portrait).*"}, {"location", "location.*|gps"}, {"saver", "battery saver|power sav.*|low power.*"}, {"dark", "dark (mode|theme)"}, {"eye", "eye (protection|comfort).*|night light"}, {"nfc", "nfc.*"}, {"silent", "(silent|mute).*"}, {"vibrate", "vibrat.*"}}) TILES.put(x[0], x[1]); }
  /** The switches Android keeps for itself are pressed in the quick settings, the way you do it. */
  private String flip(String what, boolean on) throws Exception {
    if (what.matches("silent|vibrate")) try { s.getSystemService(AudioManager.class).setRingerMode(!on ? AudioManager.RINGER_MODE_NORMAL : what.equals("silent") ? AudioManager.RINGER_MODE_SILENT : AudioManager.RINGER_MODE_VIBRATE); return "Done."; } catch (SecurityException e) { /* then with the tile */ }
    s.unlocked(); String r = TILES.get(what); if (r == null) throw new JarvisService.Retry("I don't know that switch, use quicksettings."); String done = s.hands().tile(r, on); if (done == null) throw new JarvisService.Retry("that switch isn't in the quick settings, use settings."); return done.equals("was") ? by("It's already " + (on ? "on." : "off."), "అది ఇప్పటికే " + (on ? "ఆన్‌లో ఉంది." : "ఆఫ్‌లో ఉంది."), "ಅದು ಈಗಾಗಲೇ " + (on ? "ಆನ್ ಇದೆ." : "ಆಫ್ ಇದೆ."), "वह पहले से " + (on ? "ऑन है।" : "ऑफ़ है।")) : "Done.";
  }
  private String photo(String a) throws Exception {
    boolean front = a.equals("front"), video = a.equals("video"); s.go(new Intent(video ? MediaStore.INTENT_ACTION_VIDEO_CAMERA : MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).putExtra("android.intent.extras.CAMERA_FACING", front ? 1 : 0).putExtra("android.intent.extras.LENS_FACING_FRONT", front ? 1 : 0).putExtra("android.intent.extra.USE_FRONT_CAMERA", front)); Hands h = s.hands();
    for (int i = 0; i < 14; i++) { Thread.sleep(350); AccessibilityNodeInfo n = h.shutter(); if (n == null) continue; Thread.sleep(front ? 1500 : 700); n = h.shutter(); if (n != null && h.click(n)) return video ? by("Recording. Say stop when you're done.", "రికార్డ్ అవుతోంది.", "ರೆಕಾರ್ಡ್ ಆಗ್ತಿದೆ.", "रिकॉर्ड हो रहा है।") : "Done."; } return by("The camera is open.", "కెమెరా ఓపెన్ చేశాను.", "ಕ್ಯಾಮೆರಾ ಓಪನ್ ಮಾಡಿದ್ದೀನಿ.", "कैमरा खोल दिया।");
  }
}
