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

public class MainActivity extends Activity {
    private ListView list;
    private ArrayAdapter<Section> adapter;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_list);
        ((TextView) findViewById(R.id.bar_title)).setText("Quest List");
        TextView empty = findViewById(R.id.empty);
        empty.setText("No sections yet. Tap + to add one.");
        list = findViewById(R.id.list);
        list.setEmptyView(empty);
        adapter = new ArrayAdapter<Section>(this, 0) {
            @Override public View getView(int pos, View v, ViewGroup parent) {
                if (v == null) v = LayoutInflater.from(getContext()).inflate(R.layout.row_section, parent, false);
                Section s = getItem(pos);
                ((TextView) v.findViewById(R.id.name)).setText(s.name);
                ((TextView) v.findViewById(R.id.count)).setText(Db.get(MainActivity.this).openTaskCount(s.id) + " open");
                return v;
            }
        };
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, pos, id) ->
                startActivity(new Intent(this, SectionActivity.class).putExtra("section_id", adapter.getItem(pos).id)));
        registerForContextMenu(list);
        findViewById(R.id.bar_add).setOnClickListener(v -> nameDialog("New section", "", this::addSection));
        findViewById(R.id.bar_settings).setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
    }

    @Override protected void onResume() {
        super.onResume();
        refresh();
        refreshXpBar();
        for (Task t : Db.get(this).unratedTasks()) Rating.rateAsync(this, t.id, this::refreshXpBar);
    }

    void refreshXpBar() { XpBar.bind(findViewById(R.id.xp_bar), Db.get(this).totalXp(), false); }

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

    @Override public void onCreateContextMenu(ContextMenu m, View v, ContextMenu.ContextMenuInfo i) {
        m.add(0, 1, 0, "Rename");
        m.add(0, 2, 1, "Move up");
        m.add(0, 3, 2, "Move down");
        m.add(0, 4, 3, "Delete");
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
                        .setMessage("Its tasks are removed too.")
                        .setPositiveButton("Delete", (d, w) -> { db.deleteSection(s.id); refresh(); refreshXpBar(); })
                        .setNegativeButton("Cancel", null).show();
                break;
            default: return false;
        }
        return true;
    }
}
