package com.jarvis.phone;

/** Tells a voice from other sounds, such as a fan, rain or traffic, so that Nikhil knows when you start and stop talking. A small network (Silero) on this phone; it does not know words. */
final class Talk implements AutoCloseable {
  private static final int N = 512; // 32 ms
  private final Net net; private final Net.Block[] in = {new Net.Block(false, 1, N), new Net.Block(false, 2, 1, 64), new Net.Block(false, 2, 1, 64)}; private final float[] x = new float[N]; private int have;
  /** How sure it is that somebody talks now, from 0 to 1. */
  float now;
  /** The same as yes or no. It starts at one level and ends at a lower one, so that it does not flicker. */
  boolean on;
  Talk(byte[] model) { net = new Net(model, new String[]{"x", "h", "c"}, new String[]{"prob", "new_h", "new_c"}); }
  void reset() { have = 0; now = 0; on = false; net.reset(); }
  /** Takes the next sound. lift: how much louder to make a quiet or distant voice. */
  void add(short[] b, int n, float lift) { for (int i = 0; i < n; i++) { x[have++] = Math.max(-1, Math.min(1, b[i] * lift / 32768f)); if (have == N) { have = 0; in[0].m.write(0, x, 0, N); now = net.step(in, 1)[0]; on = now > (on ? .35f : .5f); } } }
  @Override public void close() { net.close(); }
}
