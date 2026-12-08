package com.printapp.questlist;

import android.app.Activity;
import android.app.NotificationManager;
import android.content.Intent;
import android.os.Bundle;
import android.service.notification.StatusBarNotification;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.HashSet;
import java.util.Set;

public class AlarmActivity extends BaseActivity {
    // notification ids already cleared here: NotificationManager.cancel is async, so they may still be listed
    private final Set<Integer> handled = new HashSet<>();

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        bind();
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        handled.clear();
        bind();
    }

    private void bind() {
        long id = getIntent().getLongExtra("task_id", -1);
        Db db = Db.get(this);
        Task t = db.getTask(id);
        if (t == null || t.deleted || t.doneAt != null || t.dueAt == null) { handle(Reminders.DISMISS, id); return; }
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(48, 48, 48, 48);
        box.setFitsSystemWindows(true);
        TextView title = new TextView(this);
        title.setText(Reminders.displayTitle(t.title, Reminders.locked(db, t)));
        title.setTextSize(32);
        title.setGravity(Gravity.CENTER);
        TextView due = new TextView(this);
        due.setText("Due " + Reminders.when(t.dueAt));
        due.setTextSize(18);
        due.setGravity(Gravity.CENTER);
        due.setPadding(0, 16, 0, 48);
        box.addView(title);
        box.addView(due);
        String[][] buttons = {{Reminders.DISMISS, "Dismiss"}, {Reminders.SNOOZE, "Snooze 10 min"}, {Reminders.DONE, "Mark done"}};
        for (String[] a : buttons) {
            Button btn = new Button(this);
            btn.setText(a[1]);
            btn.setOnClickListener(v -> handle(a[0], id));
            box.addView(btn, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        }
        setContentView(box);
    }

    /** Runs the action, then moves on to any other alarm still ringing (one screen, singleTask), else closes. */
    private void handle(String action, long id) {
        Reminders.act(this, action, id);
        handled.add(Reminders.requestCode(id, 2));
        for (StatusBarNotification n : getSystemService(NotificationManager.class).getActiveNotifications()) {
            if (!Reminders.ALARMS.equals(n.getNotification().getChannelId()) || n.getId() % 10 != 2
                    || handled.contains(n.getId())) continue;
            long next = n.getId() / 10;
            Db db = Db.get(this);
            Task t = db.getTask(next);
            if (t != null) Reminders.ring(this, t, Reminders.locked(db, t)); // restarts the sound
            setIntent(new Intent(getIntent()).putExtra("task_id", next));
            bind();
            return;
        }
        finish();
    }
}
