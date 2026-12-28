package com.jarvis.phone;
import android.content.*;
import android.content.pm.*;
import android.database.Cursor;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import java.util.*;

final class Apps {
  private static volatile Map<String, String> known; private static volatile long at;
  /** The apps on this phone. Asking the phone takes a moment, so the list is kept and looked up again behind your back. */
  static Map<String, String> all(Context c) {
    Map<String, String> k = known; if (k == null) return look(c); long now = android.os.SystemClock.elapsedRealtime(); if (now - at > 20000) { at = now; Context a = c.getApplicationContext(); new Thread(() -> look(a), "apps").start(); } return k;
  }
  static Map<String, String> look(Context c) {
    Map<String, String> m = new TreeMap<>();
    PackageManager pm = c.getPackageManager();
    for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0))
      m.putIfAbsent(r.loadLabel(pm).toString(), r.activityInfo.packageName);
    if (!m.isEmpty()) { known = Collections.unmodifiableMap(m); at = android.os.SystemClock.elapsedRealtime(); } return m;
  }
  static String describe(Context c, String pkg) {
    try { PackageManager pm = c.getPackageManager(); return pkg + " " + pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)); }
    catch (PackageManager.NameNotFoundException e) { return pkg; }
  }
  /** Contact name to its different phone numbers. */
  static Map<String, List<String>> contacts(Context c) {
    Map<String, List<String>> m = new TreeMap<>();
    try (Cursor q = c.getContentResolver().query(Phone.CONTENT_URI, new String[]{Phone.DISPLAY_NAME, Phone.NUMBER}, null, null, null)) {
      while (q != null && q.moveToNext()) {
        if (q.getString(0) == null || q.getString(1) == null) continue;
        String num = q.getString(1).replaceAll("[^0-9+]", "");
        List<String> l = m.computeIfAbsent(q.getString(0), k -> new ArrayList<>());
        if (!num.isEmpty() && l.stream().noneMatch(x -> tail(x).equals(tail(num)))) l.add(num);
      }
    }
    return m;
  }
  static final String VOICE = "vnd.android.cursor.item/vnd.com.whatsapp.voip.call", VIDEO = "vnd.android.cursor.item/vnd.com.whatsapp.video.call";
  /** WhatsApp puts its own call entries into your contacts. The number of the one for this person, or -1. */
  static long whatsapp(Context c, String name, boolean video) {
    try (Cursor q = c.getContentResolver().query(android.provider.ContactsContract.Data.CONTENT_URI, new String[]{android.provider.ContactsContract.Data._ID}, android.provider.ContactsContract.Data.DISPLAY_NAME + "=? AND " + android.provider.ContactsContract.Data.MIMETYPE + "=?", new String[]{name, video ? VIDEO : VOICE}, null)) { return q != null && q.moveToFirst() ? q.getLong(0) : -1; }
  }
  static String tail(String n) { return n.length() > 10 ? n.substring(n.length() - 10) : n; }
}
