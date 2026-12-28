package com.jarvis.phone;
import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/** The voice assistant button of your earbuds talks to Nikhil, without saying its name. Useful while music plays. */
public class Call extends Activity {
  @Override protected void onCreate(Bundle b) {
    super.onCreate(b); JarvisService s = JarvisService.me; if (s != null) s.pressed();
    else if (!JarvisService.running && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) startForegroundService(new Intent(this, JarvisService.class)); finish();
  }
}
