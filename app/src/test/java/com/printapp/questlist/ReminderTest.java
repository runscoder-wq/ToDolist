package com.printapp.questlist;

import static org.junit.Assert.*;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import org.junit.Test;

public class ReminderTest {
    static final long H = 3_600_000L;
    @Test public void farFutureGetsAllThree() { assertEquals(3, Reminders.slots(48*H, 0).size()); }
    @Test public void dueIn30MinSchedulesOnlyDueAlarm() { List<long[]> s = Reminders.slots(H/2, 0); assertEquals(1, s.size()); assertEquals(2, s.get(0)[0]); assertEquals(H/2, s.get(0)[1]); }
    @Test public void pastDueSchedulesNothing() { assertTrue(Reminders.slots(0, 5).isEmpty()); }
    @Test public void requestCodesUniquePerSlot() { assertNotEquals(Reminders.requestCode(1,3), Reminders.requestCode(2,0)); assertEquals(23, Reminders.requestCode(2,3)); }
    @Test public void nextOverdueIsNext9am() { ZoneId z = ZoneId.of("Asia/Kolkata");
      long at10 = ZonedDateTime.of(2026,12,12,10,0,0,0,z).toInstant().toEpochMilli();
      assertEquals(ZonedDateTime.of(2026,12,13,9,0,0,0,z).toInstant().toEpochMilli(), Reminders.nextOverdue(at10, z)); }
    @Test public void lockedHidesTitle() { assertEquals("A task in a locked section is due", Reminders.displayTitle("Secret", true)); assertEquals("Secret", Reminders.displayTitle("Secret", false)); }
}
