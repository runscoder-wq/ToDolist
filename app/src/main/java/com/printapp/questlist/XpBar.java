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
        ((TextView) root.findViewById(R.id.xp_level)).setText("LV " + l.level);
        ((TextView) root.findViewById(R.id.xp_rank)).setText(Xp.rankOf(l.level));
        int next = Xp.nextRankLevel(l.level);
        ((TextView) root.findViewById(R.id.xp_text)).setText(l.into + " / " + l.needed + " XP"
                + (next < 0 ? "" : " \u00b7 next rank at Lv " + next));
        ProgressBar p = root.findViewById(R.id.xp_progress);
        int target = l.into * 1000 / l.needed;
        if (animate) ObjectAnimator.ofInt(p, "progress", p.getProgress(), target).setDuration(400).start();
        else p.setProgress(target);
    }
}
