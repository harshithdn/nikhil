package com.jarvis.phone;
import android.content.Context;
import android.graphics.*;
import android.graphics.Matrix;
import android.hardware.*;
import android.opengl.*;
import android.os.SystemClock;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;
import static android.opengl.GLES30.*;

/** The 3D stage behind the app. It draws the files in ui/ the same way ui/scene.js does on the PC, and only while the app is on the screen. */
final class Scene extends GLSurfaceView implements GLSurfaceView.Renderer, SensorEventListener {
  // off, waiting, listening, thinking, speaking
  private static final float[][] A = {{.30f, .34f, .50f}, {.26f, .22f, 1}, {.05f, .55f, 1}, {1, .42f, .08f}, {1, .12f, .55f}}, B = {{.36f, .28f, .46f}, {.78f, .16f, .92f}, {.42f, .20f, 1}, {1, .10f, .42f}, {.40f, .18f, 1}};
  private static final float[] ENERGY = {0, .12f, .45f, 1, .65f}, POWER = {.12f, .8f, 1, 1, 1};
  volatile float scroll; static volatile float tiltX, tiltY; private static float sharp = .5f; private static boolean seenIntro;
  private final boolean still; private float restX, restY; private boolean rested;

  Scene(Context c) {
    super(c); still = android.provider.Settings.Global.getFloat(c.getContentResolver(), android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1) == 0;
    setEGLContextClientVersion(3); setEGLConfigChooser(8, 8, 8, 0, 0, 0); setPreserveEGLContextOnPause(true); setRenderer(this); setRenderMode(still ? RENDERMODE_WHEN_DIRTY : RENDERMODE_CONTINUOUSLY);
  }
  @Override public void onResume() { super.onResume(); rested = false; before = 0; SensorManager s = getContext().getSystemService(SensorManager.class); Sensor g = s.getDefaultSensor(Sensor.TYPE_GRAVITY); if (g != null && !still) s.registerListener(this, g, SensorManager.SENSOR_DELAY_GAME); }
  @Override public void onPause() { getContext().getSystemService(SensorManager.class).unregisterListener(this); super.onPause(); }
  /** Tilting the phone looks around the scene. The way it is held slowly becomes the new middle. */
  @Override public void onSensorChanged(SensorEvent e) {
    float x = e.values[0] / 9.8f, y = e.values[1] / 9.8f; if (!rested) { restX = x; restY = y; rested = true; } restX += (x - restX) * .004f; restY += (y - restY) * .004f;
    tiltX += (Math.max(-1, Math.min(1, (x - restX) * 2.2f)) - tiltX) * .12f; tiltY += (Math.max(-1, Math.min(1, (y - restY) * 2.2f)) - tiltY) * .12f;
  }
  @Override public void onAccuracyChanged(Sensor s, int i) {}

  private int main, blur, last, w, h; private int[][] t; private final Map<String, Integer> at = new HashMap<>(); // t: {texture, framebuffer, width, height}
  private int format = GL_R11F_G11F_B10F; private boolean ok;
  private int u(int p, String n) { return at.computeIfAbsent(p + n, k -> glGetUniformLocation(p, n)); }
  private String read(String f) throws IOException { try (InputStream in = getContext().getAssets().open(f)) { return new String(in.readAllBytes(), StandardCharsets.UTF_8); } }
  private int program(String frag) throws IOException {
    int p = glCreateProgram(); for (int i = 0; i < 2; i++) { int s = glCreateShader(i == 0 ? GL_VERTEX_SHADER : GL_FRAGMENT_SHADER); glShaderSource(s, read(i == 0 ? "flat.vert" : frag)); glCompileShader(s); int[] r = new int[1]; glGetShaderiv(s, GL_COMPILE_STATUS, r, 0); if (r[0] == 0) throw new IOException(frag + ": " + glGetShaderInfoLog(s)); glAttachShader(p, s); }
    glLinkProgram(p); int[] r = new int[1]; glGetProgramiv(p, GL_LINK_STATUS, r, 0); if (r[0] == 0) throw new IOException(frag + ": " + glGetProgramInfoLog(p)); return p;
  }
  private void picture(int unit, Bitmap b) {
    int[] n = new int[1]; glGenTextures(1, n, 0); glActiveTexture(GL_TEXTURE4 + unit); glBindTexture(GL_TEXTURE_2D, n[0]); Matrix m = new Matrix(); m.setScale(1, -1); GLUtils.texImage2D(GL_TEXTURE_2D, 0, Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, false), 0); glGenerateMipmap(GL_TEXTURE_2D);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR); glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR); glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE); glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
  }
  private Bitmap file(String f) throws IOException { try (InputStream in = getContext().getAssets().open(f)) { return BitmapFactory.decodeStream(in); } }
  @Override public void onSurfaceCreated(GL10 g, EGLConfig c) {
    try {
      at.clear(); t = null; main = program("scene.glsl"); blur = program("blur.glsl"); last = program("final.glsl"); picture(0, file("nikhil.webp")); picture(1, file("nikhil_map.png"));
      Bitmap b = Bitmap.createBitmap(1150, 230, Bitmap.Config.ARGB_8888); Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setColor(-1); p.setTypeface(Typeface.create("sans-serif-black", Typeface.NORMAL)); p.setTextSize(188); p.setLetterSpacing(.12f); p.setTextAlign(Paint.Align.CENTER); float k = p.measureText("NIKHIL"); if (k > 1060) p.setTextSize(188 * 1060 / k); new Canvas(b).drawText("NIKHIL", 586, 182, p); picture(2, b); ok = true;
    } catch (IOException | RuntimeException e) { ok = false; android.util.Log.e("Jarvis", "scene", e); JarvisService.note("scene: " + e.getMessage()); }
  }
  @Override public void onSurfaceChanged(GL10 g, int w, int h) { this.w = w; this.h = h; targets(); }
  private void targets() {
    if (t != null) for (int[] x : t) { glDeleteTextures(1, x, 0); glDeleteFramebuffers(1, x, 1); } int a = Math.round(w * sharp), b = Math.round(h * sharp); int[] div = {1, 4, 4, 12, 12, 12}; t = new int[6][];
    for (int i = 0; i < 6; i++) { int[] x = {0, 0, Math.max(8, a / div[i]), Math.max(8, b / div[i])}; glGenTextures(1, x, 0); glGenFramebuffers(1, x, 1); glActiveTexture(GL_TEXTURE0); glBindTexture(GL_TEXTURE_2D, x[0]); glTexStorage2D(GL_TEXTURE_2D, 1, format, x[2], x[3]);
      for (int k : new int[]{GL_TEXTURE_MIN_FILTER, GL_TEXTURE_MAG_FILTER}) glTexParameteri(GL_TEXTURE_2D, k, GL_LINEAR); for (int k : new int[]{GL_TEXTURE_WRAP_S, GL_TEXTURE_WRAP_T}) glTexParameteri(GL_TEXTURE_2D, k, GL_CLAMP_TO_EDGE); glBindFramebuffer(GL_FRAMEBUFFER, x[1]); glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, x[0], 0); t[i] = x; }
    if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE && format != GL_RGBA8) { format = format == GL_R11F_G11F_B10F ? GL_RGBA16F : GL_RGBA8; targets(); }
  }

  private final float[] a = A[0].clone(), b = B[0].clone(); private float energy, power = .12f, voice, slide, p1, p2, intro = seenIntro ? 1 : 0; private double time; private long before; private int frames; private long since;
  private void pass(int from, int to, float dx, float dy, float k) { int[] f = t[from], o = t[to]; into(o[1], o[2], o[3]); glActiveTexture(GL_TEXTURE0); glBindTexture(GL_TEXTURE_2D, f[0]); glUniform1i(u(blur, "X"), 0); glUniform2f(u(blur, "D"), dx / f[2], dy / f[3]); glUniform1f(u(blur, "K"), k); glDrawArrays(GL_TRIANGLES, 0, 3); }
  private void into(int f, int w, int h) { glBindFramebuffer(GL_FRAMEBUFFER, f); glViewport(0, 0, w, h); glClear(GL_COLOR_BUFFER_BIT); }
  @Override public void onDrawFrame(GL10 g) {
    if (!ok || t == null) { glClearColor(.02f, .01f, .05f, 1); glClear(GL_COLOR_BUFFER_BIT); return; }
    long now = SystemClock.elapsedRealtimeNanos(); float dt = before == 0 ? .016f : Math.min(.1f, (now - before) / 1e9f); before = now; int m = JarvisService.running ? JarvisService.mode : 0; float k = 1 - (float) Math.exp(-dt * 5);
    for (int i = 0; i < 3; i++) { a[i] += (A[m][i] - a[i]) * k; b[i] += (B[m][i] - b[i]) * k; } energy += (ENERGY[m] - energy) * k; power += (POWER[m] - power) * k; slide += (scroll - slide) * (1 - (float) Math.exp(-dt * 12));
    float said = m == 4 ? (float) Math.abs(Math.sin(time * 9.1) * Math.sin(time * 3.7 + 1) * .8 + Math.sin(time * 17) * .2) : m == 2 ? (float) Math.pow(JarvisService.level, .6) : 0; voice += (said - voice) * (1 - (float) Math.exp(-dt * (said > voice ? 26 : 9)));
    if (still) { intro = 1; time = 20; voice = 0; } else { time += dt; intro = Math.min(1, intro + dt / 2.6f); p1 += dt * (.28f + .85f * energy + .9f * voice); p2 += dt * (.40f + 1.5f * energy); } if (intro >= 1) seenIntro = true;
    glUseProgram(main); into(t[0][1], t[0][2], t[0][3]); glUniform2f(u(main, "R"), t[0][2], t[0][3]); glUniform1f(u(main, "T"), (float) (time % 3600)); glUniform2f(u(main, "P"), p1, p2); for (int i = 0; i < 3; i++) glUniform1i(u(main, "NMW".substring(i, i + 1)), 4 + i);
    glUniform4f(u(main, "E"), energy, voice, power, intro); glUniform4f(u(main, "C"), tiltX, tiltY, slide, .30f); glUniform3fv(u(main, "A"), 1, a, 0); glUniform3fv(u(main, "B"), 1, b, 0); glDrawArrays(GL_TRIANGLES, 0, 3);
    glUseProgram(blur); pass(0, 1, 2, 0, 1); pass(1, 2, 0, 1, 0); pass(2, 3, 1.6f, 0, 0); pass(3, 4, 0, 1, 0); pass(4, 5, 5, 0, 0); pass(5, 3, 9, 0, 0);
    glUseProgram(last); into(0, w, h); int[] from = {0, 2, 4, 3}; for (int i = 0; i < 4; i++) { glActiveTexture(GL_TEXTURE0 + i); glBindTexture(GL_TEXTURE_2D, t[from[i]][0]); glUniform1i(u(last, "XGWL".substring(i, i + 1)), i); }
    glUniform1f(u(last, "T"), (float) (time % 60)); glUniform4f(u(last, "S"), .35f * power, 1 - .62f * slide, 0, 0); glDrawArrays(GL_TRIANGLES, 0, 3);
    if (++frames == 45) { float ms = since == 0 ? 0 : (now - since) / 45e6f; since = now; frames = 0; if (ms > 0) { JarvisService.note("scene " + Math.round(ms * 10) / 10f + " ms a frame at " + sharp); if (ms > 19 && ms < 90 && sharp > .27f) { sharp -= ms > 30 ? .10f : .05f; targets(); } } }
  }
}
