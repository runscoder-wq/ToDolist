package com.printapp.questlist;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

public class XpTest {
    @Test public void xpPerDifficulty() { assertEquals(20, Xp.forDifficulty(1)); assertEquals(100, Xp.forDifficulty(5)); }
    @Test public void zeroXpIsLevel1() { Xp.Level l = Xp.levelOf(0); assertEquals(1, l.level); assertEquals(0, l.into); assertEquals(100, l.needed); }
    @Test public void exactBoundaryLevelsUp() { Xp.Level l = Xp.levelOf(100); assertEquals(2, l.level); assertEquals(0, l.into); assertEquals(200, l.needed); }
    @Test public void midLevel3() { Xp.Level l = Xp.levelOf(350); assertEquals(3, l.level); assertEquals(50, l.into); assertEquals(300, l.needed); }
    @Test public void justBelowBoundary() { Xp.Level a = Xp.levelOf(99); assertEquals(1, a.level); assertEquals(99, a.into); assertEquals(100, a.needed);
      Xp.Level b = Xp.levelOf(299); assertEquals(2, b.level); assertEquals(199, b.into); assertEquals(200, b.needed); }
}
