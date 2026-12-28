package com.jarvis.phone;
import android.graphics.*;
import android.os.SystemClock;
import android.view.View;

/** The face of Nikhil on the first page. The ring around it shows what it does: it rests, follows your voice, turns while it thinks, and waves while it speaks. */
final class Halo extends View {
  private static final int BARS = 72; private final Ui u; private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), pic = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
  private Bitmap face; private final float[] lev = new float[BARS / 2 + 1], show = new float[BARS / 2 + 1]; private float big, r, g, b, on; private long before, moved; private final boolean still;
  Halo(Ui u) {
    super(u.a); this.u = u; still = android.provider.Settings.Global.getFloat(u.a.getContentResolver(), android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1) == 0; int c = u.mood(1); r = Color.red(c); g = Color.green(c); b = Color.blue(c);
    try (java.io.InputStream in = u.a.getAssets().open("logo.png")) { face = BitmapFactory.decodeStream(in); } catch (java.io.IOException e) { /* the ring alone still works */ }
  }
  @Override protected void onDraw(Canvas c) {
    int m = JarvisService.running ? JarvisService.mode : 0; long now = SystemClock.uptimeMillis(); float dt = before == 0 ? .016f : Math.min(.1f, (now - before) / 1000f); before = now; double t = now / 1000.0; float x = getWidth() / 2f, y = getHeight() / 2f, max = Math.min(x, y), rad = max * .60f;
    int to = u.mood(m); float k = 1 - (float) Math.exp(-dt * 6); r += (Color.red(to) - r) * k; g += (Color.green(to) - g) * k; b += (Color.blue(to) - b) * k; int col = Color.rgb(Math.round(r), Math.round(g), Math.round(b)); on += ((m > 1 ? 1 : 0) - on) * k;
    float want = m == 2 ? Math.min(1, (float) Math.pow(JarvisService.level, .6) * 1.15f) : m == 4 ? (float) Math.abs(Math.sin(t * 7.3) * Math.sin(t * 2.9 + 1)) * .8f + .1f : 0; big += (want - big) * (1 - (float) Math.exp(-dt * (want > big ? 24 : 7)));
    if (now - moved > 28) { moved = now; System.arraycopy(lev, 0, lev, 1, lev.length - 1); lev[0] = big; } // the sound runs from the top down both sides
    float breath = still ? .5f : (float) (Math.sin(t * 1.5) * .5 + .5);
    p.setStyle(Paint.Style.FILL); p.setShader(new RadialGradient(x, y, max, new int[]{0, Ui.fade(col, (u.dark ? .42f : .26f) * (.45f + .35f * on + .3f * big + .12f * breath)), 0}, new float[]{.50f, .66f, 1}, Shader.TileMode.CLAMP)); c.drawCircle(x, y, max, p); p.setShader(null);
    if (face != null) { BitmapShader s = new BitmapShader(face, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP); Matrix z = new Matrix(); float f = 2 * rad / face.getWidth(); z.setScale(f, f); z.postTranslate(x - rad, y - rad); s.setLocalMatrix(z); pic.setShader(s); ColorMatrix grey = new ColorMatrix(); grey.setSaturation(m == 0 ? .15f : 1); pic.setColorFilter(new ColorMatrixColorFilter(grey)); c.drawCircle(x, y, rad, pic); }
    p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeWidth(max * .018f); p.setColor(Ui.fade(col, .35f + .3f * (1 - on))); c.drawCircle(x, y, rad + max * .055f, p);
    if (m == 3) { p.setStrokeWidth(max * .036f); for (int i = 0; i < 3; i++) { p.setColor(Ui.fade(col, 1 - i * .28f)); c.drawArc(x - rad - max * .055f, y - rad - max * .055f, x + rad + max * .055f, y + rad + max * .055f, (float) (t * 220 + i * 120) % 360, 62 + 26 * (float) Math.sin(t * 2.4 + i), false, p); } }
    else if (on > .02f) { p.setStrokeWidth(max * .026f); float in = rad + max * .11f; for (int i = 0; i < BARS; i++) { int j = Math.min(i, BARS - i); show[Math.min(j, show.length - 1)] = lev[Math.min(j, lev.length - 1)]; double a = Math.PI * 2 * i / BARS - Math.PI / 2; float l = max * (.012f + .235f * lev[Math.min(j, lev.length - 1)] * (.62f + .38f * (float) Math.abs(Math.sin(i * 1.7 + t * 3)))); float ca = (float) Math.cos(a), sa = (float) Math.sin(a); p.setColor(Ui.fade(col, on * (.45f + .55f * lev[Math.min(j, lev.length - 1)]))); c.drawLine(x + ca * in, y + sa * in, x + ca * (in + l), y + sa * (in + l), p); } }
    if (isShown() && !still) { if (m > 1 || on > .03f || Math.abs(Color.red(to) - r) > 2) postInvalidateOnAnimation(); else postInvalidateDelayed(90); } else if (still) postInvalidateDelayed(300); // quiet: saves the battery
  }
}
