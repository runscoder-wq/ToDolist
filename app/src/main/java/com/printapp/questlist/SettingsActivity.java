package com.printapp.questlist;

import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputFilter;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Calendar;
import java.util.HashMap;
import java.util.Map;

public class SettingsActivity extends BaseActivity {
    private static final int REQ_BACKUP = 1, REQ_RESTORE = 2;
    private static final int MAX_BACKUP_BYTES = 20 * 1024 * 1024; // a picked file is untrusted: don't read a huge one into memory
    private static final String DOTS = new String(new char[16]).replace('\0', '\u2022');
    private SharedPreferences p;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_settings);
        p = Rating.prefs(this);
        ((TextView) findViewById(R.id.bar_title)).setText("Settings");
        findViewById(R.id.bar_settings).setVisibility(View.GONE);
        findViewById(R.id.bar_add).setVisibility(View.GONE);
        View back = findViewById(R.id.bar_back);
        back.setVisibility(View.VISIBLE);
        back.setOnClickListener(v -> finish());

        // ---- you ----
        bindName();
        findViewById(R.id.name_chip).setOnClickListener(v -> textDialog("Your name", p.getString("user_name", ""), null, 40, n -> {
            p.edit().putString("user_name", n).apply();
            bindName();
        }));
        bindTheme(R.id.theme_light, "light", "Light");
        bindTheme(R.id.theme_dark, "dark", "Dark");
        bindTheme(R.id.theme_auto, "auto", "Auto");

        // ---- alarms & reminders: every change reschedules, so no stale alarm fires on old settings ----
        sw(R.id.rem_day, "rem_day", "Day-before notice", true);
        choice(R.id.rem_early_min, "rem_early_min", 60, "Early alarm", new int[] {15, 30, 60, 120}, new String[] {"15 min", "30 min", "1 h", "2 h"});
        sw(R.id.rem_early, "rem_early", "Early alarm", true);
        sw(R.id.rem_due, "rem_due", "Alarm at due time", true);
        time(R.id.rem_overdue_min, "rem_overdue_min", 540, "Daily overdue nudge");
        sw(R.id.rem_overdue, "rem_overdue", "Daily overdue nudge", true);
        choice(R.id.snooze_min, "snooze_min", 10, "Snooze length", new int[] {5, 10, 15}, new String[] {"5 min", "10 min", "15 min"});
        choice(R.id.ring_sec, "ring_sec", 120, "Ring for", new int[] {60, 120, 300}, new String[] {"1 min", "2 min", "5 min"});
        time(R.id.due_default_min, "due_default_min", 1080, "Default due time");

        // ---- AI: the key is never put in a view; only its presence is shown ----
        TextView ks = findViewById(R.id.key_status);
        ks.setTextIsSelectable(false);
        ks.setLongClickable(false);
        ks.setFocusable(false);
        bindKey();
        findViewById(R.id.paste_key).setOnClickListener(v -> pasteKey());
        findViewById(R.id.test_key).setOnClickListener(v -> testKey());
        findViewById(R.id.remove_key).setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("Remove the saved key?").setMessage("AI rating stops until you paste a key again.")
                .setPositiveButton("Remove", (d, w) -> {
                    p.edit().remove("gemini_key").apply();
                    bindKey();
                    toast("Key removed");
                })
                .setNegativeButton("Cancel", null).show());
        findViewById(R.id.paste_key).setContentDescription("Paste new key from clipboard");
        findViewById(R.id.test_key).setContentDescription("Test key");
        findViewById(R.id.remove_key).setContentDescription("Remove key");
        View help = findViewById(R.id.key_help);
        help.setContentDescription("How do I get a free key?");
        help.setOnClickListener(v -> startActivity(new Intent(this, KeyHelpActivity.class)));
        bindModel();
        findViewById(R.id.model_chip).setOnClickListener(v -> textDialog("Gemini model", Rating.model(this), "Reset to default", 0, m -> {
            if (!m.isEmpty() && !BackupCodec.validModel(m)) { toast("Model names use letters, numbers, dots and dashes"); return; }
            if (m.isEmpty()) p.edit().remove("gemini_model").apply();
            else p.edit().putString("gemini_model", m).apply();
            bindModel();
        }));
        sw(R.id.ai_private_locked, "ai_private_locked", "Keep locked sections private", false);

        // ---- your data ----
        findViewById(R.id.backup).setContentDescription("Back up to a file");
        findViewById(R.id.restore).setContentDescription("Restore from a backup file");
        findViewById(R.id.backup).setOnClickListener(v -> {
            Runnable save = () -> pick(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE).setType("application/json")
                    .putExtra(Intent.EXTRA_TITLE, "TaskMaster-backup-" + java.time.LocalDate.now() + ".json"), REQ_BACKUP);
            boolean anyLocked = false;
            for (Section s : Db.get(this).allSections()) anyLocked |= s.isLocked();
            if (!anyLocked) { save.run(); return; }
            new AlertDialog.Builder(this)
                    .setMessage("This file will include your locked sections in readable form. Keep it private.")
                    .setPositiveButton("Continue", (d, w) -> save.run())
                    .setNegativeButton("Cancel", null).show();
        });
        findViewById(R.id.restore).setOnClickListener(v -> pick(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), REQ_RESTORE));

        // ---- footer ----
        String version = "";
        try { version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName; }
        catch (android.content.pm.PackageManager.NameNotFoundException ignored) { }
        ((TextView) findViewById(R.id.version)).setText("Version " + version);
        ((TextView) findViewById(R.id.copyright)).setText("\u00a9 2026 Neel Bane. All rights reserved.");
    }

    @Override protected void onResume() {
        super.onResume();
        Uri pkg = Uri.parse("package:" + getPackageName());
        row(R.id.perm_notif, "Notifications", Reminders.notificationsOk(this),
                new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
        row(R.id.perm_exact, "Exact alarms", Reminders.exactOk(this),
                new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkg));
        row(R.id.perm_full, "Full-screen alerts", Reminders.fullScreenOk(this),
                new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, pkg));
    }

    private void row(int id, String label, boolean ok, Intent fix) {
        TextView v = findViewById(id);
        v.setText(ok ? "\u2713 OK" : "Fix \u203a");
        v.setTextColor(Look.color(this, ok ? R.attr.qlInk : R.attr.qlBg));
        v.setBackgroundResource(ok ? 0 : R.drawable.bg_chip);
        v.setBackgroundTintList(ok ? null : ColorStateList.valueOf(Look.color(this, R.attr.qlLateText)));
        v.setContentDescription(label + (ok ? ": OK" : ": needs fixing, tap to fix"));
        v.setOnClickListener(ok ? null : x -> {
            try { startActivity(fix); } catch (android.content.ActivityNotFoundException e) {
                Toast.makeText(this, "Open system settings to fix this", Toast.LENGTH_SHORT).show();
            }
        });
        v.setClickable(!ok);
    }

    // ---- rows ----

    private void bindName() {
        String n = p.getString("user_name", "").trim();
        TextView chip = findViewById(R.id.name_chip);
        chip.setText(n.isEmpty() ? "Add name" : n);
        chip.setContentDescription("Name: " + (n.isEmpty() ? "not set" : n));
    }

    private void bindTheme(int id, String mode, String label) {
        TextView t = findViewById(id);
        boolean sel = mode.equals(Look.themeMode(this));
        t.setBackgroundTintList(sel ? ColorStateList.valueOf(Look.color(this, R.attr.qlYellow)) : null);
        t.setTextColor(Look.color(this, sel ? R.attr.qlOnYellow : R.attr.qlInk));
        t.setSelected(sel);
        t.setContentDescription("Theme " + label + (sel ? ", selected" : ""));
        t.setOnClickListener(v -> { if (!sel) Look.setThemeMode(this, mode); });
    }

    /** All switches default to on. */
    private void sw(int id, String key, String desc, boolean alarm) {
        Switch s = findViewById(id);
        Look.styleSwitch(s);
        s.setChecked(p.getBoolean(key, true));
        s.setContentDescription(desc);
        s.setOnCheckedChangeListener((v, on) -> {
            p.edit().putBoolean(key, on).apply();
            if (alarm) Reminders.rescheduleAll(this);
        });
    }

    private void choice(int id, String key, int def, String title, int[] vals, String[] labels) {
        TextView chip = findViewById(id);
        Runnable show = () -> {
            int i = indexOf(vals, p.getInt(key, def));
            chip.setText(i >= 0 ? labels[i] : String.valueOf(p.getInt(key, def)));
            chip.setContentDescription(title + ": " + chip.getText());
        };
        show.run();
        chip.setOnClickListener(v -> new AlertDialog.Builder(this).setTitle(title)
                .setSingleChoiceItems(labels, indexOf(vals, p.getInt(key, def)), (d, w) -> {
                    p.edit().putInt(key, vals[w]).apply();
                    Reminders.rescheduleAll(this);
                    show.run();
                    d.dismiss();
                })
                .setNegativeButton("Cancel", null).show());
    }

    private static int indexOf(int[] a, int v) {
        for (int i = 0; i < a.length; i++) if (a[i] == v) return i;
        return -1;
    }

    /** Minute-of-day pref edited with the system time picker. */
    private void time(int id, String key, int def, String title) {
        TextView chip = findViewById(id);
        Runnable show = () -> {
            int m = p.getInt(key, def);
            Calendar c = Calendar.getInstance();
            c.set(Calendar.HOUR_OF_DAY, m / 60);
            c.set(Calendar.MINUTE, m % 60);
            chip.setText(android.text.format.DateFormat.getTimeFormat(this).format(c.getTime()));
            chip.setContentDescription(title + ": " + chip.getText());
        };
        show.run();
        chip.setOnClickListener(v -> {
            int m = p.getInt(key, def);
            new TimePickerDialog(this, (tp, h, min) -> {
                p.edit().putInt(key, h * 60 + min).apply();
                Reminders.rescheduleAll(this);
                show.run();
            }, m / 60, m % 60, android.text.format.DateFormat.is24HourFormat(this)).show();
        });
    }

    /** Text dialog; OK passes the trimmed text (may be empty). The neutral button, if given, passes "". */
    private void textDialog(String title, String initial, String neutral, int maxLen, java.util.function.Consumer<String> ok) {
        EditText e = new EditText(this);
        e.setSingleLine(true);
        if (maxLen > 0) e.setFilters(new InputFilter[] {new InputFilter.LengthFilter(maxLen)});
        e.setInputType(InputType.TYPE_CLASS_TEXT);
        e.setText(initial);
        e.setSelection(initial.length());
        e.setContentDescription(title);
        AlertDialog.Builder bld = new AlertDialog.Builder(this).setTitle(title).setView(e)
                .setPositiveButton("OK", (d, w) -> ok.accept(e.getText().toString().trim()))
                .setNegativeButton("Cancel", null);
        if (neutral != null) bld.setNeutralButton(neutral, (d, w) -> ok.accept(""));
        bld.show();
    }

    private void bindModel() {
        TextView chip = findViewById(R.id.model_chip);
        chip.setText(Rating.model(this));
        chip.setContentDescription("Model: " + chip.getText());
    }

    // ---- key ----

    private String key() { return p.getString("gemini_key", "").trim(); }

    private void bindKey() {
        boolean has = !key().isEmpty();
        TextView ks = findViewById(R.id.key_status);
        ks.setText(has ? DOTS + " saved" : "No key yet");
        ks.setContentDescription(has ? "Gemini key saved" : "No Gemini key yet");
        findViewById(R.id.key_result).setVisibility(View.GONE);
    }

    private void pasteKey() {
        ClipboardManager cm = getSystemService(ClipboardManager.class);
        ClipData clip = cm.getPrimaryClip();
        CharSequence cs = clip == null || clip.getItemCount() == 0 ? null : clip.getItemAt(0).getText(); // plain text only: coerceToText may read a URI on the UI thread
        String k = cs == null ? "" : cs.toString().trim();
        if (k.isEmpty()) { toast("Copy your key first"); return; }
        p.edit().putString("gemini_key", k).apply();
        cm.clearPrimaryClip();
        bindKey();
        toast(k.startsWith("AIza") ? "Key saved" : "This doesn't look like a Gemini key \u2014 tap Test key to check");
    }

    private void testKey() {
        String k = key();
        if (k.isEmpty()) { toast("No key yet"); return; }
        String model = Rating.model(this);
        View btn = findViewById(R.id.test_key);
        TextView res = findViewById(R.id.key_result);
        btn.setEnabled(false);
        res.setVisibility(View.VISIBLE);
        res.setTextColor(Look.color(this, R.attr.qlMuted));
        res.setText("Testing\u2026");
        new Thread(() -> {
            Gemini.Result r = Gemini.rateDetailed(k, model, "Test", "", null, System.currentTimeMillis());
            boolean ok = r.rating != null;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                btn.setEnabled(true);
                res.setText(ok ? "\u2713 Key works" : "\u2717 " + r.error);
                res.setTextColor(Look.color(this, ok ? R.attr.qlInk : R.attr.qlLateText));
            });
        }).start();
    }

    // ---- backup / restore ----

    private void pick(Intent i, int req) {
        try { startActivityForResult(i, req); } catch (android.content.ActivityNotFoundException e) {
            toast("No file app found on this phone");
        }
    }

    private void toast(String s) { Toast.makeText(getApplicationContext(), s, Toast.LENGTH_SHORT).show(); }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        Context app = getApplicationContext();
        if (req == REQ_BACKUP) new Thread(() -> {
            String msg = "Backup saved";
            try {
                Db db = Db.get(app);
                Map<String, Object> settings = new HashMap<>(Rating.prefs(app).getAll());
                settings.remove("gemini_key");
                String json = BackupCodec.encode(db.allSections(), db.allTasksForBackup(), settings, System.currentTimeMillis());
                // "w": CREATE_DOCUMENT hands back a fresh, empty file
                try (OutputStream o = app.getContentResolver().openOutputStream(uri, "w")) {
                    if (o == null) throw new IOException();
                    o.write(json.getBytes(StandardCharsets.UTF_8));
                }
            } catch (Exception e) {
                msg = "Couldn't save the backup";
            }
            String m = msg;
            runOnUiThread(() -> toast(m));
        }).start();
        else if (req == REQ_RESTORE) new Thread(() -> {
            BackupCodec.Backup backup = null;
            String err;
            try (InputStream in = app.getContentResolver().openInputStream(uri)) {
                if (in == null) throw new IOException();
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                for (int n; (n = in.read(buf)) > 0; ) {
                    out.write(buf, 0, n);
                    if (out.size() > MAX_BACKUP_BYTES) throw new IllegalArgumentException("This file is too big to be a TaskMaster backup.");
                }
                backup = BackupCodec.decode(out.toString("UTF-8"));
                err = null;
            } catch (IllegalArgumentException e) {
                err = e.getMessage();
            } catch (Exception e) {
                err = "Couldn't read that file.";
            }
            BackupCodec.Backup b = backup;
            String msg = err;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (b == null) {
                    new AlertDialog.Builder(this).setTitle("Can't restore").setMessage(msg).setPositiveButton("OK", null).show();
                    return;
                }
                new AlertDialog.Builder(this)
                        .setMessage("Replace everything on this phone with this backup? This can't be undone.")
                        .setPositiveButton("Replace", (d, w) -> restore(b))
                        .setNegativeButton("Cancel", null).show();
            });
        }).start();
    }

    private void restore(BackupCodec.Backup b) {
        Context app = getApplicationContext();
        new Thread(() -> {
            Db db = Db.get(app);
            boolean ok = true;
            for (Task t : db.allTasksForBackup()) Reminders.cancel(app, t.id);
            try {
                db.replaceAll(b.sections, b.tasks); // one transaction: a failure leaves the old data untouched
                SharedPreferences.Editor e = Rating.prefs(app).edit();
                for (Map.Entry<String, Object> s : b.settings.entrySet()) {
                    String k = s.getKey();
                    Object v = s.getValue();
                    if (!BackupCodec.acceptSetting(k, v)) continue; // whitelist: wrong types would crash every reader
                    if (v instanceof Boolean) e.putBoolean(k, (Boolean) v);
                    else if (v instanceof Integer) e.putInt(k, (Integer) v);
                    else if (v instanceof String) e.putString(k, (String) v);
                }
                e.commit();
                App.clearUnlocked();
            } catch (RuntimeException ex) {
                ok = false;
            }
            // on failure this puts back the alarms cancelled above; never let it kill the process
            try { Reminders.rescheduleAll(app); } catch (RuntimeException ignored) { }
            boolean done = ok;
            runOnUiThread(() -> {
                toast(done ? "Restored" : "Couldn't restore. Nothing was changed.");
                if (done && !isFinishing() && !isDestroyed()) recreate();
            });
        }).start();
    }
}
