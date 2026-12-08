package com.printapp.questlist;

public final class Xp {
    private Xp() {}

    public static final class Level {
        public final int level, into, needed;
        Level(int level, int into, int needed) { this.level = level; this.into = into; this.needed = needed; }
    }

    public static int forDifficulty(int d) { return 20 * d; }

    public static Level levelOf(int totalXp) {
        int l = 1, xp = totalXp;
        while (xp >= 100 * l) { xp -= 100 * l; l++; }
        return new Level(l, xp, 100 * l);
    }
}
