package com.jarvis.phone;
import android.graphics.*;
import android.graphics.drawable.*;

/** A pane of coloured glass with a bright edge, or (solid) a raised, glossy button with a picture on it. */
final class Glass extends Drawable {
  private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); private final float r, d; private final int from, to; private final boolean solid; private final Drawable icon;
  Glass(float density, float radius, int tint) { this(density, radius, tint, tint, false, null); }
  Glass(float density, float radius, int from, int to, boolean solid, Drawable icon) { d = density; r = radius * density; this.from = from; this.to = to; this.solid = solid; this.icon = icon; if (icon != null) icon.setTint(-1); }
  static int fade(int c, int alpha) { return c & 0xFFFFFF | alpha << 24; }
  @Override public void draw(Canvas c) {
    RectF b = new RectF(getBounds()); if (b.isEmpty()) return; float in = solid ? 6 * d : d; b.inset(in, in); float r = Math.min(this.r, b.height() / 2); p.setStyle(Paint.Style.FILL);
    if (solid) {
      p.setShader(new LinearGradient(b.left, b.top, b.right, b.bottom, from, to, Shader.TileMode.CLAMP)); p.setShadowLayer(5 * d, 0, 2 * d, fade(to, 0xC0)); c.drawRoundRect(b, r, r, p); p.clearShadowLayer();
      p.setShader(new LinearGradient(0, b.top, 0, b.top + b.height() * .55f, new int[]{0x8CFFFFFF, 0x26FFFFFF, 0}, null, Shader.TileMode.CLAMP)); c.drawRoundRect(b.left + 2 * d, b.top + 2 * d, b.right - 2 * d, b.bottom - 2 * d, Math.max(0, r - 2 * d), Math.max(0, r - 2 * d), p);
      p.setShader(new LinearGradient(0, b.bottom - b.height() * .3f, 0, b.bottom, 0, 0x40000020, Shader.TileMode.CLAMP)); c.drawRoundRect(b, r, r, p);
    } else {
      p.setShader(null); p.setColor(0x800C0720); c.drawRoundRect(b, r, r, p); p.setColor(-1);
      p.setShader(new LinearGradient(b.left, b.top, b.right, b.bottom, new int[]{0x38FFFFFF, 0x0FFFFFFF, fade(from, 0x3D)}, null, Shader.TileMode.CLAMP)); c.drawRoundRect(b, r, r, p);
      p.setShader(new RadialGradient(b.centerX(), b.bottom, Math.max(b.width() * .6f, 1), fade(from, 0x52), fade(from, 0), Shader.TileMode.CLAMP)); c.drawRoundRect(b, r, r, p);
    }
    p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.2f * d); p.setShader(new LinearGradient(b.left, b.top, b.right, b.bottom, new int[]{0xCCFFFFFF, 0x26FFFFFF, fade(from, 0xB0)}, null, Shader.TileMode.CLAMP)); c.drawRoundRect(b, r, r, p); p.setShader(null);
    if (icon != null) { int k = Math.round(Math.min(b.width(), b.height()) * .27f), x = Math.round(b.centerX()), y = Math.round(b.centerY()); icon.setBounds(x - k, y - k + Math.round(2 * d), x + k, y + k + Math.round(2 * d)); icon.setTint(0x59000020); icon.draw(c); icon.setBounds(x - k, y - k, x + k, y + k); icon.setTint(-1); icon.draw(c); }
  }
  @Override public void setAlpha(int a) {} @Override public void setColorFilter(ColorFilter f) {} @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
