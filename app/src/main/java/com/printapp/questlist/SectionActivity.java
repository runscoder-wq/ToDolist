package com.printapp.questlist;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;
import java.text.DateFormat;
import java.util.Date;

public class SectionActivity extends Activity {
    private long sectionId;
    private ArrayAdapter<Task> adapter;
    private View xpBar;
    private int lastXp;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_list);
        sectionId = getIntent().getLongExtra("section_id", -1);
        Section s = Db.get(this).getSection(sectionId);
        if (s == null) { finish(); return; }
        ((TextView) findViewById(R.id.bar_title)).setText(s.name);
        findViewById(R.id.bar_settings).setVisibility(View.GONE);
        TextView empty = findViewById(R.id.empty);
        empty.setText("No tasks yet. Tap + to add one.");
        xpBar = findViewById(R.id.xp_bar);
        ListView list = findViewById(R.id.list);
        list.setEmptyView(empty);
        adapter = new ArrayAdapter<Task>(this, 0) {
            @Override public View getView(int pos, View v, ViewGroup parent) {
                if (v == null) v = LayoutInflater.from(getContext()).inflate(R.layout.row_task, parent, false);
                Task t = getItem(pos);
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
        list.setOnItemClickListener((p, v, pos, id) -> edit(adapter.getItem(pos).id));
        list.setOnItemLongClickListener((p, v, pos, id) -> {
            Task t = adapter.getItem(pos);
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
    }

    private void toggle(Task t, boolean done) {
        Db.get(this).setDone(t.id, done);
        afterTaskChanged(t.id);
        refresh();
        syncXp(true);
    }

    private void syncXp(boolean animate) {
        int now = Db.get(this).totalXp();
        if (Xp.levelOf(now).level > Xp.levelOf(lastXp).level)
            Toast.makeText(this, "Level up!", Toast.LENGTH_SHORT).show();
        lastXp = now;
        XpBar.bind(xpBar, now, animate);
    }

    private void refresh() {
        adapter.clear();
        adapter.addAll(Db.get(this).listTasks(sectionId));
    }

    /** Task 8 hooks reminder scheduling here. */
    private void afterTaskChanged(long taskId) {}
}
