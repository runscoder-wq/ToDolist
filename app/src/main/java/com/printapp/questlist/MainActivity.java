package com.printapp.questlist;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.ContextMenu;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.List;

public class MainActivity extends BaseActivity {
    private ListView list;
    private ArrayAdapter<Section> adapter;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_home);
        ((TextView) findViewById(R.id.bar_title)).setText("Quest List");
        findViewById(R.id.bar_add).setVisibility(View.GONE);
        TextView rank = findViewById(R.id.xp_rank);
        rank.setTextSize(24);
        rank.setTypeface(android.graphics.Typeface.create("sans-serif-black", android.graphics.Typeface.NORMAL));
        rank.setBackgroundResource(R.drawable.bg_highlight);
        TextView empty = findViewById(R.id.empty);
        empty.setText("No sections yet. Tap + NEW SECTION to add one.");
        list = findViewById(R.id.list);
        list.setEmptyView(empty);
        adapter = new ArrayAdapter<Section>(this, 0) {
            @Override public View getView(int pos, View v, ViewGroup parent) {
                if (v == null) v = LayoutInflater.from(getContext()).inflate(R.layout.row_section, parent, false);
                Section s = getItem(pos);
                ((TextView) v.findViewById(R.id.name)).setText(s.isLocked() ? "\uD83D\uDD12 " + s.name : s.name);
                TextView count = v.findViewById(R.id.count);
                if (s.isLocked()) count.setText("locked");
                else {
                    Db db = Db.get(MainActivity.this);
                    int late = db.lateTaskCount(s.id, System.currentTimeMillis());
                    String lateTxt = late > 0 ? late + " late" : "";
                    android.text.SpannableString sp = new android.text.SpannableString(
                            (late > 0 ? lateTxt + " \u00B7 " : "") + db.openTaskCount(s.id) + " open");
                    if (late > 0) sp.setSpan(new android.text.style.ForegroundColorSpan(
                            Look.color(MainActivity.this, R.attr.qlLateText)), 0, lateTxt.length(), 0);
                    count.setText(sp);
                }
                return v;
            }
        };
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, pos, id) -> {
            Section s = adapter.getItem(pos);
            Runnable open = () -> startActivity(new Intent(this, SectionActivity.class).putExtra("section_id", s.id));
            if (s.isLocked() && !App.isUnlocked(s.id))
                askPassword(s, () -> { App.markUnlocked(s.id); if (!isFinishing() && !isDestroyed()) open.run(); });
            else open.run();
        });
        registerForContextMenu(list);
        findViewById(R.id.add_section).setOnClickListener(v -> nameDialog("New section", "", this::addSection));
        findViewById(R.id.bar_settings).setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
        findViewById(R.id.banner).setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
        Reminders.rescheduleAll(this);
        if (android.os.Build.VERSION.SDK_INT >= 33 && !Rating.prefs(this).getBoolean("asked_notif", false)) {
            Rating.prefs(this).edit().putBoolean("asked_notif", true).apply();
            requestPermissions(new String[] {android.Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
    }

    @Override protected void onResume() {
        super.onResume();
        refresh();
        refreshXpBar();
        ((TextView) findViewById(R.id.rank_label)).setText(rankLabel(Rating.prefs(this).getString("user_name", "")));
        findViewById(R.id.banner).setVisibility(Reminders.allOk(this) ? View.GONE : View.VISIBLE);
        for (Task t : Db.get(this).unratedTasks()) Rating.rateAsync(this, t.id, this::refreshXpBar);
        App.setOnDataChanged(() -> { refresh(); refreshXpBar(); });
    }

    @Override protected void onPause() {
        super.onPause();
        App.setOnDataChanged(null);
    }

    void refreshXpBar() {
        int xp = Db.get(this).totalXp();
        XpBar.bind(findViewById(R.id.xp_bar), xp, false);
        celebrateRank(xp);
    }

    /** "NEEL'S RANK", "JAMES' RANK", or "YOUR RANK" when no name is set. */
    static String rankLabel(String name) {
        String n = name == null ? "" : name.trim().toUpperCase(java.util.Locale.getDefault());
        if (n.isEmpty()) return "YOUR RANK";
        return n + (n.endsWith("S") ? "' RANK" : "'S RANK");
    }

    private void refresh() {
        List<Section> l = Db.get(this).listSections();
        adapter.clear();
        adapter.addAll(l);
    }

    private void addSection(String name) { Db.get(this).addSection(name); refresh(); }

    private void nameDialog(String title, String initial, java.util.function.Consumer<String> ok) {
        EditText e = new EditText(this);
        e.setText(initial);
        e.setSelection(initial.length());
        new AlertDialog.Builder(this).setTitle(title).setView(e)
                .setPositiveButton("OK", (d, w) -> {
                    String n = e.getText().toString().trim();
                    if (n.isEmpty()) Toast.makeText(this, "Name can't be empty", Toast.LENGTH_SHORT).show();
                    else ok.accept(n);
                })
                .setNegativeButton("Cancel", null).show();
    }

    /** Posted notifications may show the old title, so clear them, then reschedule with the new lock state. */
    private void afterLockChanged(Section s) { // may run after this activity died, so use the app context
        android.content.Context c = getApplicationContext();
        for (Task t : Db.get(c).listTasks(s.id)) Reminders.cancelNotifications(c, t.id);
        Reminders.rescheduleAll(c);
    }

    private static EditText pwField(android.content.Context c, String hint) {
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        return e;
    }

    private void askPassword(Section s, Runnable onOk) {
        EditText e = pwField(this, "Password");
        new AlertDialog.Builder(this).setTitle("Password for \"" + s.name + "\"").setView(e)
                .setPositiveButton("OK", (d, w) -> {
                    String pw = e.getText().toString();
                    new Thread(() -> {
                        boolean ok = Lock.verify(pw, s.pwSalt, s.pwHash);
                        runOnUiThread(() -> {
                            if (ok) onOk.run(); // onOk must cope with a dead activity
                            else if (!isFinishing() && !isDestroyed()) Toast.makeText(this, "Wrong password", Toast.LENGTH_SHORT).show();
                        });
                    }).start();
                })
                .setNegativeButton("Cancel", null).show();
    }

    private void newPasswordDialog(Section s, String title) {
        android.widget.LinearLayout box = new android.widget.LinearLayout(this);
        box.setOrientation(android.widget.LinearLayout.VERTICAL);
        box.setPadding(48, 16, 48, 0);
        EditText a = pwField(this, "Password"), b = pwField(this, "Confirm password");
        box.addView(a);
        box.addView(b);
        new AlertDialog.Builder(this).setTitle(title).setView(box)
                .setPositiveButton("OK", (d, w) -> {
                    String p1 = a.getText().toString();
                    if (p1.isEmpty()) { Toast.makeText(this, "Password can't be empty", Toast.LENGTH_SHORT).show(); return; }
                    if (!p1.equals(b.getText().toString())) { Toast.makeText(this, "Passwords don't match", Toast.LENGTH_SHORT).show(); return; }
                    new Thread(() -> {
                        String salt = Lock.newSalt(), hash = Lock.hash(p1, salt);
                        runOnUiThread(() -> {
                            Db.get(getApplicationContext()).setSectionLock(s.id, hash, salt);
                            afterLockChanged(s);
                            if (isFinishing() || isDestroyed()) return;
                            refresh();
                        });
                    }).start();
                })
                .setNegativeButton("Cancel", null).show();
    }

    @Override public void onCreateContextMenu(ContextMenu m, View v, ContextMenu.ContextMenuInfo i) {
        Section s = adapter.getItem(((android.widget.AdapterView.AdapterContextMenuInfo) i).position);
        m.add(0, 1, 0, "Rename");
        m.add(0, 2, 1, "Move up");
        m.add(0, 3, 2, "Move down");
        m.add(0, 4, 3, "Delete");
        if (s.isLocked()) {
            m.add(0, 6, 4, "Change password");
            m.add(0, 7, 5, "Remove lock");
        } else m.add(0, 5, 4, "Lock");
    }

    @Override public boolean onContextItemSelected(MenuItem item) {
        Section s = adapter.getItem(((android.widget.AdapterView.AdapterContextMenuInfo) item.getMenuInfo()).position);
        Db db = Db.get(this);
        switch (item.getItemId()) {
            case 1: nameDialog("Rename section", s.name, n -> { db.renameSection(s.id, n); refresh(); }); break;
            case 2: db.moveSection(s.id, -1); refresh(); break;
            case 3: db.moveSection(s.id, 1); refresh(); break;
            case 4:
                new AlertDialog.Builder(this).setTitle("Delete \"" + s.name + "\"?")
                        .setMessage(s.isLocked() ? "This section is locked, but deleting it needs no password. All its tasks will be deleted. Earned XP is kept."
                                : "Its tasks are deleted too. Earned XP is kept.")
                        .setPositiveButton("Delete", (d, w) -> {
                            for (Task t : db.listTasks(s.id)) Reminders.cancel(this, t.id);
                            db.deleteSection(s.id); refresh(); refreshXpBar(); })
                        .setNegativeButton("Cancel", null).show();
                break;
            case 5: newPasswordDialog(s, "Lock \"" + s.name + "\""); break;
            case 6: askPassword(s, () -> { if (!isFinishing() && !isDestroyed()) newPasswordDialog(s, "New password"); }); break;
            case 7: askPassword(s, () -> { Db.get(getApplicationContext()).setSectionLock(s.id, null, null); afterLockChanged(s); if (isFinishing() || isDestroyed()) return; refresh(); }); break;
            default: return false;
        }
        return true;
    }
}
