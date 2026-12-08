package com.printapp.questlist;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

public class XpTest {
    @Test public void xpPerDifficulty() { assertEquals(20, Xp.forDifficulty(1)); assertEquals(100, Xp.forDifficulty(5)); }
    @Test public void zeroIsLevel1() { Xp.Level l = Xp.levelOf(0); assertEquals(1, l.level); assertEquals(0, l.into); assertEquals(150, l.needed); }
    @Test public void justBelowBoundary() { Xp.Level l = Xp.levelOf(149); assertEquals(1, l.level); assertEquals(149, l.into); }
    @Test public void exactBoundary() { Xp.Level l = Xp.levelOf(150); assertEquals(2, l.level); assertEquals(0, l.into); assertEquals(150, l.needed); }
    @Test public void level21At3000() { assertEquals(21, Xp.levelOf(3000).level); }
    @Test public void rankBoundaries() {
        assertEquals("Rookie", Xp.rankOf(1)); assertEquals("Rookie", Xp.rankOf(20)); assertEquals("Tasker", Xp.rankOf(21));
        assertEquals("Tasker", Xp.rankOf(40)); assertEquals("Achiever", Xp.rankOf(41)); assertEquals("Achiever", Xp.rankOf(70));
        assertEquals("Task Master", Xp.rankOf(71)); assertEquals("Task Master", Xp.rankOf(100)); assertEquals("Legend", Xp.rankOf(101)); }
    @Test public void nextRank() { assertEquals(21, Xp.nextRankLevel(1)); assertEquals(41, Xp.nextRankLevel(21)); assertEquals(71, Xp.nextRankLevel(70));
        assertEquals(101, Xp.nextRankLevel(71)); assertEquals(-1, Xp.nextRankLevel(101)); }
    @Test public void rankIndexOrder() { assertEquals(0, Xp.rankIndex(1)); assertEquals(0, Xp.rankIndex(20)); assertEquals(1, Xp.rankIndex(21));
        assertEquals(3, Xp.rankIndex(100)); assertEquals(4, Xp.rankIndex(500)); }
}
