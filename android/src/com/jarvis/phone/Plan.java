package com.jarvis.phone;
import android.app.*;
import android.content.*;
import android.net.Uri;
import java.util.*;
import org.json.*;

/** Alarms, timers and reminders. They stay on the phone, come back after a restart, and ring through Bell, also when the phone is locked. */
public class Plan extends BroadcastReceiver {
  static final String ALARM = "alarm", TIMER = "timer", REMIND = "remind";
  static final class Item {
    int id, naps; String kind = ALARM, text = "", again = "", lang = "en"; long at, span; // again: "", "daily" or "week1" (Sunday) to "week7". span: how long a timer runs, in seconds
    private JSONObject json() throws JSONException { return new JSONObject().put("id", id).put("naps", naps).put("kind", kind).put("text", text).put("again", again).put("lang", lang).put("at", at).put("span", span); }
    private static Item of(JSONObject o) { Item i = new Item(); i.id = o.optInt("id"); i.naps = o.optInt("naps"); i.kind = o.optString("kind", ALARM); i.text = o.optString("text"); i.again = o.optString("again"); i.lang = o.optString("lang", "en"); i.at = o.optLong("at"); i.span = o.optLong("span"); return i; }
  }
  /** Everything that is planned, the next one first. */
  static synchronized List<Item> all(Context c) {
    List<Item> l = new ArrayList<>(); try { JSONArray a = new JSONArray(Brain.prefs(c).getString("plan", "[]")); for (int i = 0; i < a.length(); i++) l.add(Item.of(a.getJSONObject(i))); } catch (JSONException e) { /* nothing planned */ } l.sort(Comparator.comparingLong(i -> i.at)); return l;
  }
  static List<Item> all(Context c, String kind) { List<Item> l = all(c); l.removeIf(i -> !i.kind.equals(kind)); return l; }
  private static synchronized void save(Context c, List<Item> l) { JSONArray a = new JSONArray(); try { for (Item i : l) a.put(i.json()); } catch (JSONException e) { return; } Brain.prefs(c).edit().putString("plan", a.toString()).commit(); } // at once: Android may stop the app right after it rang
  static Item add(Context c, String kind, String text, long at, String again, long span, String lang) { return add(c, kind, text, at, again, span, lang, 0); }
  /** naps: how often it rang already without an answer. */
  static synchronized Item add(Context c, String kind, String text, long at, String again, long span, String lang, int naps) {
    List<Item> l = all(c); Item i = new Item(); i.naps = naps; i.id = Brain.prefs(c).getInt("planned", 0) + 1; Brain.prefs(c).edit().putInt("planned", i.id).commit(); i.kind = kind; i.text = text; i.at = at; i.again = again; i.span = span; i.lang = lang; l.add(i); save(c, l); wind(c, i); JarvisService.note("planned " + kind + " " + i.id + " in " + (at - System.currentTimeMillis()) / 1000 + " s"); return i;
  }
  static synchronized void remove(Context c, int id) { List<Item> l = all(c); for (Item i : new ArrayList<>(l)) if (i.id == id) { l.remove(i); c.getSystemService(AlarmManager.class).cancel(ring(c, i)); } save(c, l); }
  private static PendingIntent ring(Context c, Item i) { return PendingIntent.getBroadcast(c, i.id, new Intent(c, Plan.class).setAction("ring").setData(Uri.parse("plan:" + i.id)).putExtra("id", i.id), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT); }
  private static void wind(Context c, Item i) {
    PendingIntent show = PendingIntent.getActivity(c, 7, new Intent(c, MainActivity.class).putExtra("tab", "plans"), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    if (i.kind.equals("routine")) try { c.getSystemService(AlarmManager.class).setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, i.at, ring(c, i)); return; } catch (SecurityException e) { /* the usual way then */ }
    try { c.getSystemService(AlarmManager.class).setAlarmClock(new AlarmManager.AlarmClockInfo(i.at, show), ring(c, i)); } catch (SecurityException e) { c.getSystemService(AlarmManager.class).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, i.at, ring(c, i)); }
  }
  /** The next time of something that comes back every day or every week. */
  private static long next(Item i, long now) { Calendar t = Calendar.getInstance(); t.setTimeInMillis(i.at); while (t.getTimeInMillis() <= now + 1000) t.add(Calendar.DATE, i.again.startsWith("week") ? 7 : 1); return t.getTimeInMillis(); }
  /** Gives everything to Android again, after a restart or a new version of the app. What was missed meanwhile rings now when it is a reminder. */
  static synchronized void renew(Context c) {
    long now = System.currentTimeMillis(); List<Item> l = all(c); boolean late = false; for (Item i : new ArrayList<>(l)) { if (i.at < now - 90000 && !i.again.isEmpty()) i.at = next(i, now); else if (i.at < now - 90000 && !i.kind.equals(REMIND)) { l.remove(i); continue; } else if (i.at < now) i.at = now + 4000; wind(c, i); } save(c, l);
  }
  @Override public void onReceive(Context c, Intent i) {
    if (!"ring".equals(i.getAction())) { renew(c); return; } int id = i.getIntExtra("id", 0); Item due = null;
    synchronized (Plan.class) { List<Item> l = all(c); for (Item x : new ArrayList<>(l)) if (x.id == id) { due = x; if (x.at > System.currentTimeMillis() + 30000) return; if (x.again.isEmpty()) l.remove(x); else { x.at = next(x, System.currentTimeMillis()); wind(c, x); } } save(c, l); }
    if (due != null && due.kind.equals("routine")) Routine.start(c, due.text); else if (due != null) Bell.ring(c, due);
  }
}
