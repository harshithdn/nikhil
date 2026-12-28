package com.jarvis.phone;
import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/** Termux opens this once Claude is starting, to return to the app you were using. It does nothing unless Nikhil opened Termux. */
public class Back extends Activity {
  @Override protected void onCreate(Bundle b) { super.onCreate(b); Intent i = Brain.back; Brain.back = null; if (i != null) startActivity(i); finish(); }
}
