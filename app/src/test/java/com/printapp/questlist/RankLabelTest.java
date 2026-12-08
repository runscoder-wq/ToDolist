package com.printapp.questlist;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

public class RankLabelTest {
    @Test public void label() {
        assertEquals("YOUR RANK", MainActivity.rankLabel(""));
        assertEquals("YOUR RANK", MainActivity.rankLabel("   "));
        assertEquals("YOUR RANK", MainActivity.rankLabel(null));
        assertEquals("NEEL'S RANK", MainActivity.rankLabel(" Neel "));
        assertEquals("JAMES' RANK", MainActivity.rankLabel("James"));
    }
}
