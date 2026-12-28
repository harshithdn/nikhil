package com.jarvis.phone;
import android.app.*;
import android.content.*;
import android.media.MediaMetadata;
import android.media.session.*;
import android.os.*;
import android.service.notification.*;
import java.util.*;

/** Reads your messages to you and answers them, but only when you ask. You allow it in Settings, on Android's own page. Payment and banking apps are left out, codes are hidden, and nothing is kept. */
public class Notes extends NotificationListenerService {
  static volatile Notes me;
  static final class Msg { String app = "", pkg = "", who = "", text = ""; long at; Notification.Action reply; }
  @Override public void onListenerConnected() { me = this; } @Override public void onListenerDisconnected() { me = null; }
  static boolean allowed(Context c) { return c.getSystemService(NotificationManager.class).isNotificationListenerAccessGranted(new ComponentName(c, Notes.class)); }
  private static String text(Bundle b, String k) { CharSequence s = b.getCharSequence(k); return s == null ? "" : s.toString().replaceAll("\\s+", " ").trim(); }
  /** The newest first. kind: "" for everything, "messages" for people who wrote, "calls" for missed calls, or the name of an app. */
  List<Msg> recent(String kind) {
    List<Msg> l = new ArrayList<>(); Set<String> seen = new HashSet<>(); StatusBarNotification[] all; try { all = getActiveNotifications(); } catch (RuntimeException e) { return l; } if (all == null) return l;
    for (StatusBarNotification s : all) {
      Notification n = s.getNotification(); String p = s.getPackageName(), name = Apps.describe(this, p).replace(p, "").trim(); if (p.equals(getPackageName()) || Commands.MONEY.matcher(p + " " + name).find() || (n.flags & (Notification.FLAG_ONGOING_EVENT | Notification.FLAG_FOREGROUND_SERVICE | Notification.FLAG_GROUP_SUMMARY)) != 0) continue;
      String cat = String.valueOf(n.category), title = text(n.extras, Notification.EXTRA_TITLE), body = text(n.extras, Notification.EXTRA_BIG_TEXT); if (body.isEmpty()) body = text(n.extras, Notification.EXTRA_TEXT); if (cat.matches("transport|service|progress|sys|status") || title.isEmpty() && body.isEmpty()) continue;
      Notification.Action reply = null; if (n.actions != null) for (Notification.Action a : n.actions) if (a.getRemoteInputs() != null && a.getRemoteInputs().length > 0) reply = a;
      boolean call = cat.equals("missed_call") || (title + " " + body).toLowerCase(Locale.ROOT).contains("missed call"), chat = reply != null || cat.equals("msg") || n.extras.containsKey(Notification.EXTRA_MESSAGES) || p.matches(".*(mms|messaging|sms).*"); if (kind.equals("calls") ? !call : kind.equals("messages") ? !chat || call : kind.equals("sms") ? !p.matches(".*(mms|messaging|sms).*") : !kind.isEmpty() && !name.toLowerCase(Locale.ROOT).contains(kind)) continue;
      Parcelable[] parts = n.extras.getParcelableArray(Notification.EXTRA_MESSAGES); List<Notification.MessagingStyle.Message> m = parts == null ? new ArrayList<>() : Notification.MessagingStyle.Message.getMessagesFromBundleArray(parts); if (m.isEmpty()) { Msg x = new Msg(); x.who = title; x.text = body; x.at = s.getPostTime(); l.add(fill(x, name, p, reply, seen)); continue; }
      for (int i = Math.max(0, m.size() - 3); i < m.size(); i++) { Msg x = new Msg(); android.app.Person who = m.get(i).getSenderPerson(); x.who = who == null || who.getName() == null ? title : String.valueOf(who.getName()); String group = text(n.extras, Notification.EXTRA_CONVERSATION_TITLE); if (!group.isEmpty() && !group.equals(x.who)) x.who += " in " + group; x.text = String.valueOf(m.get(i).getText()); x.at = m.get(i).getTimestamp(); l.add(fill(x, name, p, reply, seen)); }
    }
    l.removeIf(Objects::isNull); l.sort((a, b) -> Long.compare(b.at, a.at)); return l;
  }
  private static Msg fill(Msg x, String app, String pkg, Notification.Action reply, Set<String> seen) { x.app = app; x.pkg = pkg; x.reply = reply; x.text = Hands.tidy(x.text); return seen.add(x.who + "|" + x.text) ? x : null; }
  /** Answers through the message itself, the way the button in the notification does. */
  boolean answer(Msg m, String text) {
    if (m.reply == null) return false; Intent i = new Intent(); Bundle b = new Bundle(); for (RemoteInput r : m.reply.getRemoteInputs()) b.putCharSequence(r.getResultKey(), text); RemoteInput.addResultsToIntent(m.reply.getRemoteInputs(), i, b);
    try { m.reply.actionIntent.send(this, 0, i); return true; } catch (PendingIntent.CanceledException e) { return false; }
  }
  /** Moves what plays now by so many seconds. False when that is not possible. */
  static boolean seek(Context c, int by) {
    if (!allowed(c)) return false; try { for (MediaController m : c.getSystemService(MediaSessionManager.class).getActiveSessions(new ComponentName(c, Notes.class))) { PlaybackState p = m.getPlaybackState(); if (p == null || p.getState() != PlaybackState.STATE_PLAYING && p.getState() != PlaybackState.STATE_PAUSED || (p.getActions() & PlaybackState.ACTION_SEEK_TO) == 0) continue; long at = p.getPosition(); if (p.getState() == PlaybackState.STATE_PLAYING) at += (long) ((SystemClock.elapsedRealtime() - p.getLastPositionUpdateTime()) * p.getPlaybackSpeed()); m.getTransportControls().seekTo(Math.max(0, at + by * 1000L)); return true; } } catch (SecurityException e) { /* taken away again */ } return false;
  }
  /** The song that plays now, "title by artist", or null. */
  static String playing(Context c) {
    if (!allowed(c)) return null; try { for (MediaController m : c.getSystemService(MediaSessionManager.class).getActiveSessions(new ComponentName(c, Notes.class))) { MediaMetadata d = m.getMetadata(); if (d == null) continue; String t = d.getString(MediaMetadata.METADATA_KEY_TITLE), a = d.getString(MediaMetadata.METADATA_KEY_ARTIST); if (t != null && !t.isEmpty()) return a == null || a.isEmpty() ? t : t + " by " + a; } } catch (SecurityException e) { /* taken away again */ } return "";
  }
}
