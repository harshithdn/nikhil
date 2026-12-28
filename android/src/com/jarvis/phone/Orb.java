package com.jarvis.phone;
import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.View;

/** The small floating button: your character inside a ring of light that shows what Nikhil is doing. */
final class Orb extends View {
  static final int[] COLORS = {0xFF8C93B8, 0xFFA67BFF, 0xFF35B8FF, 0xFFFF9A3D, 0xFFFF4FA8}, SECOND = {0xFF5B6085, 0xFFFF4FD0, 0xFF8A5BFF, 0xFFFF3D6E, 0xFF8A5BFF};
  private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), pic = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG); private Bitmap face; private float lev;
  Orb(Context c) { super(c); try (java.io.InputStream in = c.getAssets().open("logo.png")) { face = BitmapFactory.decodeStream(in); } catch (java.io.IOException e) { /* the ring alone still works */ } }
  @Override protected void onDraw(Canvas c) {
    int m = JarvisService.running ? JarvisService.mode : 0; float x = getWidth() / 2f, y = getHeight() / 2f, max = Math.min(x, y), r = max * .74f; double t = SystemClock.uptimeMillis() / 1000.0;
    float want = m == 2 ? JarvisService.level : m == 4 ? (float) Math.abs(Math.sin(t * 9) * Math.sin(t * 3.7)) : 0; lev += (want - lev) * .45f;
    p.setStyle(Paint.Style.FILL); p.setShader(new RadialGradient(x, y, max, new int[]{0, Glass.fade(COLORS[m], m == 0 ? 0x30 : 0xB0), 0}, new float[]{.66f, .78f, 1}, Shader.TileMode.CLAMP)); c.drawCircle(x, y, max, p);
    if (face != null) { BitmapShader s = new BitmapShader(face, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP); Matrix k = new Matrix(); float z = 2 * r / face.getWidth(); k.setScale(z, z); k.postTranslate(x - r, y - r); s.setLocalMatrix(k); pic.setShader(s); ColorMatrix grey = new ColorMatrix(); grey.setSaturation(m == 0 ? .1f : 1); pic.setColorFilter(new ColorMatrixColorFilter(grey)); c.drawCircle(x, y, r, pic); }
    SweepGradient g = new SweepGradient(x, y, new int[]{COLORS[m], -1, SECOND[m], COLORS[m], SECOND[m], COLORS[m]}, null); Matrix k = new Matrix(); k.setRotate((float) (t * (m == 3 ? 260 : 60) % 360), x, y); g.setLocalMatrix(k); p.setShader(g); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(max * (.075f + .14f * lev)); c.drawCircle(x, y, r + max * (.03f + .07f * lev), p); p.setShader(null);
  }
}
