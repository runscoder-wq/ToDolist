package com.printapp.questlist;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import java.text.DateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Objects;

public class TaskEditActivity extends BaseActivity {
    private long taskId, sectionId;
    private Task task;
    private Long dueAt;
    private int priority = 2; // new tasks start on Mid
    private ViewGroup[] prioViews;
    private EditText title, notes;
    private Button dueBtn;
    private Spinner diff;
    private Switch aiSwitch;
    private boolean aiPrivate; // locked section + "keep locked sections private": the AI never sees this task
    private int shownDiff = 1; // last known spinner position; position p is difficulty p + 1

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        taskId = getIntent().getLongExtra("task_id", -1);
        sectionId = getIntent().getLongExtra("section_id", -1);
        if (taskId >= 0) {
            task = Db.get(this).getTask(taskId);
            if (task == null) { finish(); return; }
            sectionId = task.sectionId;
        }
        Section s = Db.get(this).getSection(sectionId);
        if (s != null && s.isLocked()) getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE); // keep titles out of Recents
        setContentView(R.layout.activity_task_edit);
        title = findViewById(R.id.title);
        notes = findViewById(R.id.notes);
        dueBtn = findViewById(R.id.due);
        diff = findViewById(R.id.difficulty);

        aiSwitch = findViewById(R.id.ai_switch);
        Look.styleSwitch(aiSwitch);

        String[] opts = new String[5];
        for (int d = 1; d <= 5; d++) opts[d - 1] = d + " (" + Xp.forDifficulty(d) + " XP)";
        diff.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, opts));

        if (task != null) {
            title.setText(task.title);
            notes.setText(task.notes);
            dueAt = task.dueAt;
            shownDiff = Math.max(1, Math.min(5, task.difficulty)) - 1;
            priority = task.priority;
        }
        diff.setSelection(shownDiff);
        aiPrivate = s != null && s.isLocked() && Rating.prefs(this).getBoolean("ai_private_locked", true);
        boolean aiOn = task == null || task.unrated;
        // title, notes and difficulty restore themselves (views with ids); the due date, priority and AI switch do not
        if (b != null) {
            dueAt = b.getBoolean("has_due") ? b.getLong("due_at") : null;
            priority = b.getInt("priority", priority);
            aiOn = b.getBoolean("ai_on", aiOn);
            shownDiff = b.getInt("diff_pos", shownDiff); // the spinner restores this pick later, at layout
        }
        aiSwitch.setChecked(aiOn && !aiPrivate);
        if (aiPrivate) {
            aiSwitch.setEnabled(false);
            ((TextView) findViewById(R.id.ai_sub)).setText("AI is off for locked sections (Settings)");
        }
        diff.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View v, int pos, long id) {
                if (pos == shownDiff) return; // the first-layout callback (fresh or restored) reports the last known pick, not a user change
                shownDiff = pos;
                aiSwitch.setChecked(false); // a hand-picked difficulty means the user rates it
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
        showDue();
        prioViews = new ViewGroup[] {findViewById(R.id.prio_low), findViewById(R.id.prio_mid), findViewById(R.id.prio_high)};
        for (int p = 1; p <= 3; p++) {
            int picked = p;
            prioViews[p - 1].setOnClickListener(v -> {
                priority = picked;
                aiSwitch.setChecked(false); // a hand-picked priority means the user rates it
                showPriority();
            });
        }
        showPriority();
        dueBtn.setOnClickListener(v -> pickDue());
        findViewById(R.id.due_clear).setOnClickListener(v -> { dueAt = null; showDue(); });
        findViewById(R.id.save).setOnClickListener(v -> save());
    }

    @Override protected void onStart() {
        super.onStart();
        Section s = Db.get(this).getSection(sectionId);
        if (s != null && s.isLocked() && !App.isUnlocked(sectionId)) finish();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putBoolean("has_due", dueAt != null);
        if (dueAt != null) out.putLong("due_at", dueAt);
        out.putInt("priority", priority);
        out.putBoolean("ai_on", aiSwitch.isChecked());
        out.putInt("diff_pos", shownDiff);
    }

    private void showPriority() {
        for (int p = 1; p <= 3; p++) {
            GradientDrawable d = new GradientDrawable();
            d.setShape(GradientDrawable.OVAL);
            d.setColor(Look.priorityColor(this, p));
            if (p == priority) d.setStroke(Math.round(3 * getResources().getDisplayMetrics().density), Look.color(this, R.attr.qlInk));
            prioViews[p - 1].getChildAt(0).setBackground(d);
            prioViews[p - 1].setSelected(p == priority);
        }
    }

    private void showDue() {
        dueBtn.setText(dueAt == null ? "No due date"
                : DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(new Date(dueAt)));
    }

    private void pickDue() {
        Calendar c = Calendar.getInstance();
        if (dueAt != null) c.setTimeInMillis(dueAt);
        int defMin = Rating.prefs(this).getInt("due_default_min", 1080);
        new DatePickerDialog(this, (dp, y, m, d) ->
                new TimePickerDialog(this, (tp, h, min) -> {
                    Calendar r = Calendar.getInstance();
                    r.set(y, m, d, h, min, 0);
                    r.set(Calendar.MILLISECOND, 0);
                    dueAt = r.getTimeInMillis();
                    showDue();
                }, dueAt != null ? c.get(Calendar.HOUR_OF_DAY) : defMin / 60, dueAt != null ? c.get(Calendar.MINUTE) : defMin % 60,
                        android.text.format.DateFormat.is24HourFormat(this)).show(),
                c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void save() {
        String name = title.getText().toString().trim();
        if (name.isEmpty()) { Toast.makeText(this, "Title is required", Toast.LENGTH_SHORT).show(); return; }
        Db db = Db.get(this);
        int picked = diff.getSelectedItemPosition() + 1;
        boolean ai = aiSwitch.isChecked() && !aiPrivate;
        Task old = task == null ? null : db.getTask(taskId); // fresh: AI may have rated since open
        if (task != null && old == null) { finish(); return; }
        Long prevDue = old == null ? null : old.dueAt;
        Task t = old != null ? old : new Task();
        t.sectionId = sectionId;
        t.title = name;
        t.notes = notes.getText().toString();
        t.dueAt = dueAt;
        boolean rateIt = false;
        if (old == null || priority != task.priority) t.priority = priority; // untouched dots keep a fresher AI priority
        if (ai) {
            if (old == null) t.difficulty = picked; // an existing task keeps its fresh difficulty until the AI replies
            t.unrated = true;
            rateIt = true;
        } else {
            t.difficulty = picked;
            t.unrated = false;
        }
        long id;
        if (old == null) id = db.addTask(t); else { db.updateTask(t); id = t.id; }
        if (!Objects.equals(prevDue, dueAt)) Reminders.cancel(this, id); // drop snooze + stale notifications; sync re-arms 0-3
        afterTaskChanged(id);
        if (rateIt) Rating.rateAsync(this, id, null);
        finish();
    }

    private void afterTaskChanged(long taskId) { Reminders.sync(this, taskId); }
}
