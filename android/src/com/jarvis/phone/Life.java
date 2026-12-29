package com.jarvis.phone;
import android.content.Context;
import java.io.IOException;
import java.net.URLEncoder;
import java.util.*;
import java.util.regex.*;
import org.json.*;

/** Everyday knowledge without Claude: lists and notes kept on the phone, the news, live scores and the meaning of a word. Only the topic or the word itself is sent. */
final class Life {
  // ---- lists and notes ----
  static synchronized List<String> list(Context c, String name) { List<String> l = new ArrayList<>(); try { JSONArray a = new JSONArray(Brain.prefs(c).getString("list:" + name, "[]")); for (int i = 0; i < a.length(); i++) l.add(a.getString(i)); } catch (JSONException e) { /* empty */ } return l; }
  static synchronized void keep(Context c, String name, List<String> l) { Brain.prefs(c).edit().putString("list:" + name, new JSONArray(l).toString()).apply(); }
  /** "milk, eggs and bread" are three things on a shopping list, but one note. */
  static List<String> parts(String name, String t) {
    List<String> l = new ArrayList<>(); for (String x : name.equals("notes") ? new String[]{t} : t.split(",| and | మరియు | ಮತ್ತು | और ")) { x = x.trim(); if (x.isEmpty()) continue; String[] w = x.split("\\s+"); boolean each = w.length > 1 && !x.matches("(?i)butter ?milk|milk tea|tea milk"); for (String y : w) each &= THINGS.contains(y.toLowerCase(Locale.ROOT).replaceAll("(?<=[a-z]{2})(?:e?s)$", "")); if (each) l.addAll(Arrays.asList(w)); else l.add(x); } return l;
  }
  /** Spoken lists have no commas: "milk eggs and bread" are three things, "green tea" is one. */
  private static final Set<String> THINGS = new HashSet<>(Arrays.asList(("milk egg bread rice sugar salt onion tomato tomatoe potato potatoe oil butter curd ghee dal atta flour tea coffee soap shampoo toothpaste water biscuit chocolate banana apple orange mango grape lemon chicken mutton fish paneer cheese garlic ginger chilli chili carrot spinach wheat batterie tissue pen pencil notebook medicine "
      + "పాలు గుడ్లు బ్రెడ్ బియ్యం ఉల్లిపాయలు టమాటాలు బంగాళదుంపలు నూనె పంచదార చక్కెర ఉప్పు పెరుగు నెయ్యి పప్పు సబ్బు ಹಾಲು ಮೊಟ್ಟೆ ಬ್ರೆಡ್ ಅಕ್ಕಿ ಈರುಳ್ಳಿ ಟೊಮೆಟೊ ಆಲೂಗಡ್ಡೆ ಎಣ್ಣೆ ಸಕ್ಕರೆ ಉಪ್ಪು ಮೊಸರು ತುಪ್ಪ ಬೇಳೆ ಸೋಪು दूध अंडे अंडा ब्रेड चावल प्याज टमाटर आलू तेल चीनी नमक मक्खन दही घी दाल आटा चाय साबुन").split(" ")));

  // ---- news ----
  private static final String[][] TALK = {{"en", "en-IN"}, {"te", "te"}, {"hi", "hi"}, {"kn", "kn"}};
  /** The headlines of now, at most n. topic: "" for the main ones. */
  static List<String> news(String l, String topic, int n) throws IOException {
    String t = topic.toLowerCase(Locale.ROOT); for (String[] x : new String[][]{{"telugu", "te"}, {"hindi", "hi"}, {"kannada", "kn"}, {"english", "en"}}) if (t.equals(x[0])) { l = x[1]; t = ""; } String url;
    if (t.isEmpty() && l.equals("kn")) url = "https://kannada.oneindia.com/rss/feeds/kannada-news-fb.xml"; else { String at = "en-IN"; for (String[] x : TALK) if (x[0].equals(l) && !l.equals("kn")) at = x[1]; String end = "hl=" + at + "&gl=IN&ceid=IN:" + (at.equals("en-IN") ? "en" : at); url = t.isEmpty() ? "https://news.google.com/rss?" + end : "https://news.google.com/rss/search?q=" + URLEncoder.encode(t + " when:2d", "UTF-8") + "&" + end; }
    List<String> out = new ArrayList<>(); for (String x : titles(Brain.http(url, null, 9000, "User-Agent", "Mozilla/5.0"))) { x = x.replaceFirst("\\s[-|–]\\s[^-|–]{2,40}$", "").trim(); if (x.length() > 12 && !out.contains(x)) out.add(x); if (out.size() == n) break; } return out;
  }
  static List<String> titles(String xml) { List<String> l = new ArrayList<>(); Matcher m = Pattern.compile("<item>.*?<title>(.*?)</title>", Pattern.DOTALL).matcher(xml); while (m.find()) l.add(plain(m.group(1))); return l; }
  static String plain(String s) { s = s.replaceAll("(?s)<!\\[CDATA\\[(.*?)\\]\\]>", "$1").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'").replace("&nbsp;", " ").replace("&amp;", "&"); Matcher m = Pattern.compile("&#(\\d{2,5});").matcher(s); StringBuffer b = new StringBuffer(); while (m.find()) m.appendReplacement(b, Matcher.quoteReplacement(String.valueOf((char) Integer.parseInt(m.group(1))))); return m.appendTail(b).toString().replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ").trim(); }

  // ---- cricket ----
  private static final Pattern HOME = Pattern.compile("(?i)\\b(india|sunrisers|chennai super|royal challengers|mumbai indians|kolkata knight|rajasthan royals|delhi capitals|punjab kings|gujarat titans|lucknow super)");
  /** What is being played now, India first. Null when there is nothing. */
  static List<String> score() throws IOException {
    List<String> l = titles(Brain.http("https://static.cricinfo.com/rss/livescores.xml", null, 9000, "User-Agent", "Mozilla/5.0")), out = new ArrayList<>(); l.sort((a, b) -> rank(b) - rank(a)); for (String x : l) { if (out.size() == 3 || !out.isEmpty() && rank(x) < rank(l.get(0)) - 1) break; out.add(speak(x)); } return out;
  }
  private static final Pattern BIG = Pattern.compile("(?:India|Australia|England|South Africa|New Zealand|Pakistan|Sri Lanka|Bangladesh|West Indies|Afghanistan|Zimbabwe|Ireland|Super Kings|Indians|Royal Challengers|Knight Riders|Sunrisers|Royals|Capitals|Titans|Super Giants|Punjab Kings).* v .*(?:India|Australia|England|South Africa|New Zealand|Pakistan|Sri Lanka|Bangladesh|West Indies|Afghanistan|Zimbabwe|Ireland|Super Kings|Indians|Royal Challengers|Knight Riders|Sunrisers|Royals|Capitals|Titans|Super Giants|Punjab Kings).*");
  private static int rank(String x) { return (BIG.matcher(x).matches() ? 3 : 0) + (HOME.matcher(x.replaceAll("\\(.*?\\)", "")).find() ? 4 : 0) + (x.contains("*") ? 2 : 0) + (x.matches(".*\\d/\\d.*|.*\\d{2,}.*") ? 3 : 0); }
  /** "India 245/6 * v Australia 321/10 " is spoken as "India 245 for 6, batting now, against Australia 321 all out". */
  static String speak(String x) { return x.replaceAll("(\\d+(?:/\\d)?) \\s*&\\s* (\\d+/10)\\b", "$2 & $1").replaceAll("(\\d+)/10\\b", "$1 all out").replaceAll("(\\d+)/(\\d+)", "$1 for $2").replaceAll("\\s*\\*", ", batting now,").replaceAll("\\s+v\\s+", " against ").replaceAll("\\s*&\\s*", " and ").replaceAll("\\s+,", ",").replaceAll("\\s+", " ").replaceAll("[, ]+$", "").trim() + "."; }

  // ---- facts and money ----
  private static final String CLIENT = "VoiceAssistant/1.0 (Android)";
  /** The first two sentences of the encyclopedia about this, in the language you speak. Null when it has no page that clearly fits. Only the words you asked about are sent. */
  static String about(String l, String what) throws IOException {
    JSONObject o; String t, x; try { JSONArray p = new JSONObject(Brain.http("https://" + l + ".wikipedia.org/w/api.php?action=query&format=json&formatversion=2&redirects=1&generator=search&gsrlimit=1&prop=extracts%7Cpageprops&exintro=1&explaintext=1&exsentences=3&ppprop=disambiguation&gsrsearch=" + URLEncoder.encode(what, "UTF-8"), null, 5000, "User-Agent", CLIENT)).getJSONObject("query").getJSONArray("pages"); o = p.getJSONObject(0); t = o.getString("title"); x = o.optString("extract"); } catch (JSONException e) { return null; }
    if (o.has("pageprops") || x.length() < 30 || !fits(what, t) && !(what.trim().indexOf(' ') < 0 && Arrays.asList(plainWords(x.substring(0, Math.min(170, x.length())))).contains(plainWords(what)[0]))) return null; return brief(x); // "gst" is not in the title, but in the first words
  }
  /** Is this page about what was asked? "sachin tendulkar" fits "Sachin Tendulkar", "black hole" does not fit "Black Hole Sun". */
  static boolean fits(String what, String title) {
    Set<String> a = new HashSet<>(Arrays.asList(plainWords(what))), b = new HashSet<>(Arrays.asList(plainWords(title.replaceAll("\\(.*?\\)", "")))); if (a.isEmpty() || b.isEmpty()) return false; int both = 0; for (String x : a) for (String y : b) if (x.equals(y) || x.length() > 3 && y.length() > 3 && Commands.like(x, y) >= .72) { both++; break; } return both * 2 >= a.size() + b.size() - 1 || both == a.size() && b.size() <= a.size() + 2 && a.size() > 1;
  }
  private static String[] plainWords(String t) { return Tongue.rough(t).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]", " ").replaceAll("\\b(the|a|an|of|and)\\b", " ").trim().split("\\s+"); }
  /** Without what stands in brackets, and at most two sentences. */
  static String brief(String x) {
    for (int i = 0; i < 4; i++) x = x.replaceAll("\\s*[(\\[][^()\\[\\]]*[)\\]]", ""); x = x.replaceAll("\\s+", " ").replaceAll("\\s+([,.;])", "$1").trim(); StringBuilder b = new StringBuilder(); int n = 0; for (String y : x.split("(?<=[^A-Z][.!?।])\\s+(?=\\S)")) { if (n == 2 || n > 0 && b.length() + y.length() > 330) break; b.append(n++ > 0 ? " " : "").append(y); } return b.length() > 480 ? b.substring(0, Math.max(200, b.lastIndexOf(" ", 480))) + "." : b.toString();
  }
  /** How much one of this money is worth in the other, from the central banks. Kept for six hours. 0 when it is not known. */
  static double rate(Context c, String from, String to) throws IOException {
    String k = "rate " + from + to; android.content.SharedPreferences p = Brain.prefs(c); String[] was = p.getString(k, "").split(" "); long now = System.currentTimeMillis(); if (was.length == 2 && now - Long.parseLong(was[0]) < 6 * 3600000L) return Double.parseDouble(was[1]);
    try { double r = new JSONObject(Brain.http("https://api.frankfurter.dev/v2/rate/" + from + "/" + to, null, 6000, "User-Agent", CLIENT)).getDouble("rate"); p.edit().putString(k, now + " " + r).apply(); return r; } catch (JSONException e) { return 0; } catch (IOException e) { if (String.valueOf(e.getMessage()).matches("4\\d\\d.*")) return 0; throw e; }
  }

  // ---- words ----
  /** What an English word means, or null when the dictionary does not know it. */
  static String meaning(String word) throws IOException {
    try { JSONArray m = new JSONArray(Brain.http("https://api.dictionaryapi.dev/api/v2/entries/en/" + URLEncoder.encode(word, "UTF-8").replace("+", "%20"), null, 8000)).getJSONObject(0).getJSONArray("meanings"); JSONObject f = m.getJSONObject(0); return word + ", " + f.optString("partOfSpeech") + ": " + f.getJSONArray("definitions").getJSONObject(0).getString("definition"); }
    catch (JSONException e) { return null; } catch (IOException e) { if (String.valueOf(e.getMessage()).startsWith("404")) return null; throw e; }
  }
}
