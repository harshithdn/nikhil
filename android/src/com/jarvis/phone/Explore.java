package com.jarvis.phone;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;

/** Everything Nikhil can do, as sentences you can say, in each of your languages. A tap tries one. */
final class Explore extends Page {
  private String lang, find = ""; private final LinearLayout list; private final FrameLayout langs; private final EditText search;
  Explore(MainActivity a) {
    super(a, "Explore", false); lang = Brain.prefs(a).getString("tongue", "en"); in.setPadding(0, dp(4), 0, dp(24)); TextView w = u.text("Say \"Nikhil\" and then any of these, or tap one to try it.", Ui.BODY, u.soft); w.setPadding(dp(20), 0, dp(20), dp(12)); in.addView(w);
    search = u.field("Search", "", false); search.addTextChangedListener(new TextWatcher() { public void beforeTextChanged(CharSequence s, int x, int c, int e) {} public void onTextChanged(CharSequence s, int x, int c, int e) {} public void afterTextChanged(Editable s) { find = s.toString().trim().toLowerCase(Locale.ROOT); fill(); } }); LinearLayout.LayoutParams p = Ui.wide(); p.leftMargin = p.rightMargin = dp(16); in.addView(search, p);
    langs = new FrameLayout(a); in.addView(langs, u.below(12)); list = u.column(); list.setPadding(dp(16), 0, dp(16), 0); in.addView(list, Ui.wide());
  }
  @Override void build() {
    List<View> c = new ArrayList<>(); String on = Brain.prefs(a).getString("langs", "en,te,kn,hi"); for (String l : Tongue.ALL) if (on.contains(l)) c.add(u.chip(own(l), null, l.equals(lang), () -> { lang = l; build(); })); langs.removeAllViews(); if (c.size() > 1) langs.addView(u.strip(c.toArray(new View[0]))); if (!on.contains(lang)) lang = "en"; fill();
  }
  static String own(String l) { return l.equals("te") ? "తెలుగు" : l.equals("kn") ? "ಕನ್ನಡ" : l.equals("hi") ? "हिन्दी" : "English"; }
  private void fill() {
    list.removeAllViews(); for (String[] k : Tips.ALL) { List<View> rows = new ArrayList<>(); for (String x : Tips.of(k, lang)) { String t = x.startsWith("~") ? x.substring(1) : x; if (!find.isEmpty() && !(t + " " + k[1]).toLowerCase(Locale.ROOT).contains(find)) continue; boolean open = t.endsWith("…"); rows.add(u.row(k[0], t, open ? "You say the rest" : null, () -> { if (open) a.fill(t.substring(0, t.length() - 1)); else { a.open(0); a.run(t); } })); }
      if (!rows.isEmpty()) { list.addView(u.head(k[1])); list.addView(u.group(rows.toArray(new View[0]))); } }
    if (list.getChildCount() == 0) list.addView(u.empty("search", "Nothing found", "Ask Nikhil anyway. Claude answers everything that isn't listed here."));
  }
}
