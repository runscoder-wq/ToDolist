package com.printapp.questlist;

import android.app.Activity;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.Toast;

public class SettingsActivity extends Activity {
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
}
