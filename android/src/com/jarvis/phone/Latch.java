package com.jarvis.phone;
import android.content.*;
import android.security.keystore.*;
import java.security.*;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

/** Keeps this phone's PIN for "Nikhil, unlock". Off unless you switch it on and type the PIN in yourself, under Settings, Voice unlock. It is kept scrambled, with a key that never leaves the phone's security chip. It is never shown, logged, kept in the activity or sent anywhere, and Claude never gets it. One wrong try and it is thrown away. */
final class Latch {
  private static final String NAME = "latch"; private static final int ROOM = 20;
  /** So sure must the voice check be before Nikhil opens the phone. Somebody else's voice reached .27 in the tests, yours .4 and more. */
  static final double SURE = .42;
  static boolean has(Context c) { return Brain.prefs(c).contains(NAME); }
  /** Four to sixteen digits. */
  static boolean good(CharSequence s) { return s != null && s.length() >= 4 && s.length() <= 16 && s.toString().matches("[0-9]+"); }
  private static SecretKey key(boolean make) throws Exception {
    KeyStore k = KeyStore.getInstance("AndroidKeyStore"); k.load(null); java.security.Key old = k.getKey(NAME, null); if (old != null || !make) return (SecretKey) old;
    KeyGenerator g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore"); g.init(new KeyGenParameterSpec.Builder(NAME, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build()); return g.generateKey();
  }
  static boolean save(Context c, CharSequence pin) {
    if (!good(pin)) return false; byte[] b = new byte[ROOM]; b[0] = (byte) pin.length(); for (int i = 0; i < pin.length(); i++) b[i + 1] = (byte) (pin.charAt(i) - '0'); // always the same length, so that nobody can count the digits
    try { Cipher x = Cipher.getInstance("AES/GCM/NoPadding"); x.init(Cipher.ENCRYPT_MODE, key(true)); byte[] e = x.doFinal(b); Brain.prefs(c).edit().putString(NAME, Base64.getEncoder().encodeToString(x.getIV()) + ":" + Base64.getEncoder().encodeToString(e)).apply(); return true; }
    catch (Exception e) { JarvisService.note("the lock could not be kept: " + e.getClass().getSimpleName()); return false; } finally { Arrays.fill(b, (byte) 0); }
  }
  /** The digits, or null. Whoever gets them has to wipe them. */
  static byte[] open(Context c) {
    String s = Brain.prefs(c).getString(NAME, null); if (s == null) return null; byte[] b = null;
    try { String[] p = s.split(":"); SecretKey k = key(false); if (k == null) { forget(c); return null; } Cipher x = Cipher.getInstance("AES/GCM/NoPadding"); x.init(Cipher.DECRYPT_MODE, k, new GCMParameterSpec(128, Base64.getDecoder().decode(p[0]))); b = x.doFinal(Base64.getDecoder().decode(p[1])); return Arrays.copyOfRange(b, 1, 1 + b[0]); }
    catch (Exception e) { JarvisService.note("the lock could not be read: " + e.getClass().getSimpleName()); return null; } finally { if (b != null) Arrays.fill(b, (byte) 0); }
  }
  /** How to press the number keys: 0 the keys themselves, 1 a touch where they are. */
  static int way(Context c) { return Brain.prefs(c).getInt("latchway", 0); }
  /** Did it open the phone? When nothing happened twice in a row, the answer is false and it is thrown away, so that the phone never locks itself for long. */
  static boolean tried(Context c, boolean open) { int bad = open ? 0 : Brain.prefs(c).getInt("latchbad", 0) + 1; SharedPreferences.Editor e = Brain.prefs(c).edit().putInt("latchbad", bad); if (!open) e.putInt("latchway", 1 - way(c)); e.apply(); return bad < 2; }
  static void forget(Context c) { Brain.prefs(c).edit().remove(NAME).remove("latchbad").remove("latchway").apply(); try { KeyStore k = KeyStore.getInstance("AndroidKeyStore"); k.load(null); k.deleteEntry(NAME); } catch (Exception e) { /* there was none */ } }
}
