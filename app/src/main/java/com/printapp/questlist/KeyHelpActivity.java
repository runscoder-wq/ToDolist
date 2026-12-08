package com.printapp.questlist;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

/** Stub: Task 5 fills in the free-key guide. */
public class KeyHelpActivity extends BaseActivity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_key_help);
        ((TextView) findViewById(R.id.bar_title)).setText("Get a free key");
        findViewById(R.id.bar_settings).setVisibility(View.GONE);
        findViewById(R.id.bar_add).setVisibility(View.GONE);
        View back = findViewById(R.id.bar_back);
        back.setVisibility(View.VISIBLE);
        back.setOnClickListener(v -> finish());
    }
}
