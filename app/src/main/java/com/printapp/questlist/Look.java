package com.printapp.questlist;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.util.TypedValue;

/** Highlighter light/dark theme: pref "theme" (light/dark/auto) in the "settings" prefs. */
final class Look {
    private Look() {}

    static boolean resolveDark(String theme, boolean systemNight) { return "dark".equals(theme) || ("auto".equals(theme) && systemNight); }

    /** First run has no "theme": carry the old boolean over. */
    static String migrate(String theme, boolean oldDark) { return theme != null ? theme : oldDark ? "dark" : "light"; }

    /** "light", "dark" or "auto"; migrates the old "dark" flag and persists on first read. */
    static String themeMode(Context c) {
        android.content.SharedPreferences p = Rating.prefs(c);
        String t = p.getString("theme", null);
        if (t == null) { t = migrate(null, p.getBoolean("dark", false)); p.edit().putString("theme", t).apply(); }
        return t;
    }

    static boolean isDark(Context c) {
        boolean night = (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        return resolveDark(themeMode(c), night);
    }

    /** Call before super.onCreate. */
    static void apply(Activity a) { a.setTheme(isDark(a) ? R.style.Theme_QL_Dark : R.style.Theme_QL_Light); }

    static void setThemeMode(Activity a, String mode) {
        Rating.prefs(a).edit().putString("theme", mode).apply();
        a.recreate();
    }

    static void toggle(Activity a) { setThemeMode(a, isDark(a) ? "light" : "dark"); }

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
