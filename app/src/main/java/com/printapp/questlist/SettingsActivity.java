package com.printapp.questlist;

import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

public class SettingsActivity extends BaseActivity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_settings);
        EditText key = findViewById(R.id.key), model = findViewById(R.id.model);
        key.setText(Rating.prefs(this).getString("gemini_key", ""));
        model.setText(Rating.model(this));
        findViewById(R.id.save).setOnClickListener(v -> {
            Rating.prefs(this).edit()
                    .putString("gemini_key", key.getText().toString().trim())
                    .putString("gemini_model", model.getText().toString().trim()).apply();
            Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show();
            finish();
        });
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
        v.setText(label + ": " + (ok ? "OK" : "Fix"));
        v.setTextColor(Look.color(this, ok ? R.attr.qlInk : R.attr.qlLateText));
        v.setTypeface(null, ok ? Typeface.NORMAL : Typeface.BOLD);
        v.setOnClickListener(ok ? null : x -> {
            try { startActivity(fix); } catch (android.content.ActivityNotFoundException e) {
                Toast.makeText(this, "Open system settings to fix this", Toast.LENGTH_SHORT).show();
            }
        });
        v.setClickable(!ok);
    }
}
