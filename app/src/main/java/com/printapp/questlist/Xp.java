package com.printapp.questlist;

public final class Xp {
    private Xp() {}

    public static final int PER_LEVEL = 150;
    // First level of each rank; Rookie starts at 1.
    private static final int[] RANK_START = {1, 21, 41, 71, 101};
    private static final String[] RANK = {"Rookie", "Tasker", "Achiever", "Task Master", "Legend"};

    public static final class Level {
        public final int level, into, needed;
        Level(int level, int into, int needed) { this.level = level; this.into = into; this.needed = needed; }
    }

    public static int forDifficulty(int d) { return 20 * d; }

    public static Level levelOf(int totalXp) {
        int xp = Math.max(0, totalXp);
        return new Level(1 + xp / PER_LEVEL, xp % PER_LEVEL, PER_LEVEL);
    }

    private static int rankIndex(int level) {
        int i = 0;
        while (i + 1 < RANK_START.length && level >= RANK_START[i + 1]) i++;
        return i;
    }

    public static String rankOf(int level) { return RANK[rankIndex(level)]; }

    /** First level of the next rank, or -1 at the top rank. */
    public static int nextRankLevel(int level) {
        int i = rankIndex(level);
        return i + 1 < RANK_START.length ? RANK_START[i + 1] : -1;
    }
}
