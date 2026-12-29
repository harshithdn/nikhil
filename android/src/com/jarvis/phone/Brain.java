package com.jarvis.phone;
import android.content.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

/** Understands free speech: Claude Code on this phone (in Termux, signed in by the user with their own subscription). */
final class Brain {
  static final class Off extends IOException { Off(String s) { super(s); } }
  private static final int PORT = 8765; static volatile String via = "";

  static SharedPreferences prefs(Context c) { return c.getSharedPreferences("j", 0); }
  static boolean alive() { try (Socket s = new Socket()) { s.connect(new InetSocketAddress("127.0.0.1", PORT), 800); return true; } catch (IOException e) { return false; } }
  static volatile Intent back;
  /** Claude runs inside Termux. If Android closed it, open Termux, which starts Claude and then opens Back to return to your app. */
  static synchronized boolean start(Context c) {
    if (alive()) return true; Intent i = c.getPackageManager().getLaunchIntentForPackage("com.termux"); if (i == null) return false;
    Hands h = Hands.me; android.view.accessibility.AccessibilityNodeInfo r = h == null ? null : h.getRootInActiveWindow(); String was = r == null ? "launcher" : String.valueOf(r.getPackageName());
    Intent b = was.contains("launcher") ? null : c.getPackageManager().getLaunchIntentForPackage(was); back = (b == null ? new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME) : b).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    JarvisService.heard = "Starting Claude, one moment"; (h != null ? h : c).startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); boolean up = false;
    try { for (int n = 0; n < 100 && !up; n++) { Thread.sleep(300); up = alive(); } } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    JarvisService.heard = ""; return up;
  }

  private static volatile int known; private static volatile long tried;
  /** Which helper runs in Termux: 2 also takes pictures and has a stronger Claude for hard jobs. */
  static int version() { if (known == 0 && android.os.SystemClock.elapsedRealtime() - tried > 60000) { tried = android.os.SystemClock.elapsedRealtime(); try { known = Integer.parseInt(http("http://127.0.0.1:" + PORT + "/version", (byte[]) null, 3000).trim()); } catch (IOException | NumberFormatException e) { /* the older one has no version */ } } return Math.max(1, known); }
  static String http(String url, String body, int wait, String... headers) throws IOException { return http(url, body == null ? null : body.getBytes(StandardCharsets.UTF_8), wait, headers); }
  private static String http(String url, byte[] body, int wait, String... headers) throws IOException {
    HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection(); h.setConnectTimeout(4000); h.setReadTimeout(wait);
    for (int i = 0; i + 1 < headers.length; i += 2) h.setRequestProperty(headers[i], headers[i + 1]);
    try {
      if (body != null) { h.setDoOutput(true); try (OutputStream o = h.getOutputStream()) { o.write(body); } }
      int code = h.getResponseCode(); try (InputStream in = code < 400 ? h.getInputStream() : h.getErrorStream()) {
        String s = in == null ? "" : new String(in.readAllBytes(), StandardCharsets.UTF_8); if (code >= 400) throw new IOException(code + " " + s.substring(0, Math.min(200, s.length()))); return s; }
    } finally { h.disconnect(); }
  }
  /** kind is "ask" or "deep" (return the JSON plan) or "web" (returns a spoken answer). A picture goes behind the words. */
  static String ask(Context c, String kind, String prompt, byte[] picture) throws IOException {
    File f = new File(c.getExternalFilesDir(null), "link.txt"); via = "";
    if (!f.exists()) throw new Off("Claude isn't set up on this phone yet.");
    String t = new String(java.nio.file.Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8).trim();
    byte[] words = prompt.getBytes(StandardCharsets.UTF_8), all = words; if (picture != null && version() > 1) { all = Arrays.copyOf(words, words.length + picture.length); System.arraycopy(picture, 0, all, words.length, picture.length); } String extra = String.valueOf(all.length - words.length);
    for (int go = 0; ; go++) try { String r = http("http://127.0.0.1:" + PORT + "/" + kind, all, kind.equals("deep") ? 60000 : 35000, "X-Nikhil", t, "X-Picture", extra); via = "Claude on this phone"; return r; }
    catch (SocketTimeoutException e) { throw new Off("Claude is taking too long. Please ask me again."); }
    catch (SocketException e) { known = 0; if (go > 0 || !start(c)) throw new Off("Claude isn't running on your phone. Open Termux once, then ask me again."); }
    catch (InterruptedIOException e) { Thread.currentThread().interrupt(); throw new Off(""); } // you said something new
    catch (IOException e) { String m = String.valueOf(e.getMessage()).toLowerCase(Locale.ROOT); if (Thread.currentThread().isInterrupted()) throw new Off("");
      throw new Off(m.contains("log in") || m.contains("login") || m.contains("401") ? "Claude needs you to sign in again. Open Termux." : m.contains("limit") ? "Your Claude subscription has reached its limit for now." : "Claude didn't answer. Please ask me again."); }
  }

  /** First JSON object in the answer; plain words become something to say. */
  static JSONObject plan(String s) {
    for (int i = s.indexOf('{'); i >= 0; i = s.indexOf('{', i + 1)) try { JSONObject o = (JSONObject) new JSONTokener(s.substring(i)).nextValue(); if (o.has("say") || o.has("do") || o.has("ignore")) return o; } catch (JSONException | ClassCastException e) { /* keep looking */ }
    try { return new JSONObject().put("say", s.trim()); } catch (JSONException e) { return new JSONObject(); }
  }

  private static final Map<String, Places> places = new java.util.concurrent.ConcurrentHashMap<>(); // looked up before
  /** Where a place is. Nikhil's own list first, then the free place search, with Indian places in front. Null when nobody knows it. */
  static Places place(String said) throws IOException {
    Places p = Places.find(said); if (p != null) return p; String k = Places.clean(said), l = Tongue.of(k); if (k.isEmpty()) return null; p = places.get(k); if (p != null) return p;
    for (String[] go : l.equals("en") ? new String[][]{{k, "en"}} : new String[][]{{k, l}, {Tongue.latin(k), "en"}}) try {
      JSONArray g = new JSONObject(http("https://geocoding-api.open-meteo.com/v1/search?count=10&language=" + go[1] + "&name=" + URLEncoder.encode(go[0], "UTF-8"), (byte[]) null, 8000)).optJSONArray("results"); if (g == null) continue; JSONObject best = null; double most = -1;
      for (int i = 0; i < g.length(); i++) { JSONObject x = g.getJSONObject(i); double same = Commands.like(x.optString("name").toLowerCase(Locale.ROOT), go[0].toLowerCase(Locale.ROOT)), w = (x.optDouble("population", 0) + 500) * (x.optString("country_code").equals("IN") ? 20 : 1) * (same > .95 ? 1 : same > .8 ? .05 : .0005); if (w > most) { most = w; best = x; } }
      if (best != null) { p = new Places(l.equals("en") ? best.getString("name") : k, best.getDouble("latitude"), best.getDouble("longitude")); places.put(k, p); return p; }
    } catch (JSONException e) { throw new IOException("weather"); } return null;
  }
  /** The chance of rain in percent today and tomorrow, and 1 when it rains right now. */
  static int[] rain(String city) throws IOException {
    try {
      Places p = place(city); if (p == null) throw new Off("I can't find a place called " + city + ".");
      JSONObject w = new JSONObject(http("https://api.open-meteo.com/v1/forecast?current=weather_code&daily=precipitation_probability_max&timezone=auto&forecast_days=2&latitude=" + p.lat + "&longitude=" + p.lon, (byte[]) null, 8000)); JSONArray d = w.getJSONObject("daily").getJSONArray("precipitation_probability_max"); int c = w.getJSONObject("current").getInt("weather_code");
      return new int[]{d.optInt(0), d.optInt(1), c > 50 && c < 68 || c > 79 && c < 83 || c > 94 ? 1 : 0};
    } catch (JSONException e) { throw new IOException("weather"); }
  }
  /** The weather at a place: now, and for today and tomorrow. */
  static final class Sky { String name; int now, code; final int[] low = new int[2], high = new int[2], rain = new int[2]; }
  /** Live weather from Open-Meteo, or null when nobody knows the place. Only the place is sent. */
  static Sky sky(String city) throws IOException {
    try {
      Places p = place(city); if (p == null) return null; JSONObject w = new JSONObject(http("https://api.open-meteo.com/v1/forecast?current=temperature_2m,weather_code&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max&timezone=auto&forecast_days=2&latitude=" + p.lat + "&longitude=" + p.lon, (byte[]) null, 8000)), n = w.getJSONObject("current"), d = w.getJSONObject("daily");
      Sky s = new Sky(); s.name = p.name; s.now = (int) Math.round(n.getDouble("temperature_2m")); s.code = n.getInt("weather_code"); for (int i = 0; i < 2; i++) { s.low[i] = (int) Math.round(d.getJSONArray("temperature_2m_min").getDouble(i)); s.high[i] = (int) Math.round(d.getJSONArray("temperature_2m_max").getDouble(i)); s.rain[i] = d.getJSONArray("precipitation_probability_max").optInt(i); } return s;
    } catch (JSONException e) { throw new IOException("weather"); }
  }
  /** One line about the weather for the first page. */
  static String weather(String city) throws IOException {
    try {
      Places p = place(city); if (p == null) return "I can't find a place called " + city + ".";
      JSONObject w = new JSONObject(http("https://api.open-meteo.com/v1/forecast?current=temperature_2m,weather_code&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max&timezone=auto&forecast_days=2&latitude=" + p.lat + "&longitude=" + p.lon, (byte[]) null, 8000));
      JSONObject n = w.getJSONObject("current"), d = w.getJSONObject("daily"); int c = n.getInt("weather_code");
      String sky = c == 0 ? "clear" : c < 4 ? "partly cloudy" : c < 50 ? "foggy" : c < 70 || c >= 80 && c < 85 ? "rainy" : c < 80 || c < 95 ? "snowy" : "stormy";
      return "In " + p.name + " it's " + Math.round(n.getDouble("temperature_2m")) + " degrees and " + sky + ". Tomorrow, " + Math.round(d.getJSONArray("temperature_2m_min").getDouble(1)) + " to " + Math.round(d.getJSONArray("temperature_2m_max").getDouble(1))
          + " degrees with a " + d.getJSONArray("precipitation_probability_max").optInt(1) + " percent chance of rain.";
    } catch (JSONException e) { throw new IOException("weather"); }
  }
}
