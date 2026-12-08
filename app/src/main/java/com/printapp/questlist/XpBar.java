package com.printapp.questlist;

import android.animation.ObjectAnimator;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;

final class XpBar {
    private XpBar() {}

    /** root contains xp_bar.xml. Progress is scaled to 0..1000. */
    static void bind(View root, int totalXp, boolean animate) {
        Xp.Level l = Xp.levelOf(totalXp);
        ((TextView) root.findViewById(R.id.xp_text)).setText(
                "Lv " + l.level + " \u00b7 " + l.into + "/" + l.needed + " XP");
        ProgressBar p = root.findViewById(R.id.xp_progress);
        int target = l.into * 1000 / l.needed;
        if (animate) ObjectAnimator.ofInt(p, "progress", p.getProgress(), target).setDuration(400).start();
        else p.setProgress(target);
    }
}
