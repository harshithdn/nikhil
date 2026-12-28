package com.jarvis.phone;
import java.util.*;
import java.util.regex.*;

/** Works out sums that are said in words: "25 percent of 480", "twelve plus thirty", "100 divided by 7". Plain Java, so it can be tested on the PC. */
final class Sum {
  /** The sum in signs, or null when this is no sum. */
  static String of(String t) {
    String x = " " + t.replaceFirst("^(?:what's|what is|whats|how much is|calculate|work out|tell me|solve|compute)(?: the answer (?:of|to))? ", "").replaceAll("\\b(?:equals?|equal to|is how much|please)\\b", " ") + " ";
    x = x.replaceAll("(\\d) point (\\d)", "$1.$2").replaceAll("\\bsquare root of\\b", " sqrt ").replaceAll("\\b(?:multiplied by|times|into|x)\\b", " * ").replaceAll("\\b(?:divided by|by|over)\\b", " / ").replaceAll("\\bplus\\b|\\band\\b(?= \\d+ (?:is|equals))", " + ").replaceAll("\\bminus\\b", " - ").replaceAll("\\bpercent(?:age)? of\\b", " / 100 * ").replaceAll("\\bsquared?\\b", " ^ 2 ").replaceAll("\\bcubed?\\b", " ^ 3 ").replaceAll("\\bto the power(?: of)?\\b", " ^ ");
    StringBuilder b = new StringBuilder(); List<String> words = new ArrayList<>(); for (String w : x.trim().split("\\s+")) { if (w.isEmpty()) continue; if (w.matches("[-+*/^]|sqrt|\\d+(?:\\.\\d+)?")) { if (!put(b, words)) return null; b.append(' ').append(w); } else words.add(w); } if (!put(b, words)) return null;
    String s = b.toString().trim(); return s.matches("(?:sqrt )?\\d+(?:\\.\\d+)?(?: (?:[-+*/^] (?:sqrt )?\\d+(?:\\.\\d+)?))+|sqrt \\d+(?:\\.\\d+)?") ? s : null;
  }
  private static boolean put(StringBuilder b, List<String> w) {
    if (w.isEmpty()) return true; long sum = 0, part = 0; for (String x : w) { if (x.equals("and")) continue; if (x.equals("hundred")) { part = Math.max(1, part) * 100; continue; } if (x.matches("thousand|lakhs?|million|crores?")) { sum += Math.max(1, part) * (x.equals("thousand") ? 1000L : x.startsWith("lakh") ? 100000L : x.equals("million") ? 1000000L : 10000000L); part = 0; continue; } int n = Commands.number(x); if (n < 0 || x.equals("a")) return false; part += n; }
    w.clear(); b.append(' ').append(sum + part); return true;
  }
  /** The answer in words you can say, or null when it has none. */
  static String answer(String s) {
    List<Double> n = new ArrayList<>(); List<String> op = new ArrayList<>(); boolean root = false; for (String w : s.split(" ")) { if (w.equals("sqrt")) root = true; else if (w.matches("[-+*/^]")) op.add(w); else { double v = Double.parseDouble(w); n.add(root ? Math.sqrt(v) : v); root = false; } }
    for (String now : new String[]{"^", "*/", "+-"}) for (int i = 0; i < op.size(); ) { if (!now.contains(op.get(i))) { i++; continue; } double a = n.get(i), b = n.remove(i + 1), r; switch (op.remove(i)) { case "^": r = Math.pow(a, b); break; case "*": r = a * b; break; case "/": if (b == 0) return null; r = a / b; break; case "+": r = a + b; break; default: r = a - b; } n.set(i, r); }
    double r = n.get(0); if (Double.isNaN(r) || Double.isInfinite(r) || Math.abs(r) > 1e15) return null; if (r == Math.rint(r)) return String.valueOf((long) r); return new java.math.BigDecimal(r).setScale(Math.abs(r) < 1 ? 4 : 2, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
  }
}
