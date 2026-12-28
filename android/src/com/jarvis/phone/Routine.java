package com.jarvis.phone;
import android.app.*;
import android.content.*;
import java.util.*;
import org.json.*;

/** Several things with one sentence. Every step is a sentence that you could also say. A routine can also start by itself at a time you choose. */
final class Routine {
  String name = "", when = ""; int plan; List<String> steps = new ArrayList<>(); // when: "" or a time as in When, such as "daily 7:00". plan: its number in Plan
  static final String[][] IDEAS = {{"Good night", "Turn off the torch|Set the brightness to 10 percent|Put the phone on silent|Show my alarms"}, {"Morning news", "What's the weather today|Give me the news"}, {"Movie time", "Set the brightness to 80 percent|Turn on do not disturb|Open YouTube"}, {"Study time", "Turn on do not disturb|Set a timer for 45 minutes"}, {"I'm driving", "Set the volume to 80 percent|Play music|Open Maps"}};

  static synchronized List<Routine> all(Context c) {
    SharedPreferences p = Brain.prefs(c); List<Routine> l = new ArrayList<>(); try { JSONArray a = new JSONArray(p.getString("routines", "[]")); for (int i = 0; i < a.length(); i++) { JSONObject o = a.getJSONObject(i); Routine r = new Routine(); r.name = o.optString("name"); r.when = o.optString("when"); r.plan = o.optInt("plan"); JSONArray s = o.optJSONArray("steps"); for (int k = 0; s != null && k < s.length(); k++) r.steps.add(s.getString(k)); l.add(r); } } catch (JSONException e) { /* none */ }
    for (Map.Entry<String, ?> e : p.getAll().entrySet()) if (e.getKey().startsWith("r:")) { Routine r = new Routine(); r.name = e.getKey().substring(2); r.steps.addAll(split(String.valueOf(e.getValue()))); l.add(r); p.edit().remove(e.getKey()).apply(); save(c, l); } // from an older version
    return l;
  }
  private static void save(Context c, List<Routine> l) { JSONArray a = new JSONArray(); try { for (Routine r : l) a.put(new JSONObject().put("name", r.name).put("when", r.when).put("plan", r.plan).put("steps", new JSONArray(r.steps))); } catch (JSONException e) { return; } Brain.prefs(c).edit().putString("routines", a.toString()).apply(); }
  /** "open youtube and volume 40" is two steps, "play rock and roll" is one. */
  static List<String> split(String s) { List<String> l = new ArrayList<>(); for (String x : s.split(",? and then |,? then |, ")) { String[] p = x.trim().split(" and "); boolean all = p.length > 1; for (String y : p) all &= Commands.parse(y.trim()) != null; if (all) for (String y : p) l.add(y.trim()); else if (!x.trim().isEmpty()) l.add(x.trim()); } return l; }
  private static String key(String t) { return Commands.squash(Tongue.rough(t)); }
  /** The routine you mean with "good night" or "start good night". */
  static Routine find(Context c, String said) { String t = key(said), u = key(said.replaceAll("(?i)^(?:start|run|do|begin|activate)(?: the| my)? |(?: routine)$", "")); if (u.isEmpty()) return null; for (Routine r : all(c)) { String k = key(r.name); if (k.equals(t) || k.equals(u) || k.length() > 5 && Commands.like(k, u) >= .88) return r; } return null; }
  /** Saves it, in place of the one called old, and sets its time. */
  static synchronized void put(Context c, String old, Routine r) {
    List<Routine> l = all(c); for (Routine x : new ArrayList<>(l)) if (x.name.equalsIgnoreCase(old) || x.name.equalsIgnoreCase(r.name)) { if (x.plan != 0) Plan.remove(c, x.plan); l.remove(x); }
    r.plan = 0; When w = r.when.isEmpty() ? null : When.of(r.when); if (w != null) r.plan = Plan.add(c, "routine", r.name, w.next(Calendar.getInstance()).getTimeInMillis(), w.weekly ? "week" + w.week : "daily", 0, "en").id; l.add(r); save(c, l);
  }
  static synchronized void remove(Context c, String name) { List<Routine> l = all(c); for (Routine x : new ArrayList<>(l)) if (x.name.equalsIgnoreCase(name)) { if (x.plan != 0) Plan.remove(c, x.plan); l.remove(x); } save(c, l); }
  /** Its time has come. When Nikhil is off, Android does not let it start by itself, so it asks you. */
  static void start(Context c, String name) {
    if (JarvisService.me != null) { JarvisService.typed.offer(name); return; } if (JarvisService.still(c)) return; NotificationManager m = c.getSystemService(NotificationManager.class); m.createNotificationChannel(new NotificationChannel("routine", "Routines", NotificationManager.IMPORTANCE_DEFAULT));
    m.notify(9, new Notification.Builder(c, "routine").setSmallIcon(c.getResources().getIdentifier("i_voice", "drawable", c.getPackageName())).setContentTitle("Time for \"" + name + "\"").setContentText("Nikhil is off. Tap to switch it on and start.").setAutoCancel(true).setContentIntent(PendingIntent.getActivity(c, 9, new Intent(c, MainActivity.class).putExtra("start", true).putExtra("run", name), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT)).build());
  }
}
