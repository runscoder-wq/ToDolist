package com.printapp.questlist;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;

final class Rating {
    private Rating() {}

    private static final java.util.Set<Long> inFlight = new java.util.HashSet<>();

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("settings", Context.MODE_PRIVATE); }

    static String model(Context c) {
        String m = prefs(c).getString("gemini_model", "");
        return m == null || m.trim().isEmpty() ? Gemini.DEFAULT_MODEL : m.trim();
    }

    static boolean hasNetwork(Context c) {
        ConnectivityManager cm = c.getSystemService(ConnectivityManager.class);
        return cm != null && cm.getActiveNetwork() != null;
    }

    /** Rates the task on a new thread; applies only if it is still unrated. onDone runs on the UI thread. */
    static void rateAsync(Activity a, long taskId, Runnable onDone) {
        String key = prefs(a).getString("gemini_key", "");
        if (key == null || key.trim().isEmpty() || !hasNetwork(a)) return;
        synchronized (inFlight) { if (!inFlight.add(taskId)) return; }
        String model = model(a);
        new Thread(() -> { try {
            Db db = Db.get(a);
            Task t = db.getTask(taskId);
            if (t == null || !t.unrated) return;
            if (prefs(a).getBoolean("ai_private_locked", true) && Reminders.locked(db, t)) return; // never send locked tasks to Gemini
            int[] r = Gemini.rate(key.trim(), model, t.title, t.notes == null ? "" : t.notes,
                    t.dueAt, System.currentTimeMillis());
            if (r == null) return;
            Task fresh = db.getTask(taskId); // user may have edited meanwhile
            if (fresh == null || !fresh.unrated) return;
            fresh.difficulty = r[0];
            fresh.priority = r[1];
            fresh.unrated = false;
            db.updateTask(fresh);
            a.runOnUiThread(() -> { if (!a.isFinishing() && !a.isDestroyed() && onDone != null) onDone.run(); });
        } finally { synchronized (inFlight) { inFlight.remove(taskId); } }
        }).start();
    }
}
