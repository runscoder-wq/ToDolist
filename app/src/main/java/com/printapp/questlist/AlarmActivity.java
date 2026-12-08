package com.printapp.questlist;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public class AlarmActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        bind();
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        bind();
    }

    private void bind() {
        long id = getIntent().getLongExtra("task_id", -1);
        Db db = Db.get(this);
        Task t = db.getTask(id);
        if (t == null || t.deleted || t.doneAt != null || t.dueAt == null) { Reminders.act(this, Reminders.DISMISS, id); finish(); return; }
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
            btn.setOnClickListener(v -> { Reminders.act(this, a[0], id); finish(); });
            box.addView(btn, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        }
        setContentView(box);
    }
}
