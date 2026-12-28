package com.jarvis.phone;
import android.app.PendingIntent;
import android.content.*;
import android.os.Build;
import android.service.quicksettings.TileService;

/** The button in the quick settings: switches Nikhil on and off. */
public class Tile extends TileService {
  static void renew(Context c) { try { requestListeningState(c, new ComponentName(c, Tile.class)); } catch (RuntimeException e) { /* the button is not in use */ } }
  @Override public void onStartListening() { android.service.quicksettings.Tile t = getQsTile(); if (t == null) return; boolean on = JarvisService.running; t.setState(on ? android.service.quicksettings.Tile.STATE_ACTIVE : android.service.quicksettings.Tile.STATE_INACTIVE); t.setLabel("Nikhil"); if (Build.VERSION.SDK_INT >= 29) t.setSubtitle(on ? "Listening" : "Off"); t.updateTile(); }
  @Override public void onClick() {
    if (JarvisService.running) { stopService(new Intent(this, JarvisService.class)); return; } Intent i = new Intent(this, MainActivity.class).putExtra("start", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); // Android wants the app to be seen when the microphone starts
    if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(PendingIntent.getActivity(this, 60, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT)); else startActivityAndCollapse(i);
  }
}
