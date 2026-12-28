package com.jarvis.phone;
import java.util.*;
public class TestCommands {
  static int bad;
  static void eq(String in, String want) { String[] g = Commands.parse(in); String s = g == null ? "null" : String.join("|", g); if (!s.equals(want)) { bad++; System.out.println("FAIL " + in + " -> " + s + " wanted " + want); } }
  static void ok(String n, boolean b) { if (!b) { bad++; System.out.println("FAIL " + n); } }
  public static void main(String[] a) {
    eq("open whatsapp", "open|whatsapp"); eq("open what's up", "open|whatsapp"); eq("go to home screen", "home"); eq("what time is it", "time");
    eq("stop", "stop"); eq("stop the music", "media|pause"); eq("play music", "play|"); eq("play the song", "play|"); eq("resume the song", "play|"); eq("play some music", "play|"); eq("play my music", "play|"); eq("gaana chalao", "play|"); eq("gana band karo", "media|pause"); eq("play music on vitune", "play|"); eq("open vitune and play music", "play|"); eq("resume", "media|play"); eq("open vitune", "play|"); eq("play", "media|play"); eq("play the video", "media|play"); eq("pause", "media|pause"); eq("play next song", "media|next"); eq("skip this song", "media|next"); eq("previous song", "media|previous"); eq("play songs by arijit singh", "play|arijit singh"); eq("play old hindi songs", "play|old hindi songs"); eq("play kesariya on vitune", "play|kesariya"); eq("play old hindi songs on youtube", "null"); eq("open youtube and play old hindi songs", "null"); eq("play kesariya", "null"); eq("call ravi", "call|ravi"); eq("message ravi", "message|ravi|"); eq("send a whatsapp message to ravi saying i am late", "message|ravi|i am late");
    eq("tell ravi on whatsapp that i am late", "message|ravi|i am late"); eq("search for packing tape on youtube", "search|packing tape|youtube");
    eq("search youtube for old songs", "search|old songs|youtube"); eq("turn off the torch", "torch|off"); eq("torch on", "torch|on"); eq("set a timer for twenty five minutes", "timer|25");
    eq("next song", "media|next"); eq("scroll down", "scroll|down"); eq("tap settings", "tap|settings"); eq("turn down the volume", "volume|down"); eq("sing me a song", "null");
    eq("open whatsapp and message ravi", "null"); eq("volume 40", "volume|40"); eq("set an alarm for 7 30 am", "alarm|7:30|"); eq("alarm at 9 pm", "alarm|21:00|"); eq("what's the weather in pune", "weather|pune"); eq("remember that i park on level 3", "remember|i park on level 3");
    eq("when i say movie time open youtube and volume 40", "routine|movie time|open youtube and volume 40"); eq("take a screenshot", "screenshot"); eq("open my last email", "null");
    ok("steps", Commands.steps("open youtube and volume 40").size() == 2); eq("navigate to pune station", "navigate|pune station"); ok("search inside an app", Commands.steps("open settings and search for battery") == null); ok("search in the browser", Commands.steps("open chrome and search for tape").size() == 2); ok("free speech", Commands.steps("like the first post and comment nice") == null);
    ok("yes", Commands.yes("yes send it")); ok("no", !Commands.yes("no")); ok("yes no", !Commands.yes("yes no wait")); ok("yesterday", !Commands.yes("yesterday")); ok("silence", !Commands.yes(""));
    ok("wake", Commands.WAKE.matcher("hey nikhil open").find()); ok("not wake", !Commands.WAKE.matcher("i told nikhil").find());
    List<String> n = Arrays.asList("WhatsApp", "YouTube", "Snapchat", "Settings", "Truecaller", "PhonePe", "Play Store");
    ok("snap chat", "Snapchat".equals(Commands.best("snap chat", n, .72))); ok("true caller", "Truecaller".equals(Commands.best("true caller", n, .72))); ok("rubbish", Commands.best("banana", n, .72) == null);
    for (String s : new String[]{"com.phonepe.app PhonePe", "net.one97.paytm Paytm", "com.google.android.apps.nbu.paisa.user GPay", "com.canarabank.mobility x", "com.mobile.canaraepassbook x"}) ok("blocks " + s, Commands.MONEY.matcher(s).find());
    for (String s : new String[]{"com.android.vending Play Store", "com.whatsapp WhatsApp", "com.google.android.youtube YouTube"}) ok("allows " + s, !Commands.MONEY.matcher(s).find());
    System.out.println(bad == 0 ? "command tests passed" : bad + " failed"); System.exit(bad);
  }
}
