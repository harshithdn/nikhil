package com.jarvis.phone;
import com.sun.jna.*;
import java.util.*;

/** Runs small neural networks on this phone. It calls ONNX Runtime through its C functions; the numbers are their places in that library's table, which never change. */
final class Net implements AutoCloseable {
  private static final int MESSAGE = 2, ENV = 3, SESSION = 8, RUN = 9, OPTIONS = 10, QUIET = 22, THREADS = 24, TENSOR = 49, DATA = 51, MEMORY = 69, END_STATUS = 93, END_SESSION = 95, END_VALUE = 96, END_OPTIONS = 100, SETTING = 130;
  private static Pointer api, env, cpu; private static final Function[] table = new Function[140];
  private static Function f(int i) { Function x = table[i]; return x != null ? x : (table[i] = Function.getFunction(api.getPointer(8L * i))); }
  private static void go(int i, Object... a) { Pointer bad = f(i).invokePointer(a); if (bad != null) { String m = f(MESSAGE).invokeString(new Object[]{bad}, false); f(END_STATUS).invokeVoid(new Object[]{bad}); throw new IllegalStateException("network: " + m); } }
  private static Pointer made(int i, Object... a) { Memory o = new Memory(8); o.clear(); Object[] b = Arrays.copyOf(a, a.length + 1); b[a.length] = o; go(i, b); return o.getPointer(0); }
  private static synchronized void start() {
    if (cpu != null) return; Pointer base = NativeLibrary.getInstance("onnxruntime").getFunction("OrtGetApiBase").invokePointer(new Object[0]);
    api = Function.getFunction(base.getPointer(0)).invokePointer(new Object[]{23}); if (api == null) throw new IllegalStateException("network: wrong version"); env = made(ENV, 3, "nikhil"); cpu = made(MEMORY, 0, 0);
  }

  /** Numbers that stay in one place. The network reads them from there, so changing them costs nothing. */
  static final class Block { final Memory m; private Pointer v; Block(boolean whole, long... shape) { long n = 1; for (long s : shape) n *= s; m = new Memory(Math.max(8, n * (whole ? 8 : 4))); m.clear(); Memory d = new Memory(8L * shape.length); d.write(0, shape, 0, shape.length); start(); v = made(TENSOR, cpu, m, n * (whole ? 8 : 4), d, (long) shape.length, whole ? 7 : 1); } }

  private Pointer session; private final StringArray ins, outs; private final int in, out; private final Pointer[] kept; private final Memory give, take;
  /** The first input is new each time. The others are the network's memory: each output but the first goes back into the input of the same place. */
  Net(byte[] model, String[] in, String[] out) {
    start(); Pointer o = made(OPTIONS); go(QUIET, o, 3); go(THREADS, o, 1); go(SETTING, o, "session.intra_op.allow_spinning", "0"); Memory m = new Memory(model.length); m.write(0, model, 0, model.length); session = made(SESSION, env, m, (long) model.length, o); f(END_OPTIONS).invokeVoid(new Object[]{o});
    ins = new StringArray(in); outs = new StringArray(out); this.in = in.length; this.out = out.length; kept = new Pointer[in.length]; give = new Memory(8L * in.length); take = new Memory(8L * out.length);
  }
  /** Forgets what it heard before. */
  void reset() { for (int i = 0; i < kept.length; i++) if (kept[i] != null) { f(END_VALUE).invokeVoid(new Object[]{kept[i]}); kept[i] = null; } }
  /** One step. x: the inputs, the first with new numbers, the rest as they are at the start. Returns the first n numbers of the first output. */
  float[] step(Block[] x, int n) {
    if (session == null) return new float[n]; for (int i = 0; i < in; i++) give.setPointer(8L * i, kept[i] != null ? kept[i] : x[i].v); take.clear(); go(RUN, session, Pointer.NULL, ins, give, (long) in, outs, (long) out, take);
    Pointer first = take.getPointer(0); float[] r = made(DATA, first).getFloatArray(0, n); f(END_VALUE).invokeVoid(new Object[]{first}); for (int i = 1; i < out; i++) { if (kept[i] != null) f(END_VALUE).invokeVoid(new Object[]{kept[i]}); kept[i] = take.getPointer(8L * i); } return r;
  }
  @Override public void close() { reset(); if (session != null) f(END_SESSION).invokeVoid(new Object[]{session}); session = null; }
}
