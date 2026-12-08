package com.printapp.questlist;

import android.app.Activity;
import android.content.Context;
import android.util.TypedValue;

/** Highlighter light/dark theme: pref "dark" in the "settings" prefs. */
final class Look {
    private Look() {}

    static boolean isDark(Context c) { return Rating.prefs(c).getBoolean("dark", false); }

    /** Call before super.onCreate. */
    static void apply(Activity a) { a.setTheme(isDark(a) ? R.style.Theme_QL_Dark : R.style.Theme_QL_Light); }

    static void toggle(Activity a) {
        Rating.prefs(a).edit().putBoolean("dark", !isDark(a)).apply();
        a.recreate();
    }

    /** Resolves a theme colour attr (e.g. R.attr.qlInk); c must be an activity, not the app context. */
    static int color(Context c, int attr) {
        TypedValue v = new TypedValue();
        c.getTheme().resolveAttribute(attr, v, true);
        return v.data;
    }

    /** Task.priority: 1 low, 2 mid, 3 high. */
    static int priorityColor(Context c, int priority) {
        return c.getColor(priority >= 3 ? R.color.prio_high : priority <= 1 ? R.color.prio_low : R.color.prio_mid);
    }
}
