package com.jarvis.phone;
import android.content.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.*;

/** What you said and what Nikhil did, day by day. Here you can do something again, or correct words it got wrong. */
final class Diary extends Page {
  private String find = ""; private int many = 40, seen = -1; private final LinearLayout list;
  Diary(MainActivity a) {
    super(a, "Activity", false); bar.addView(u.press("trash", u.text, "Clear all activity", this::clear), u.box(48, 48)); EditText s = u.field("Search", "", false); s.addTextChangedListener(new TextWatcher() { public void beforeTextChanged(CharSequence x, int y, int c, int e) {} public void onTextChanged(CharSequence x, int y, int c, int e) {} public void afterTextChanged(Editable x) { find = x.toString().trim().toLowerCase(Locale.ROOT); many = 40; fill(); } }); in.addView(s, Ui.wide()); list = u.column(); in.addView(list, Ui.wide());
  }
  @Override void build() { seen = JarvisService.turns; fill(); }
  @Override void tick() { if (seen != JarvisService.turns) build(); }
  private void fill() {
    list.removeAllViews(); String day = ""; List<View> rows = new ArrayList<>(); int n = 0; boolean more = false; SimpleDateFormat d = new SimpleDateFormat("EEEE, d MMMM", Locale.ENGLISH), t = new SimpleDateFormat("h:mm a", Locale.ENGLISH); String today = d.format(new Date()), before = d.format(new Date(System.currentTimeMillis() - 86400000));
    for (Past.Item x : Past.all(a)) { if (!find.isEmpty() && !(x.said + " " + x.reply).toLowerCase(Locale.ROOT).contains(find)) continue; if (n++ >= many) { more = true; break; } String k = d.format(new Date(x.at)); if (!k.equals(day)) { group(day, today, before, rows); day = k; }
      LinearLayout r = u.row(x.ok ? "voice" : "warn", x.ok ? u.accent : u.need, x.said, x.reply.isEmpty() ? null : x.reply.length() > 150 ? x.reply.substring(0, 150) + "…" : x.reply, u.text(t.format(new Date(x.at)), Ui.SMALL, u.soft), () -> open(x)); rows.add(r); }
    group(day, today, before, rows); if (more) list.addView(u.button("Show more", null, Ui.PLAIN, () -> { many += 60; fill(); }), u.below(12));
    if (n == 0) list.addView(find.isEmpty() ? u.empty("history", "Nothing here yet", Brain.prefs(a).getBoolean("keep", true) ? "What you ask Nikhil shows up here. It stays on this phone." : "Keeping your activity is switched off under Privacy.") : u.empty("search", "Nothing found", "Try another word."));
  }
  private void group(String day, String today, String before, List<View> rows) { if (rows.isEmpty()) return; list.addView(u.head(day.equals(today) ? "Today" : day.equals(before) ? "Yesterday" : day)); list.addView(u.group(rows.toArray(new View[0]))); rows.clear(); }
  private void open(Past.Item x) {
    Ui.Sheet s = u.new Sheet(x.said, new SimpleDateFormat("EEEE, d MMMM, h:mm a", Locale.ENGLISH).format(new Date(x.at))); TextView r = u.text(x.reply.isEmpty() ? "No answer" : x.reply, Ui.ROW); r.setTextIsSelectable(true); s.in.addView(r); View[] b = {u.act("Do it again", "again", () -> { s.close(); a.open(0); a.run(x.said); }), u.act("Wrong words", "wrong", () -> { s.close(); correct(a, x.said); }), u.act("Copy", "copy", () -> { a.getSystemService(android.content.ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Nikhil", x.reply)); u.say("Copied"); }), u.act("Delete", "trash", () -> { Past.remove(a, x.at); s.close(); fill(); })};
    for (int i = 0; i < 4; i += 2) { LinearLayout l = u.line(); LinearLayout.LayoutParams p = Ui.rest(); l.addView(b[i], Ui.rest()); p.leftMargin = u.dp(8); l.addView(b[i + 1], p); s.in.addView(l, u.below(i == 0 ? 20 : 8)); } s.show();
  }
  /** You tell what you had really said. Next time the same words come out, Nikhil takes yours. */
  static void correct(MainActivity a, String heard) {
    Ui u = a.u; Ui.Sheet s = u.new Sheet("What did you say?", "Nikhil wrote down \"" + heard + "\". Type what you meant. Next time it gets this right."); EditText e = u.field("What you really said", heard, false); s.in.addView(e); s.button("Cancel", Ui.PLAIN, null).button("Save and do it", Ui.FULL, () -> { String t = e.getText().toString().trim(); if (t.isEmpty() || t.equalsIgnoreCase(heard)) { u.say("Change the words first."); s.stay = true; return; } Past.fix(a, heard, t); a.open(0); a.run(t); }).show(); u.keys(e, true);
  }
  private void clear() { u.new Sheet("Clear all activity?", "This removes everything on this page from your phone. It can't be undone.").button("Keep it", Ui.PLAIN, null).button("Clear", Ui.FULL, () -> { Past.clear(a); synchronized (JarvisService.history) { JarvisService.history.clear(); } JarvisService.turns++; }).show(); }
}
