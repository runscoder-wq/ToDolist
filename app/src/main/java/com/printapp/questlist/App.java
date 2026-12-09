package com.printapp.questlist;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;
import java.util.HashSet;
import java.util.Set;

public class App extends Application {
    private static final Set<Long> unlocked = new HashSet<>();
    private int started;

    static synchronized boolean isUnlocked(long sectionId) { return unlocked.contains(sectionId); }
    static synchronized void markUnlocked(long sectionId) { unlocked.add(sectionId); }
    static synchronized void clearUnlocked() { unlocked.clear(); }
    static synchronized void relock(long sectionId) { unlocked.remove(sectionId); }

    // The resumed screen's reload, so a change made from an alarm/notification (main thread) shows at once.
    private static Runnable onDataChanged;
    static void setOnDataChanged(Runnable r) { onDataChanged = r; }
    static void dataChanged() { if (onDataChanged != null) onDataChanged.run(); }

    @Override public void onCreate() {
        super.onCreate();
        Reminders.createChannels(this);
        registerActivityLifecycleCallbacks(new ActivityLifecycleCallbacks() {
            @Override public void onActivityStarted(Activity a) { started++; }
            @Override public void onActivityStopped(Activity a) { if (--started == 0 && !a.isChangingConfigurations()) clearUnlocked(); }
            @Override public void onActivityCreated(Activity a, Bundle b) {}
            @Override public void onActivityResumed(Activity a) {}
            @Override public void onActivityPaused(Activity a) {}
            @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
            @Override public void onActivityDestroyed(Activity a) {}
        });
    }
}
