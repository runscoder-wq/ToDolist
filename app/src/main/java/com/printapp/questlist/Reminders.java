package com.printapp.questlist;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.os.Build;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

final class Reminders {
    private static final long H = 3_600_000L;

    private Reminders() {}

    static final class Config {
        static final Config DEFAULT = new Config(true, true, true, true, 60, 540, 10, 120);
        public final boolean day, early, due, overdue;
        public final int earlyMin, overdueMin, snoozeMin, ringSec;
        Config(boolean day, boolean early, boolean due, boolean overdue, int earlyMin, int overdueMin, int snoozeMin, int ringSec) {
            this.day = day; this.early = early; this.due = due; this.overdue = overdue;
            this.earlyMin = earlyMin; this.overdueMin = overdueMin; this.snoozeMin = snoozeMin; this.ringSec = ringSec;
        }
    }

    static Config config(Context c) {
        android.content.SharedPreferences p = Rating.prefs(c);
        return new Config(p.getBoolean("rem_day", true), p.getBoolean("rem_early", true), p.getBoolean("rem_due", true),
                p.getBoolean("rem_overdue", true), p.getInt("rem_early_min", 60), p.getInt("rem_overdue_min", 540),
                p.getInt("snooze_min", 10), p.getInt("ring_sec", 120));
    }

    /** Enabled slots 0 (24h before), 1 (earlyMin before), 2 (at due) whose trigger is after now. */
    static List<long[]> slots(long dueAt, long now, Config cfg) {
        List<long[]> out = new ArrayList<>();
        long[] at = {dueAt - 24 * H, dueAt - cfg.earlyMin * 60_000L, dueAt};
        boolean[] on = {cfg.day, cfg.early, cfg.due};
        for (int i = 0; i < 3; i++) if (on[i] && at[i] > now) out.add(new long[] {i, at[i]});
        return out;
    }

    static int requestCode(long taskId, int slot) { return (int) (taskId * 10 + slot); }

    static long nextOverdue(long now, ZoneId zone, int minuteOfDay) {
        java.time.LocalTime lt = java.time.LocalTime.of(minuteOfDay / 60, minuteOfDay % 60);
        ZonedDateTime t = ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(now), zone)
                .toLocalDate().atTime(lt).atZone(zone);
        if (t.toInstant().toEpochMilli() <= now) t = t.toLocalDate().plusDays(1).atTime(lt).atZone(zone);
        return t.toInstant().toEpochMilli();
    }

    /** Slot 3 time: first overdueMin after the due time (or after now once past due); -1 when the nudge is off. */
    static long overdueAt(long dueAt, long now, ZoneId zone, Config c) {
        return c.overdue ? nextOverdue(Math.max(now, dueAt), zone, c.overdueMin) : -1;
    }

    static String displayTitle(String title, boolean locked) {
        return locked ? "A task in a locked section is due" : title;
    }

    // ---- Android side ----

    static final String REMINDERS = "reminders", ALARMS = "alarms_v1"; // bump id to change channel sound
    static final String ALARM = "alarm", DISMISS = "dismiss", SNOOZE = "snooze", DONE = "done";
    static final int SNOOZE_SLOT = 4;

    static void createChannels(Context c) {
        NotificationChannel r = new NotificationChannel(REMINDERS, "Reminders", NotificationManager.IMPORTANCE_DEFAULT);
        NotificationChannel a = new NotificationChannel(ALARMS, "Alarms", NotificationManager.IMPORTANCE_HIGH);
        a.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
        a.enableVibration(true);
        a.setBypassDnd(true); // only honoured if the system allows it
        nm(c).createNotificationChannel(r);
        nm(c).createNotificationChannel(a);
    }

    /** Cancels slots 0-3 and sets the ones still due. Never touches the snooze slot. */
    static void schedule(Context c, Task t, boolean sectionLocked) {
        for (int s = 0; s < SNOOZE_SLOT; s++) am(c).cancel(alarmPi(c, t.id, s));
        if (t.deleted || t.doneAt != null || t.dueAt == null) return;
        long now = System.currentTimeMillis();
        Config cfg = config(c);
        for (long[] s : slots(t.dueAt, now, cfg)) set(c, t.id, (int) s[0], s[1]);
        long od = overdueAt(t.dueAt, now, ZoneId.systemDefault(), cfg); // armed even when the due alarm is off
        if (od >= 0) set(c, t.id, 3, od);
    }

    static void cancel(Context c, long taskId) {
        for (int s = 0; s <= SNOOZE_SLOT; s++) am(c).cancel(alarmPi(c, taskId, s));
        cancelNotifications(c, taskId);
    }

    static void cancelNotifications(Context c, long taskId) {
        for (int s : new int[] {0, 2, 3}) nm(c).cancel(requestCode(taskId, s));
    }

    static void rescheduleAll(Context c) {
        Db db = Db.get(c);
        for (Task t : db.allPendingTasks()) schedule(c, t, locked(db, t));
    }

    /** Call after any write to one task: schedules it, or clears everything if it's gone or done. */
    static void sync(Context c, long taskId) {
        Db db = Db.get(c);
        Task t = db.getTask(taskId);
        if (t == null || t.deleted || t.doneAt != null) cancel(c, taskId);
        else schedule(c, t, locked(db, t));
    }

    static boolean locked(Db db, Task t) {
        Section s = db.getSection(t.sectionId);
        return s != null && s.isLocked();
    }

    static void set(Context c, long taskId, int slot, long at) {
        PendingIntent pi = alarmPi(c, taskId, slot);
        try {
            if (slot == 0 || slot == 3) am(c).setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            else am(c).setAlarmClock(new AlarmManager.AlarmClockInfo(at, PendingIntent.getActivity(c, 0,
                    new Intent(c, MainActivity.class), PendingIntent.FLAG_IMMUTABLE)), pi);
        } catch (SecurityException e) { // exact-alarm permission revoked
            am(c).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        }
    }

    /** Dismiss / snooze / done, shared by the notification actions and AlarmActivity. */
    static void act(Context c, String action, long taskId) {
        nm(c).cancel(requestCode(taskId, 2)); // stops the ringing
        if (SNOOZE.equals(action)) set(c, taskId, SNOOZE_SLOT, System.currentTimeMillis() + config(c).snoozeMin * 60_000L);
        else if (DONE.equals(action)) {
            Task t = Db.get(c).getTask(taskId);
            if (t != null && t.doneAt == null) Db.get(c).setDone(taskId, true);
            cancel(c, taskId);
            App.dataChanged(); // the app may be open behind a heads-up alarm and never get onResume
        }
    }

    static String when(long at) {
        return java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT)
                .format(new java.util.Date(at));
    }

    /** Slot 0/3 plain reminder. */
    static void post(Context c, Task t, boolean locked, int slot) {
        Notification n = new Notification.Builder(c, REMINDERS)
                .setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle(displayTitle(t.title, locked))
                .setContentText(slot == 3 ? "Overdue" : "Due " + when(t.dueAt))
                .setContentIntent(PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class), PendingIntent.FLAG_IMMUTABLE))
                .setAutoCancel(true).build();
        nm(c).notify(requestCode(t.id, slot), n);
    }

    /** Slot 1/2/4 alarm: loops the alarm sound until dismissed or ringSec pass. */
    static void ring(Context c, Task t, boolean locked) {
        Config cfg = config(c);
        PendingIntent show = PendingIntent.getActivity(c, requestCode(t.id, 2),
                new Intent(c, AlarmActivity.class).putExtra("task_id", t.id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification n = new Notification.Builder(c, ALARMS)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle(displayTitle(t.title, locked))
                .setContentText("Due " + when(t.dueAt))
                .setCategory(Notification.CATEGORY_ALARM)
                .setOngoing(true).setTimeoutAfter(cfg.ringSec * 1000L)
                .setFullScreenIntent(show, true).setContentIntent(show)
                .addAction(action(c, t.id, DISMISS, "Dismiss", 5))
                .addAction(action(c, t.id, SNOOZE, "Snooze " + cfg.snoozeMin + " min", 6))
                .addAction(action(c, t.id, DONE, "Mark done", 7)).build();
        n.flags |= Notification.FLAG_INSISTENT;
        nm(c).notify(requestCode(t.id, 2), n);
    }

    private static Notification.Action action(Context c, long taskId, String action, String label, int code) {
        PendingIntent pi = PendingIntent.getBroadcast(c, requestCode(taskId, code),
                new Intent(c, ReminderReceiver.class).setAction(action).putExtra("task_id", taskId),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Action.Builder((android.graphics.drawable.Icon) null, label, pi).build();
    }

    private static PendingIntent alarmPi(Context c, long taskId, int slot) {
        return PendingIntent.getBroadcast(c, requestCode(taskId, slot),
                new Intent(c, ReminderReceiver.class).setAction(ALARM).putExtra("task_id", taskId).putExtra("slot", slot),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    // ---- permission checks for Settings and the home banner ----

    static boolean notificationsOk(Context c) {
        return nm(c).areNotificationsEnabled() && channelOn(c, ALARMS) && channelOn(c, REMINDERS);
    }
    private static boolean channelOn(Context c, String id) {
        NotificationChannel ch = nm(c).getNotificationChannel(id);
        return ch != null && ch.getImportance() != NotificationManager.IMPORTANCE_NONE;
    }
    static boolean exactOk(Context c) { return Build.VERSION.SDK_INT < 31 || am(c).canScheduleExactAlarms(); }
    static boolean fullScreenOk(Context c) { return Build.VERSION.SDK_INT < 34 || nm(c).canUseFullScreenIntent(); }
    static boolean allOk(Context c) { return notificationsOk(c) && exactOk(c) && fullScreenOk(c); }

    private static AlarmManager am(Context c) { return c.getSystemService(AlarmManager.class); }
    private static NotificationManager nm(Context c) { return c.getSystemService(NotificationManager.class); }
}
