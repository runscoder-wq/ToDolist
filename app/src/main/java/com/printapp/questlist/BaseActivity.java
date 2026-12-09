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
        if (Look.isDark(this) != dark) Look.recreateWithFade(this); // toggled on another screen
    }

    @Override protected void onPostCreate(Bundle b) {
        super.onPostCreate(b);
        Look.fadeInIfSwitching(this);
    }

    /** Shows "New rank" once when the rank passes the last one celebrated; the first read just records it. */
    protected void celebrateRank(int totalXp) {
        int level = Xp.levelOf(totalXp).level, idx = Xp.rankIndex(level);
        android.content.SharedPreferences p = Rating.prefs(this);
        int last = p.getInt("last_rank", -1);
        if (last < 0) { p.edit().putInt("last_rank", idx).apply(); return; }
        if (idx <= last || isFinishing() || isDestroyed()) return;
        p.edit().putInt("last_rank", idx).apply();
        new android.app.AlertDialog.Builder(this).setTitle("New rank: " + Xp.rankOf(level) + "!").setPositiveButton("OK", null).show();
    }

    @Override public void onContentChanged() {
        super.onContentChanged();
        TextView t = findViewById(R.id.bar_theme);
        if (t == null) return;
        t.setText(dark ? "\u2600" : "\u263E");
        t.setOnClickListener(v -> Look.toggle(this));
    }
}
