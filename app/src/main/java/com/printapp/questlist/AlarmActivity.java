package com.printapp.questlist;

import android.animation.AnimatorInflater;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.os.Bundle;
import android.service.notification.StatusBarNotification;
import android.view.Gravity;
import android.view.View;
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
        // the lock-screen alarm keeps the platform default window animation, not the theme's slide
        getWindow().setWindowAnimations(android.R.style.Animation_Activity);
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
        int ink = Look.color(this, R.attr.qlInk);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(24), dp(24), dp(24), dp(24));
        box.setFitsSystemWindows(true);
        box.setBackgroundColor(Look.color(this, R.attr.qlBg));
        View dot = new View(this);
        dot.setBackgroundResource(R.drawable.dot);
        dot.setBackgroundTintList(ColorStateList.valueOf(Look.priorityColor(this, t.priority)));
        LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(20), dp(20));
        dotLp.bottomMargin = dp(12);
        box.addView(dot, dotLp);
        TextView title = new TextView(this);
        title.setText(Reminders.displayTitle(t.title, Reminders.locked(db, t)));
        title.setTextSize(32);
        title.setTypeface(Typeface.create("sans-serif-black", Typeface.NORMAL));
        title.setTextColor(ink);
        title.setGravity(Gravity.CENTER);
        TextView due = new TextView(this);
        due.setText("Due " + Reminders.when(t.dueAt));
        due.setTextSize(18);
        due.setTextColor(Look.color(this, R.attr.qlMuted));
        due.setGravity(Gravity.CENTER);
        due.setPadding(0, dp(8), 0, dp(24));
        box.addView(title);
        box.addView(due);
        String[][] buttons = {{Reminders.DISMISS, "Dismiss"}, {Reminders.SNOOZE, "Snooze " + Reminders.config(this).snoozeMin + " min"}, {Reminders.DONE, "Mark done"}};
        for (String[] a : buttons) {
            Button btn = new Button(this);
            btn.setText(a[1]);
            btn.setOnClickListener(v -> handle(a[0], id));
            btn.setBackgroundResource(Reminders.DONE.equals(a[0]) ? R.drawable.bg_button_primary : R.drawable.bg_input);
            btn.setStateListAnimator(AnimatorInflater.loadStateListAnimator(this, R.animator.press_sink));
            btn.setTextSize(16);
            btn.setTypeface(Typeface.create("sans-serif-black", Typeface.NORMAL));
            btn.setTextColor(Reminders.DONE.equals(a[0]) ? Look.color(this, R.attr.qlOnYellow) : ink);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(52));
            lp.topMargin = dp(12);
            box.addView(btn, lp);
        }
        setContentView(box);
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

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
