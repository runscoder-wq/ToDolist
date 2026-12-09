package com.printapp.questlist;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class LookTest {
    @Test public void resolve() { assertTrue(Look.resolveDark("dark", false)); assertFalse(Look.resolveDark("light", true));
        assertTrue(Look.resolveDark("auto", true)); assertFalse(Look.resolveDark("auto", false)); assertFalse(Look.resolveDark(null, true)); }
    @Test public void migratesOldDarkFlag() { assertEquals("dark", Look.migrate(null, true)); assertEquals("light", Look.migrate(null, false)); assertEquals("auto", Look.migrate("auto", true)); }
}
