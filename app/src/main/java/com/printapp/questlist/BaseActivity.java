package com.printapp.questlist;

import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;

/** Applies the Highlighter theme, follows theme changes made on other screens, and wires the top bar toggle. */
public class BaseActivity extends Activity {
    private boolean dark;

    @Override protected void onCreate(Bundle b) {
        Look.apply(this);
        dark = Look.isDark(this);
        super.onCreate(b);
    }

    @Override protected void onResume() {
        super.onResume();
        if (Look.isDark(this) != dark) recreate(); // toggled on another screen
    }

    @Override public void onContentChanged() {
        super.onContentChanged();
        TextView t = findViewById(R.id.bar_theme);
        if (t == null) return;
        t.setText(dark ? "\u2600" : "\u263E");
        t.setOnClickListener(v -> Look.toggle(this));
    }
}
