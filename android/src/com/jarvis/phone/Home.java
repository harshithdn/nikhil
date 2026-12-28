package com.jarvis.phone;
import android.animation.ValueAnimator;
import android.content.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.text.*;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.*;

/** The first page: what Nikhil does right now, the last answer, the most used things, and your day. */
final class Home extends Page {
  /** Picture, name, what it says to Nikhil. */
  private static final String[][] QUICK = {{"music", "Music", "Play music"}, {"video", "YouTube", "Open YouTube"}, {"chat", "WhatsApp", "Open WhatsApp"}, {"torch", "Torch", "Torch on"}, {"sun", "My day", "Good morning"}, {"news", "News", "Give me the news"}, {"cup", "Cricket", "Cricket score"}, {"eye", "My screen", "What's on my screen?"}};
  private final Halo halo; private final TextView day, state, hint, power; private final LinearLayout cards, last, today; final LinearLayout dock; final EditText text; private final ImageView go; private int mood = -1, turns = -1; private String key = "", plan = ""; private boolean torch;

  Home(MainActivity a) {
    super(a, hello(a), false); bar.removeAllViews(); LinearLayout h = u.column(); h.addView(title, Ui.wide()); day = u.text(new SimpleDateFormat("EEEE, d MMMM", Locale.ENGLISH).format(new Date()), Ui.BODY, u.soft); day.setPadding(0, dp(2), 0, 0); h.addView(day); bar.addView(h, Ui.rest()); title.setTextSize(24);
    power = u.bold(u.text("", Ui.BODY)); power.setGravity(Gravity.CENTER); power.setMinHeight(dp(36)); power.setPadding(dp(14), 0, dp(14), 0); power.setOnClickListener(v -> { Ui.buzz(v); a.toggle(); }); bar.addView(power); bar.addView(u.press("gear", u.text, "Settings", () -> a.push(new Setup(a))), u.box(48, 48));
    halo = new Halo(u); halo.setContentDescription("Nikhil. Tap to talk or to stop."); halo.setOnClickListener(v -> { Ui.buzz(v); a.tapped(); }); LinearLayout.LayoutParams b = u.box(248, 248); b.gravity = Gravity.CENTER_HORIZONTAL; b.topMargin = dp(4); in.addView(halo, b);
    state = u.text("", Ui.STATE); state.setGravity(Gravity.CENTER); state.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE); state.setMaxLines(4); state.setEllipsize(TextUtils.TruncateAt.START); in.addView(state, u.below(4)); hint = u.text("", Ui.BODY, u.soft); hint.setGravity(Gravity.CENTER); hint.setMinLines(2); in.addView(hint, u.below(6));
    cards = u.column(); in.addView(cards, Ui.wide()); last = u.column(); in.addView(last, Ui.wide()); in.addView(u.head("Quick actions")); for (int r = 0; r < 2; r++) { LinearLayout l = u.line(); for (int i = 0; i < 4; i++) l.addView(quick(QUICK[r * 4 + i]), Ui.rest()); in.addView(l, u.below(r == 0 ? 0 : 6)); }
    in.addView(u.head("Your day")); today = u.column(); in.addView(today, Ui.wide()); in.addView(u.head("Try saying")); List<View> t = new ArrayList<>(); Random k = new Random(System.currentTimeMillis() / 3600000); String lang = Tongue.of(""); lang = Brain.prefs(a).getString("tongue", "en"); List<String[]> kinds = new ArrayList<>(Arrays.asList(Tips.ALL)); Collections.shuffle(kinds, k);
    for (String[] kind : kinds) { if (t.size() == 3) break; List<String> l = Tips.of(kind, lang); String x = l.get(k.nextInt(l.size())); if (x.endsWith("…") || x.matches("(?i)stop|unlock.*|ఆపు|ನಿಲ್ಲಿಸು|रुको")) continue; String y = x.startsWith("~") ? x.substring(1) : x; t.add(u.row(kind[0], "“" + y + "”", null, () -> a.run(y))); } t.add(u.row("explore", "See everything Nikhil can do", null, () -> a.open(2))); in.addView(u.group(t.toArray(new View[0])));

    dock = u.line(); dock.setGravity(Gravity.CENTER_VERTICAL); dock.setPadding(dp(20), dp(4), dp(5), dp(4)); dock.setBackground(u.round(u.high, 30, u.dark ? 0 : u.line)); dock.setElevation(dp(3)); text = new EditText(a); text.setHint("Ask or tell Nikhil anything"); text.setHintTextColor(u.soft); text.setTextColor(u.text); text.setTextSize(16); text.setBackground(null); text.setPadding(0, 0, 0, 0); text.setSingleLine(); text.setImeOptions(EditorInfo.IME_ACTION_SEND); text.setOnEditorActionListener((v, i, e) -> { send(); return true; }); dock.addView(text, new LinearLayout.LayoutParams(0, dp(52), 1));
    go = new ImageView(a); go.setScaleType(ImageView.ScaleType.CENTER); go.setOnClickListener(v -> { Ui.buzz(v); if (text.getText().toString().trim().isEmpty()) a.tapped(); else send(); }); dock.addView(go, u.box(50, 50)); text.addTextChangedListener(new TextWatcher() { public void beforeTextChanged(CharSequence s, int x, int c, int e) {} public void onTextChanged(CharSequence s, int x, int c, int e) {} public void afterTextChanged(Editable s) { button(); } }); button();
  }
  private static String hello(Context c) { int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY); String n = Brain.prefs(c).getString("name", ""); return (h < 4 ? "Good night" : h < 12 ? "Good morning" : h < 17 ? "Good afternoon" : "Good evening") + (n.isEmpty() ? "" : ", " + n); }
  private View quick(String[] q) {
    LinearLayout c = u.column(); c.setGravity(Gravity.CENTER_HORIZONTAL); c.setPadding(0, dp(10), 0, dp(10)); c.setBackground(u.touch(null, 16)); ImageView i = u.disc(q[0], u.accent, 52); c.addView(i, u.box(52, 52)); TextView t = u.text(q[1], Ui.SMALL); t.setGravity(Gravity.CENTER); t.setSingleLine(); t.setPadding(0, dp(7), 0, 0); c.addView(t); c.setContentDescription(q[1]);
    c.setOnClickListener(v -> { Ui.buzz(v); String s = q[2]; if (q[0].equals("torch")) { torch = !torch; s = torch ? "Torch on" : "Torch off"; } a.run(s); }); return c;
  }
  private void send() { String t = text.getText().toString(); if (a.run(t)) { text.setText(""); u.keys(text, false); } }
  private void button() { boolean t = text.getText().toString().trim().isEmpty(); GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{Ui.PINK, Ui.VIOLET}); g.setCornerRadius(dp(25)); go.setBackground(u.touch(g, 25)); Drawable i = u.icon(t ? "mic" : "send", -1); go.setImageDrawable(i); go.setContentDescription(t ? "Talk to Nikhil" : "Send"); }

  @Override void build() { key = plan = ""; mood = turns = -1; title.setText(hello(a)); weather(); tick(); }
  @Override void tick() {
    boolean on = JarvisService.running; int m = on ? JarvisService.mode : 0; String said = JarvisService.heard, s = !on ? "Nikhil is off" : m > 1 && !said.isEmpty() ? said : JarvisService.status, h = !on ? "Tap the picture to switch it on" : m == 2 && !said.isEmpty() ? "Listening…" : m == 3 ? said.isEmpty() ? "" : "Working on it…" : m == 4 ? "Tap the picture to stop" : JarvisService.awake ? "Say \"stop\" when you're done" : Buds.on ? "Listening through your earbuds" : "Works with this app closed too";
    if (!s.contentEquals(state.getText())) { state.setText(s); state.setTextSize(s.length() > 60 ? 18 : 24); } if (!h.contentEquals(hint.getText())) hint.setText(h);
    if (m != mood) { mood = m; state.setTextColor(m > 1 ? u.mood(m) : u.text); power.setText(on ? "On" : "Off"); int c = on ? u.speak : u.soft; power.setTextColor(c); power.setBackground(u.touch(u.round(Ui.fade(c, .16f), 18), 18)); power.setContentDescription(on ? "Nikhil is on. Tap to switch off." : "Nikhil is off. Tap to switch on."); }
    halo.invalidate(); if (turns != JarvisService.turns) { turns = JarvisService.turns; last(); }
    boolean hands = Hands.me != null, bat = a.getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(a.getPackageName()); String k = hands + "" + bat; if (!k.equals(key)) { key = k; cards.removeAllViews(); if (!hands) cards.addView(problem("Screen control is off", "Nikhil can't open apps or press buttons. Your phone also pauses it while Settings is open.", new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)), u.below(12)); if (!bat) cards.addView(problem("It may stop in the background", "Let Nikhil keep listening when the screen is off.", new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + a.getPackageName()))), u.below(12)); }
    List<Plan.Item> l = Plan.all(a); StringBuilder b = new StringBuilder().append(sky).append(Life.list(a, "shopping").size()); for (Plan.Item i : l) b.append(i.id).append(i.at); if (!b.toString().equals(plan)) { plan = b.toString(); day(l); }
  }
  private View problem(String t, String why, Intent i) { LinearLayout r = u.line(); r.setBackground(u.round(Ui.fade(u.need, u.dark ? .14f : .12f), 20)); r.setPadding(dp(14), dp(12), dp(8), dp(12)); r.addView(u.disc("warn", u.need, 40), u.box(40, 40)); LinearLayout w = u.column(); w.setPadding(dp(12), 0, dp(4), 0); w.addView(u.bold(u.text(t, Ui.ROW))); TextView v = u.text(why, Ui.BODY, u.soft); v.setPadding(0, dp(2), 0, 0); w.addView(v); r.addView(w, Ui.rest()); r.addView(u.button("Fix", null, Ui.PLAIN, () -> a.go(i))); return r; }
  /** The last thing you said, what Nikhil did, and what you can do about it. */
  private void last() {
    last.removeAllViews(); String[] x; synchronized (JarvisService.history) { x = JarvisService.history.isEmpty() ? null : JarvisService.history.getFirst(); } if (x == null) return; LinearLayout c = u.card(); TextView s = u.text("You said", Ui.SMALL, u.soft); c.addView(s); TextView t = u.text(x[0], Ui.BODY, u.soft); t.setPadding(0, dp(2), 0, dp(8)); c.addView(t); TextView r = u.text(x[1], Ui.ROW); r.setMaxLines(9); r.setEllipsize(TextUtils.TruncateAt.END); c.addView(r);
    LinearLayout b = u.line(); b.setPadding(dp(-6), dp(10), 0, 0); String said = x[0], reply = x[1]; b.addView(u.button("Do it again", "again", Ui.PLAIN, () -> a.run(said))); b.addView(u.button("Wrong words", "wrong", Ui.PLAIN, () -> Diary.correct(a, said))); c.addView(b); last.addView(c, u.below(16)); c.setAlpha(0); c.setTranslationY(dp(16)); c.animate().alpha(1).translationY(0).setDuration(260);
  }

  // ---- your day ----
  private static String sky = ""; private static long asked;
  private void weather() { String city = Brain.prefs(a).getString("city", ""); if (city.isEmpty() || SystemClock.elapsedRealtime() - asked < 1200000 && !sky.isEmpty()) return; asked = SystemClock.elapsedRealtime(); new Thread(() -> { try { sky = Brain.weather(city); } catch (java.io.IOException e) { asked = 0; } }, "weather").start(); }
  private void day(List<Plan.Item> l) {
    today.removeAllViews(); List<View> rows = new ArrayList<>(); String city = Brain.prefs(a).getString("city", ""); String w = sky.replaceFirst("^In .+? it's ", ""); if (!w.isEmpty()) w = w.substring(0, 1).toUpperCase(Locale.ROOT) + w.substring(1);
    rows.add(u.row("cloud", city.isEmpty() ? "Weather" : "Weather in " + city.substring(0, 1).toUpperCase(Locale.ROOT) + city.substring(1), city.isEmpty() ? "Tell Nikhil your city" : w.isEmpty() ? "Tap to hear it" : w, () -> { if (city.isEmpty()) city(); else a.run("Weather"); }));
    int n = 0; for (Plan.Item i : l) if (n++ < 2) rows.add(u.row(Plans.icon(i.kind), Plans.name(i), Plans.time(i), () -> a.open(1))); if (n == 0) rows.add(u.row("plans", "Nothing planned", "Add an alarm, a reminder or a routine", () -> a.open(1))); int s = Life.list(a, "shopping").size(); if (s > 0) rows.add(u.row("cart", "Shopping list", s + (s == 1 ? " thing" : " things") + " to buy", () -> a.open(1))); today.addView(u.group(rows.toArray(new View[0])));
  }
  private void city() { Ui.Sheet s = u.new Sheet("Your city", "Nikhil uses it for the weather. Only the name of the city is sent."); EditText e = u.field("For example Hyderabad", "", false); s.in.addView(e); s.button("Cancel", Ui.PLAIN, null).button("Save", Ui.FULL, () -> { String c = e.getText().toString().trim(); if (!c.isEmpty()) { Brain.prefs(a).edit().putString("city", c).apply(); sky = ""; plan = ""; weather(); } }).show(); u.keys(e, true); }
}
