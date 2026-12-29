package com.jarvis.phone;
import android.content.Context;
import android.media.*;
import android.os.*;
import java.util.*;

/** Earbuds and headsets. Nikhil hears you and talks to you through them. Bluetooth earbuds cannot play music and listen at the same time, so while something plays the phone's own microphone listens. */
final class Buds {
  static volatile int use; // 0: as it fits, 1: only the phone's own microphone, 2: only theirs, both for a lesson
  static volatile boolean on, may = true; // on: their microphone is in use now. may: you allow it under Settings
  private final AudioManager am; private final AudioRecord mic; private final Handler main = new Handler(Looper.getMainLooper()); private volatile AudioDeviceInfo buds; private volatile long quiet, wait, asked, button; private boolean checked, played;
  private final AudioDeviceCallback seen = new AudioDeviceCallback() { @Override public void onAudioDevicesAdded(AudioDeviceInfo[] a) { look(); } @Override public void onAudioDevicesRemoved(AudioDeviceInfo[] a) { look(); } };
  private final AudioManager.AudioPlaybackCallback play = new AudioManager.AudioPlaybackCallback() { @Override public void onPlaybackConfigChanged(List<AudioPlaybackConfiguration> l) {
    for (AudioPlaybackConfiguration c : l) { int u = c.getAudioAttributes().getUsage(); if (u == AudioAttributes.USAGE_MEDIA || u == AudioAttributes.USAGE_GAME || u == AudioAttributes.USAGE_UNKNOWN) { quiet = SystemClock.elapsedRealtime(); played = true; if (on && quiet > button && use != 2) leave("something plays"); return; } } } };

  Buds(Context c, AudioRecord mic) { am = c.getSystemService(AudioManager.class); this.mic = mic; am.registerAudioDeviceCallback(seen, main); am.registerAudioPlaybackCallback(play, main); look(); }
  private void look() {
    if (Build.VERSION.SDK_INT < 31) return; AudioDeviceInfo f = null; for (AudioDeviceInfo d : am.getAvailableCommunicationDevices()) if (d.getType() == AudioDeviceInfo.TYPE_BLE_HEADSET || d.getType() == AudioDeviceInfo.TYPE_BLUETOOTH_SCO && f == null) f = d;
    if ((f == null) != (buds == null)) { JarvisService.note("earbuds " + (f != null)); wait = SystemClock.elapsedRealtime() + 1500; played = false; } buds = f; if (f == null && on) leave("they left");
  }
  boolean connected() { return buds != null; }
  /** Called about once a second. playing: music, a video or a held song. calm: nobody talks to Nikhil now. Changing the microphone swallows a second or two, so it never happens in the middle of a talk. */
  synchronized void tick(boolean playing, boolean calm) {
    long now = SystemClock.elapsedRealtime(); boolean pressed = now < button; if (playing && !pressed) { quiet = now; played = true; } AudioDeviceInfo b = buds; boolean want = use != 0 ? use == 2 && b != null : may && b != null && am.getMode() == AudioManager.MODE_NORMAL && (pressed || now > wait && now - quiet > (played ? 6000 : 2500)); if (Build.VERSION.SDK_INT < 31) return; // a short pause between two videos is not worth switching
    if (want && !on) { if (!calm && !pressed && use == 0) return;
      boolean ok = am.setCommunicationDevice(b); JarvisService.note("earbuds microphone asked: " + ok); if (!ok) { wait = now + 60000; return; } asked = now; checked = false; on = true;
      for (AudioDeviceInfo d : am.getDevices(AudioManager.GET_DEVICES_INPUTS)) if (d.getType() == b.getType()) mic.setPreferredDevice(d);
    } else if (!want && on) leave("not now");
    else if (on && !checked && now - asked > 3500) { checked = true; boolean ok = listening(); JarvisService.note("the earbuds answered: " + ok); if (!ok) { leave("they did not answer"); wait = now + 120000; } }
  }
  private boolean listening() { AudioDeviceInfo r = mic.getRoutedDevice(); int t = r == null ? 0 : r.getType(); return t == AudioDeviceInfo.TYPE_BLUETOOTH_SCO || t == AudioDeviceInfo.TYPE_BLE_HEADSET; }
  /** You pressed their button: use their microphone at once, also while a song is held. Comes back when they listen, or after three seconds. */
  void now() { if (buds == null) return; button = SystemClock.elapsedRealtime() + 25000; tick(false, true); for (int i = 0; on && !listening() && i < 30; i++) SystemClock.sleep(100); SystemClock.sleep(150); }
  /** For a lesson: their microphone or the phone's own. Waits until it really is that one. */
  boolean take(boolean theirs) { use = theirs ? 2 : 1; tick(false, true); for (int i = 0; i < 60 && (theirs ? on && !listening() : listening()); i++) SystemClock.sleep(100); SystemClock.sleep(theirs ? 500 : 250); return theirs ? on && listening() : !on; }
  /** The held song goes on, so the earbuds have to go back to music. */
  void song() { button = 0; quiet = SystemClock.elapsedRealtime(); played = true; leave("the song goes on"); }
  private synchronized void leave(String why) { if (!on) return; on = false; mic.setPreferredDevice(null); if (Build.VERSION.SDK_INT >= 31) am.clearCommunicationDevice(); JarvisService.note("earbuds microphone let go: " + why); }
  /** True when sound goes into your ears, so that the phone's microphone does not hear it. */
  boolean inEars() {
    List<AudioDeviceInfo> l = Build.VERSION.SDK_INT >= 33 ? am.getAudioDevicesForAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build()) : Arrays.asList(am.getDevices(AudioManager.GET_DEVICES_OUTPUTS));
    for (AudioDeviceInfo d : l) switch (d.getType()) { case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP: case AudioDeviceInfo.TYPE_BLUETOOTH_SCO: case AudioDeviceInfo.TYPE_BLE_HEADSET: case AudioDeviceInfo.TYPE_WIRED_HEADSET: case AudioDeviceInfo.TYPE_WIRED_HEADPHONES: case AudioDeviceInfo.TYPE_USB_HEADSET: return true; default: } return false;
  }
  /** While their microphone is in use, sound only reaches them as in a phone call. */
  AudioAttributes voice() { return new AudioAttributes.Builder().setUsage(on ? AudioAttributes.USAGE_VOICE_COMMUNICATION : AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build(); }
  void close() { am.unregisterAudioDeviceCallback(seen); am.unregisterAudioPlaybackCallback(play); leave("Nikhil stops"); }
}
