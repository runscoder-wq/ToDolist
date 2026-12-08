package com.printapp.questlist;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import java.time.ZoneId;

public class ReminderReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        long id = i.getLongExtra("task_id", -1);
        if (!Reminders.ALARM.equals(i.getAction())) { Reminders.act(c, i.getAction(), id); return; }
        int slot = i.getIntExtra("slot", -1);
        Db db = Db.get(c);
        Task t = db.getTask(id);
        if (t == null || t.deleted || t.doneAt != null || t.dueAt == null) return; // stale alarm
        boolean locked = Reminders.locked(db, t);
        long now = System.currentTimeMillis();
        if (slot == 0 || slot == 3) Reminders.post(c, t, locked, slot);
        else Reminders.ring(c, t, locked);
        Reminders.Config cfg = Reminders.config(c);
        if (cfg.overdue && (slot == 2 || slot == 3)) Reminders.set(c, id, 3, Reminders.nextOverdue(now, ZoneId.systemDefault(), cfg.overdueMin));
    }
}
