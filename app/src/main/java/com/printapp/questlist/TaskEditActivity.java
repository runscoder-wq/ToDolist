package com.printapp.questlist;

import android.app.Activity;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.Toast;
import java.text.DateFormat;
import java.util.Calendar;
import java.util.Date;

public class TaskEditActivity extends Activity {
    private static final int AUTO = 0; // spinner position for "not picked" (new tasks only)
    private long taskId, sectionId;
    private Task task;
    private Long dueAt;
    private EditText title, notes;
    private Button dueBtn;
    private Spinner diff;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_task_edit);
        taskId = getIntent().getLongExtra("task_id", -1);
        sectionId = getIntent().getLongExtra("section_id", -1);
        title = findViewById(R.id.title);
        notes = findViewById(R.id.notes);
        dueBtn = findViewById(R.id.due);
        diff = findViewById(R.id.difficulty);

        String[] opts = new String[6];
        opts[0] = "Auto (rate with AI)";
        for (int d = 1; d <= 5; d++) opts[d] = d + " (" + Xp.forDifficulty(d) + " XP)";
        diff.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, opts));

        if (taskId >= 0) {
            task = Db.get(this).getTask(taskId);
            if (task == null) { finish(); return; }
            sectionId = task.sectionId;
            title.setText(task.title);
            notes.setText(task.notes);
            dueAt = task.dueAt;
            diff.setSelection(task.unrated ? AUTO : task.difficulty);
        }
        showDue();
        dueBtn.setOnClickListener(v -> pickDue());
        findViewById(R.id.due_clear).setOnClickListener(v -> { dueAt = null; showDue(); });
        findViewById(R.id.save).setOnClickListener(v -> save());
    }

    @Override protected void onStart() {
        super.onStart();
        Section s = Db.get(this).getSection(sectionId);
        if (s != null && s.isLocked() && !App.isUnlocked(sectionId)) finish();
    }

    private void showDue() {
        dueBtn.setText(dueAt == null ? "No due date"
                : DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(new Date(dueAt)));
    }

    private void pickDue() {
        Calendar c = Calendar.getInstance();
        if (dueAt != null) c.setTimeInMillis(dueAt);
        new DatePickerDialog(this, (dp, y, m, d) ->
                new TimePickerDialog(this, (tp, h, min) -> {
                    Calendar r = Calendar.getInstance();
                    r.set(y, m, d, h, min, 0);
                    r.set(Calendar.MILLISECOND, 0);
                    dueAt = r.getTimeInMillis();
                    showDue();
                }, 18, 0, android.text.format.DateFormat.is24HourFormat(this)).show(),
                c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void save() {
        String name = title.getText().toString().trim();
        if (name.isEmpty()) { Toast.makeText(this, "Title is required", Toast.LENGTH_SHORT).show(); return; }
        Db db = Db.get(this);
        int pick = diff.getSelectedItemPosition();
        Task old = task == null ? null : db.getTask(taskId); // fresh: AI may have rated since open
        if (task != null && old == null) { finish(); return; }
        Task t = old != null ? old : new Task();
        t.sectionId = sectionId;
        t.title = name;
        t.notes = notes.getText().toString();
        t.dueAt = dueAt;
        boolean rateIt = false;
        if (pick != AUTO) { t.difficulty = pick; t.unrated = false; }
        else if (old == null) { t.difficulty = 2; t.unrated = true; rateIt = true; }
        else if (old.unrated) rateIt = true; // t already holds fresh difficulty/unrated
        // else: existing rated task left on Auto keeps its rating
        long id;
        if (old == null) id = db.addTask(t); else { db.updateTask(t); id = t.id; }
        afterTaskChanged(id);
        if (rateIt) Rating.rateAsync(this, id, null);
        finish();
    }

    /** Task 8 hooks reminder scheduling here. */
    private void afterTaskChanged(long taskId) {}
}
