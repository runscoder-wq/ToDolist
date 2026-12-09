package com.printapp.questlist;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.PopupWindow;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class SectionActivity extends BaseActivity {
    private long sectionId;
    private ArrayAdapter<Task> adapter;
    private View xpBar;
    private int lastXp;
    private static final Task DONE_HEADER = new Task(); // sentinel row for the "Done (N)" toggle
    private boolean showDone;
    private int doneCount;
    private PopupWindow sortPop; // dismissed in onPause so rotation/lock-gate finish() cannot leak it
    private final Set<Long> pendingTicks = new HashSet<>(); // ticked, animating, not yet saved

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
                    if (v == null) {
                        TextView h = (TextView) LayoutInflater.from(getContext()).inflate(android.R.layout.simple_list_item_1, parent, false);
                        h.setTextSize(12);
                        h.setTypeface(Typeface.create("sans-serif-black", Typeface.NORMAL));
                        h.setTextColor(Look.color(SectionActivity.this, R.attr.qlMuted));
                        v = h;
                    }
                    ((TextView) v).setText("DONE (" + doneCount + ") " + (showDone ? "\u25be" : "\u25b8"));
                    return v;
                }
                if (v == null) v = LayoutInflater.from(getContext()).inflate(R.layout.row_task, parent, false);
                View row = v;
                row.animate().cancel(); // a recycled row must never stay faded out
                row.setAlpha(1f);
                row.setTranslationY(0f);
                CheckBox cb = v.findViewById(R.id.check);
                cb.setEnabled(true);
                cb.setOnCheckedChangeListener(null); // avoid firing from recycled state
                cb.setChecked(t.doneAt != null);
                cb.setOnCheckedChangeListener((c, checked) -> {
                    if (checked == (t.doneAt != null)) return;
                    if (!checked) { toggle(t, false); return; }
                    c.setEnabled(false); // no double tap mid-animation
                    pendingTicks.add(t.id);
                    row.animate().alpha(0f).translationY(12 * getResources().getDisplayMetrics().density)
                            .setDuration(180).setListener(new AnimatorListenerAdapter() {
                                private boolean cancelled;
                                @Override public void onAnimationCancel(Animator a) { cancelled = true; }
                                @Override public void onAnimationEnd(Animator a) { // also runs after a cancel
                                    row.animate().setListener(null);
                                    row.setAlpha(1f);
                                    row.setTranslationY(0f);
                                    c.setEnabled(true);
                                    if (!commitTick(t.id)) return; // already committed by refresh or onPause
                                    Runnable ui = () -> { if (!isFinishing() && !isDestroyed()) { refresh(); syncXp(true); } };
                                    // a cancel comes from getView during layout: refresh after it, not inside it
                                    if (cancelled) list.post(ui); else ui.run();
                                }
                            });
                });
                long now = System.currentTimeMillis();
                boolean late = TaskOrder.isLate(t, now); // false for done tasks
                boolean done = t.doneAt != null;
                v.setBackgroundResource(late ? R.drawable.bg_card_late : R.drawable.bg_card);
                v.findViewById(R.id.late_tag).setVisibility(late ? View.VISIBLE : View.GONE);
                View dot = v.findViewById(R.id.dot);
                dot.setBackgroundTintList(ColorStateList.valueOf(Look.priorityColor(SectionActivity.this, t.priority)));
                dot.setContentDescription(t.priority >= 3 ? "High priority" : t.priority == 2 ? "Mid priority" : "Low priority");
                dot.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
                TextView title = v.findViewById(R.id.title);
                title.setText(t.title);
                title.setTextColor(Look.color(SectionActivity.this, done ? R.attr.qlMuted : R.attr.qlInk));
                title.setPaintFlags(done
                        ? title.getPaintFlags() | android.graphics.Paint.STRIKE_THRU_TEXT_FLAG
                        : title.getPaintFlags() & ~android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
                String xp = t.unrated ? "?" : "+" + t.xp + " XP";
                String date = t.dueAt == null ? null
                        : DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(new Date(t.dueAt));
                TextView meta = v.findViewById(R.id.meta);
                meta.setText(late ? TaskOrder.lateLabel(t.dueAt, now) + " \u00b7 " + date
                        : date == null ? xp : date + " \u00b7 " + xp);
                meta.setTextColor(Look.color(SectionActivity.this, late ? R.attr.qlLateText : R.attr.qlMuted));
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
        findViewById(R.id.bar_add).setContentDescription("Add task");
        View back = findViewById(R.id.bar_back);
        back.setVisibility(View.VISIBLE);
        back.setOnClickListener(v -> finish());
        TextView chip = findViewById(R.id.sort_chip);
        chip.setVisibility(View.VISIBLE);
        chip.setOnClickListener(this::showSortMenu);
    }

    private String sortMode() { return Rating.prefs(this).getString("sort_" + sectionId, "priority"); }

    private void showSortMenu(View anchor) {
        LinearLayout panel = (LinearLayout) LayoutInflater.from(this).inflate(R.layout.popup_sort, null);
        PopupWindow pop = sortPop = new PopupWindow(panel, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, true);
        String current = sortMode();
        int pad = Math.round(14 * getResources().getDisplayMetrics().density);
        for (int i = 0; i < TaskOrder.MODES.length; i++) {
            String mode = TaskOrder.MODES[i];
            boolean on = mode.equals(current);
            TextView o = new TextView(this);
            o.setText((on ? "\u2713  " : "     ") + TaskOrder.LABELS[i]);
            o.setTextSize(15);
            o.setTypeface(null, on ? Typeface.BOLD : Typeface.NORMAL);
            o.setTextColor(Look.color(this, R.attr.qlInk));
            o.setPadding(pad, pad * 3 / 4, pad, pad * 3 / 4);
            o.setMinHeight(Math.round(48 * getResources().getDisplayMetrics().density));
            o.setGravity(android.view.Gravity.CENTER_VERTICAL);
            android.util.TypedValue tv = new android.util.TypedValue();
            getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
            o.setBackgroundResource(tv.resourceId);
            o.setStateListAnimator(android.animation.AnimatorInflater.loadStateListAnimator(this, R.animator.press_sink));
            o.setOnClickListener(x -> {
                Rating.prefs(this).edit().putString("sort_" + sectionId, mode).apply();
                pop.dismiss();
                refresh();
            });
            panel.addView(o, i); // above the footer
        }
        pop.setAnimationStyle(R.style.QL_PopAnim);
        pop.showAsDropDown(anchor);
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
        if (sortPop != null) sortPop.dismiss();
        commitPendingTicks(); // backing out mid-animation must not lose the tick
        if (isFinishing()) App.relock(sectionId); // leaving the section locks it again at once
    }

    private void toggle(Task t, boolean done) {
        Db.get(this).setDone(t.id, done);
        afterTaskChanged(t.id);
        refresh();
        syncXp(true);
    }

    private void syncXp(boolean animate) {
        int now = Db.get(this).totalXp();
        int before = Xp.levelOf(lastXp).level, after = Xp.levelOf(now).level;
        if (after > before) {
            if (Xp.rankIndex(after) == Xp.rankIndex(before)) Toast.makeText(this, "Level up!", Toast.LENGTH_SHORT).show();
            ((ProgressBar) xpBar.findViewById(R.id.xp_progress)).setProgress(0); // fill up from empty, not backwards
        }
        lastXp = now;
        XpBar.bind(xpBar, now, animate);
        celebrateRank(now);
    }

    /** Saves a tick once (Db + reminders); the set doubles as the once-guard. */
    private boolean commitTick(long id) {
        if (!pendingTicks.remove(id)) return false;
        Db.get(this).setDone(id, true);
        afterTaskChanged(id);
        return true;
    }

    private void commitPendingTicks() { for (Long id : new ArrayList<>(pendingTicks)) commitTick(id); }

    private void refresh() {
        commitPendingTicks(); // rebinding cancels running tick animations; their data must already be in
        String mode = sortMode();
        String label = TaskOrder.LABELS[0]; // arrange treats unknown modes as priority too
        for (int i = 0; i < TaskOrder.MODES.length; i++) if (TaskOrder.MODES[i].equals(mode)) label = TaskOrder.LABELS[i];
        ((TextView) findViewById(R.id.sort_chip)).setText(label + "  \u25be");
        adapter.clear();
        List<Task> open = new ArrayList<>(), done = new ArrayList<>();
        for (Task t : Db.get(this).listTasks(sectionId)) (t.doneAt == null ? open : done).add(t); // done keeps Db order
        doneCount = done.size();
        adapter.addAll(TaskOrder.arrange(open, mode, System.currentTimeMillis()));
        if (doneCount > 0) adapter.add(DONE_HEADER);
        if (showDone) adapter.addAll(done);
    }

    private void afterTaskChanged(long taskId) { Reminders.sync(this, taskId); }
}
