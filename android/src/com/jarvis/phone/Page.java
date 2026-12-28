package com.jarvis.phone;
import android.view.*;
import android.widget.*;

/** One page of the app: a title, buttons at its right, and a column that scrolls. */
abstract class Page {
  final MainActivity a; final Ui u; final LinearLayout view, bar, in; final ScrollView scroll; final TextView title;
  Page(MainActivity a, String name, boolean back) {
    this.a = a; u = a.u; view = u.column(); view.setBackgroundColor(u.back); bar = u.line(); bar.setPadding(dp(back ? 4 : 20), dp(6), dp(8), dp(6)); bar.setMinimumHeight(dp(64)); if (back) bar.addView(u.press("back", u.text, "Back", a::back), u.box(48, 48));
    title = u.text(name, back ? Ui.TITLE : Ui.BIG); title.setPadding(dp(back ? 4 : 0), 0, 0, 0); title.setAccessibilityHeading(true); bar.addView(title, Ui.rest()); view.addView(bar, Ui.wide());
    in = u.column(); in.setPadding(dp(16), dp(4), dp(16), dp(24)); scroll = new ScrollView(a); scroll.setVerticalScrollBarEnabled(false); scroll.setClipToPadding(false); scroll.setFillViewport(true); scroll.addView(in, new FrameLayout.LayoutParams(-1, -2)); view.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
  }
  final int dp(float v) { return u.dp(v); }
  /** Fills the page again. Called each time it is opened, and when something on it has changed. */
  abstract void build();
  /** Eight times a second while it is on the screen. */
  void tick() {}
  void inset(int top, int bottom) { view.setPadding(0, top, 0, 0); scroll.setPadding(0, 0, 0, bottom); }
}
