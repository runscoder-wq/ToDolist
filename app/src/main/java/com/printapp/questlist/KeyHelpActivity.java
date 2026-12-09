package com.printapp.questlist;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Html;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** Plain-language guide to getting a free Gemini API key. */
public class KeyHelpActivity extends BaseActivity {
    private static final String URL = "https://aistudio.google.com/apikey";
    private static final String[] STEPS = {
        "Tap the yellow button below. It opens Google's key page.",
        "Sign in with your Google account. That's the one you use for Gmail or YouTube.",
        "If it shows rules to agree to, tick the boxes and tap <b>Continue</b>.",
        "Tap the blue button <b>Create API key</b>.",
        "A long secret code shows up. Tap <b>Copy</b>.",
        "Come back to TaskMaster. In Settings, tap <b>Paste new key</b>.",
        "Tap <b>Test key</b>. A " + (char) 0x2713 + " tick means it works!"
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_key_help);
        ((TextView) findViewById(R.id.bar_title)).setText("Get a free key");
        findViewById(R.id.bar_settings).setVisibility(View.GONE);
        findViewById(R.id.bar_add).setVisibility(View.GONE);
        View back = findViewById(R.id.bar_back);
        back.setVisibility(View.VISIBLE);
        back.setContentDescription("Back");
        back.setOnClickListener(v -> finish());

        ((TextView) findViewById(R.id.intro)).setText(
            "A key lets TaskMaster ask Google's AI how hard each task is. It's free and takes about 2 minutes.");
        LinearLayout box = (LinearLayout) findViewById(R.id.steps);
        for (int i = 0; i < STEPS.length; i++) {
            box.addView(stepRow(i + 1, STEPS[i]));
            if (i == 0) box.addView(openButton());
        }
        TextView warn = new TextView(this);
        warn.setText(html("<b>Keep it secret.</b> Your key is like a password. Don't send it to anyone."));
        warn.setTextSize(15);
        warn.setTextColor(attrColor(R.attr.qlInk));
        warn.setBackgroundResource(R.drawable.bg_banner);
        warn.setPadding(dp(14), dp(14), dp(14), dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(8);
        box.addView(warn, lp);
    }

    private View stepRow(int n, String text) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(6), 0, dp(6));
        TextView num = new TextView(this);
        num.setText(String.valueOf(n));
        num.setGravity(Gravity.CENTER);
        num.setTextSize(15);
        num.setTypeface(num.getTypeface(), android.graphics.Typeface.BOLD);
        num.setTextColor(attrColor(R.attr.qlOnYellow));
        num.setBackgroundResource(R.drawable.bg_step_num);
        num.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(num, new LinearLayout.LayoutParams(dp(30), dp(30)));
        TextView t = new TextView(this);
        t.setText(html(text));
        t.setTextSize(15);
        t.setTextColor(attrColor(R.attr.qlInk));
        t.setContentDescription("Step " + n + ". " + html(text).toString());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        lp.leftMargin = dp(12);
        row.addView(t, lp);
        return row;
    }

    private View openButton() {
        Button btn = new Button(this);
        btn.setText("Open Google AI Studio " + (char) 0x203a);
        btn.setContentDescription("Open Google AI Studio in your browser");
        btn.setAllCaps(false);
        btn.setTextSize(16);
        btn.setTextColor(attrColor(R.attr.qlOnYellow));
        btn.setBackgroundResource(R.drawable.bg_button_primary);
        btn.setStateListAnimator(android.animation.AnimatorInflater.loadStateListAnimator(this, R.animator.press_sink));
        btn.setMinHeight(dp(52));
        btn.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(URL)));
            } catch (ActivityNotFoundException e) {
                Toast.makeText(this, URL, Toast.LENGTH_LONG).show();
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(4); lp.bottomMargin = dp(10);
        lp.leftMargin = dp(42); // line up with step text
        btn.setLayoutParams(lp);
        return btn;
    }

    private static CharSequence html(String s) {
        return Html.fromHtml(s, Html.FROM_HTML_MODE_LEGACY);
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private int attrColor(int attr) {
        TypedValue tv = new TypedValue();
        getTheme().resolveAttribute(attr, tv, true);
        return tv.data;
    }
}
