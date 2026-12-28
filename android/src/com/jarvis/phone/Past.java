package com.jarvis.phone;
import android.content.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;
import org.json.*;

/** What you said and what Nikhil did, and your corrections. It stays in the app's own folder on this phone. You can switch it off or clear it under Privacy. */
final class Past {
  static final class Item { long at; String said = "", reply = "", lang = "en"; boolean ok = true; }
  private static final Pattern SECRET = Pattern.compile("(?i)\\b(password|passcode|pin|otp|cvv|card number)\\b|పాస్‌?వర్డ్|ಪಾಸ್‌?ವರ್ಡ್|पासवर्ड|పిన్|ಪಿನ್|पिन");
  private static List<Item> all; // the newest first
  private static File file(Context c) { return new File(c.getFilesDir(), "past.json"); }
  static synchronized List<Item> all(Context c) {
    if (all == null) { all = new ArrayList<>(); try { JSONArray a = new JSONArray(new String(Files.readAllBytes(file(c).toPath()), StandardCharsets.UTF_8)); for (int i = 0; i < a.length(); i++) { JSONObject o = a.getJSONObject(i); Item x = new Item(); x.at = o.optLong("at"); x.said = o.optString("said"); x.reply = o.optString("reply"); x.lang = o.optString("lang", "en"); x.ok = o.optBoolean("ok", true); all.add(x); } } catch (IOException | JSONException e) { /* nothing yet */ } }
    return new ArrayList<>(all);
  }
  private static void save(Context c) {
    JSONArray a = new JSONArray(); try { for (Item x : all) a.put(new JSONObject().put("at", x.at).put("said", x.said).put("reply", x.reply).put("lang", x.lang).put("ok", x.ok)); File t = new File(c.getFilesDir(), "past.new"); Files.write(t.toPath(), a.toString().getBytes(StandardCharsets.UTF_8)); Files.move(t.toPath(), file(c).toPath(), StandardCopyOption.REPLACE_EXISTING); } catch (IOException | JSONException e) { JarvisService.note("past: " + e); }
  }
  /** Nothing with a password in it is kept, and codes are hidden. */
  static synchronized void add(Context c, String said, String reply, String lang, boolean ok) {
    if (!Brain.prefs(c).getBoolean("keep", true) || JarvisService.still(c) && !new File(c.getExternalFilesDir(null), "past").exists() || SECRET.matcher(said + " " + reply).find()) return;
    all(c); Item x = new Item(); x.at = System.currentTimeMillis(); x.said = said; x.reply = reply.replaceAll("\\b\\d(?:[ -]?\\d){11,18}\\b", "[number hidden]"); x.lang = lang; x.ok = ok; all.add(0, x); while (all.size() > 400 || !all.isEmpty() && all.get(all.size() - 1).at < x.at - 30L * 86400000) all.remove(all.size() - 1); save(c);
  }
  static synchronized void remove(Context c, long at) { all(c); all.removeIf(x -> x.at == at); save(c); }
  static synchronized void clear(Context c) { all = new ArrayList<>(); file(c).delete(); }

  // ---- your corrections: what was written down, and what you had really said ----
  private static JSONObject fixes(Context c) { try { return new JSONObject(Brain.prefs(c).getString("fixes", "{}")); } catch (JSONException e) { return new JSONObject(); } }
  private static String key(String t) { return t.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{M}\\p{N}' ]", " ").replaceAll("\\s+", " ").trim(); }
  static String meant(Context c, String heard) { String x = fixes(c).optString(key(heard), ""); return x.isEmpty() ? null : x; }
  static void fix(Context c, String heard, String said) { if (key(heard).isEmpty() || key(said).isEmpty() || key(heard).equals(key(said))) return; JSONObject o = fixes(c); try { o.put(key(heard), said.trim()); } catch (JSONException e) { return; } Brain.prefs(c).edit().putString("fixes", o.toString()).apply(); JarvisService.note("corrected: " + key(heard) + " is " + said); }
  static void unfix(Context c, String heard) { JSONObject o = fixes(c); o.remove(key(heard)); Brain.prefs(c).edit().putString("fixes", o.toString()).apply(); }
  static Map<String, String> all_fixes(Context c) { Map<String, String> m = new LinkedHashMap<>(); JSONObject o = fixes(c); for (Iterator<String> i = o.keys(); i.hasNext(); ) { String k = i.next(); m.put(k, o.optString(k)); } return m; }
}
