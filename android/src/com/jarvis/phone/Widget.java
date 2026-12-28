package com.jarvis.phone;
import android.app.PendingIntent;
import android.appwidget.*;
import android.content.*;
import android.widget.RemoteViews;

/** Nikhil on your home screen: a big button to talk, and four things you use a lot. */
public class Widget extends AppWidgetProvider {
  private static int id(Context c, String type, String n) { return c.getResources().getIdentifier(n, type, c.getPackageName()); }
  private static PendingIntent does(Context c, int n, String action, String words) {
    Intent i = new Intent(c, JarvisService.class).setAction(action).putExtra("words", words); return PendingIntent.getForegroundService(c, 40 + n, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
  }
  @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { for (int w : ids) m.updateAppWidget(w, look(c)); }
  private static RemoteViews look(Context c) {
    RemoteViews v = new RemoteViews(c.getPackageName(), id(c, "layout", "widget")); boolean on = JarvisService.running; v.setTextViewText(id(c, "id", "state"), on ? "Say \"Nikhil\" or tap to talk" : "Off. Tap to switch it on");
    v.setOnClickPendingIntent(id(c, "id", "talk"), does(c, 0, "talk", "")); v.setOnClickPendingIntent(id(c, "id", "open"), PendingIntent.getActivity(c, 50, new Intent(c, MainActivity.class), PendingIntent.FLAG_IMMUTABLE)); String[][] q = {{"a", "Play music"}, {"b", "Good morning"}, {"d", "Torch"}, {"e", "Give me the news"}}; for (int i = 0; i < q.length; i++) v.setOnClickPendingIntent(id(c, "id", q[i][0]), does(c, i + 1, "do", q[i][1])); return v;
  }
  /** Shows whether Nikhil is on. */
  static void renew(Context c) { AppWidgetManager m = AppWidgetManager.getInstance(c); if (m == null) return; int[] ids = m.getAppWidgetIds(new ComponentName(c, Widget.class)); if (ids.length > 0) m.updateAppWidget(ids, look(c)); }
}
