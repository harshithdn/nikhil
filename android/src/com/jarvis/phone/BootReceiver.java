package com.jarvis.phone;
import android.app.*;
import android.content.*;

/** Android does not let an app switch the microphone on by itself after a restart, so offer a one-tap start. */
public class BootReceiver extends BroadcastReceiver {
  @Override public void onReceive(Context c, Intent i) {
    if (!Intent.ACTION_BOOT_COMPLETED.equals(i.getAction())) return;
    NotificationManager n = c.getSystemService(NotificationManager.class);
    n.createNotificationChannel(new NotificationChannel("boot", "Start after restart", NotificationManager.IMPORTANCE_HIGH));
    PendingIntent p = PendingIntent.getActivity(c, 1, new Intent(c, MainActivity.class).putExtra("start", true), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    n.notify(2, new Notification.Builder(c, "boot").setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentTitle("Tap to start Nikhil")
        .setContentText("Your phone was restarted.").setContentIntent(p).setAutoCancel(true).build());
  }
}
