package com.printapp.questlist;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import java.text.DateFormat;
import java.util.Date;
import java.util.List;

public class SectionActivity extends BaseActivity {
    private long sectionId;
    private ArrayAdapter<Task> adapter;
    private View xpBar;
    private int lastXp;
    private static final Task DONE_HEADER = new Task(); // sentinel row for the "Done (N)" toggle
    private boolean showDone;
    private int doneCount;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        sectionId = getIntent().getLongExtra("section_id", -1);
        Section s = Db.get(this).getSection(sectionId);
        if (s == null) { finish(); return; }
        if (s.isLocked()) getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE); // keep titles out of Recents
        setContentView(R.layout.activity_list);
        ((TextView) findViewById(R.id.bar_title)).setText(s.name);
        findViewById(R.id.bar_settings).setVisibility(View.GONE);
        TextView empty = findViewById(R.id.empty);
        empty.setText("No tasks yet. Tap + to add one.");
        xpBar = findViewById(R.id.xp_bar);
        ListView list = findViewById(R.id.list);
        list.setEmptyView(empty);
        adapter = new ArrayAdapter<Task>(this, 0) {
            @Override public int getViewTypeCount() { return 2; }
            @Override public int getItemViewType(int pos) { return getItem(pos) == DONE_HEADER ? 1 : 0; }
            @Override public View getView(int pos, View v, ViewGroup parent) {
                Task t = getItem(pos);
                if (t == DONE_HEADER) {
                    if (v == null) v = LayoutInflater.from(getContext()).inflate(android.R.layout.simple_list_item_1, parent, false);
                    ((TextView) v).setText("Done (" + doneCount + ") " + (showDone ? "\u25be" : "\u25b8"));
                    return v;
                }
                if (v == null) v = LayoutInflater.from(getContext()).inflate(R.layout.row_task, parent, false);
                CheckBox cb = v.findViewById(R.id.check);
                cb.setOnCheckedChangeListener(null); // avoid firing from recycled state
                cb.setChecked(t.doneAt != null);
                cb.setOnCheckedChangeListener((c, checked) -> {
                    if (checked == (t.doneAt != null)) return;
                    toggle(t, checked);
                });
                TextView title = v.findViewById(R.id.title);
                title.setText(t.title);
                title.setPaintFlags(t.doneAt != null
                        ? title.getPaintFlags() | android.graphics.Paint.STRIKE_THRU_TEXT_FLAG
                        : title.getPaintFlags() & ~android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
                TextView due = v.findViewById(R.id.due);
                if (t.dueAt == null) due.setVisibility(View.GONE);
                else {
                    due.setVisibility(View.VISIBLE);
                    due.setText(DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(new Date(t.dueAt)));
                    due.setTextColor(t.doneAt == null && t.dueAt < System.currentTimeMillis()
                            ? Color.RED : title.getTextColors().getDefaultColor());
                }
                ((TextView) v.findViewById(R.id.badge)).setText(t.unrated ? "?" : "+" + t.xp + " XP");
                return v;
            }
        };
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, pos, id) -> {
            Task t = adapter.getItem(pos);
            if (t == DONE_HEADER) { showDone = !showDone; refresh(); }
            else edit(t.id);
        });
        list.setOnItemLongClickListener((p, v, pos, id) -> {
            Task t = adapter.getItem(pos);
            if (t == DONE_HEADER) return false;
            new AlertDialog.Builder(this).setTitle("Delete \"" + t.title + "\"?")
                    .setPositiveButton("Delete", (d, w) -> {
                        Db.get(this).deleteTask(t.id);
                        afterTaskChanged(t.id);
                        refresh();
                        syncXp(false);
                    })
                    .setNegativeButton("Cancel", null).show();
            return true;
        });
        findViewById(R.id.bar_add).setOnClickListener(v -> edit(-1));
    }

    private void edit(long taskId) {
        Intent i = new Intent(this, TaskEditActivity.class).putExtra("section_id", sectionId);
        if (taskId >= 0) i.putExtra("task_id", taskId);
        startActivity(i);
    }

    @Override protected void onStart() {
        super.onStart();
        Section s = Db.get(this).getSection(sectionId);
        if (s != null && s.isLocked() && !App.isUnlocked(sectionId)) finish();
    }

    @Override protected void onResume() {
        super.onResume();
        if (adapter == null) return;
        refresh();
        lastXp = Db.get(this).totalXp();
        XpBar.bind(xpBar, lastXp, false);
        App.setOnDataChanged(() -> { refresh(); syncXp(true); });
    }

    @Override protected void onPause() {
        super.onPause();
        App.setOnDataChanged(null);
    }

    private void toggle(Task t, boolean done) {
        Db.get(this).setDone(t.id, done);
        afterTaskChanged(t.id);
        refresh();
        syncXp(true);
    }

    private void syncXp(boolean animate) {
        int now = Db.get(this).totalXp();
        if (Xp.levelOf(now).level > Xp.levelOf(lastXp).level) {
            Toast.makeText(this, "Level up!", Toast.LENGTH_SHORT).show();
            ((ProgressBar) xpBar.findViewById(R.id.xp_progress)).setProgress(0); // fill up from empty, not backwards
        }
        lastXp = now;
        XpBar.bind(xpBar, now, animate);
    }

    private void refresh() {
        adapter.clear();
        List<Task> all = Db.get(this).listTasks(sectionId); // open first, then done
        doneCount = 0;
        for (Task t : all) if (t.doneAt != null) doneCount++;
        int open = all.size() - doneCount;
        adapter.addAll(all.subList(0, open));
        if (doneCount > 0) adapter.add(DONE_HEADER);
        if (showDone) adapter.addAll(all.subList(open, all.size()));
    }

    private void afterTaskChanged(long taskId) { Reminders.sync(this, taskId); }
}
