package com.printapp.questlist;

import static org.junit.Assert.*;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import org.junit.Test;

public class ReminderTest {
    static final long H = 3_600_000L;
    @Test public void farFutureGetsAllThree() { assertEquals(3, Reminders.slots(48*H, 0, Reminders.Config.DEFAULT).size()); }
    @Test public void dueIn30MinSchedulesOnlyDueAlarm() { List<long[]> s = Reminders.slots(H/2, 0, Reminders.Config.DEFAULT); assertEquals(1, s.size()); assertEquals(2, s.get(0)[0]); assertEquals(H/2, s.get(0)[1]); }
    @Test public void pastDueSchedulesNothing() { assertTrue(Reminders.slots(0, 5, Reminders.Config.DEFAULT).isEmpty()); }
    @Test public void requestCodesUniquePerSlot() { assertNotEquals(Reminders.requestCode(1,3), Reminders.requestCode(2,0)); assertEquals(23, Reminders.requestCode(2,3)); }
    @Test public void nextOverdueIsNext9am() { ZoneId z = ZoneId.of("Asia/Kolkata");
      long at10 = ZonedDateTime.of(2026,12,12,10,0,0,0,z).toInstant().toEpochMilli();
      assertEquals(ZonedDateTime.of(2026,12,13,9,0,0,0,z).toInstant().toEpochMilli(), Reminders.nextOverdue(at10, z, 540)); }
    @Test public void lockedHidesTitle() { assertEquals("A task in a locked section is due", Reminders.displayTitle("Secret", true)); assertEquals("Secret", Reminders.displayTitle("Secret", false)); }
    @Test public void nextOverdueBefore9amIsSameDay() { ZoneId z = ZoneId.of("Asia/Kolkata");
      long at8 = ZonedDateTime.of(2026,12,12,8,0,0,0,z).toInstant().toEpochMilli();
      assertEquals(ZonedDateTime.of(2026,12,12,9,0,0,0,z).toInstant().toEpochMilli(), Reminders.nextOverdue(at8, z, 540)); }
    @Test public void nextOverdueAt9amIsNextDay() { ZoneId z = ZoneId.of("Asia/Kolkata");
      long at9 = ZonedDateTime.of(2026,12,12,9,0,0,0,z).toInstant().toEpochMilli();
      assertEquals(ZonedDateTime.of(2026,12,13,9,0,0,0,z).toInstant().toEpochMilli(), Reminders.nextOverdue(at9, z, 540)); }
    @Test public void triggerEqualToNowExcluded() { long due = 48*H; List<long[]> s = Reminders.slots(due, due - H, Reminders.Config.DEFAULT); assertEquals(1, s.size()); assertEquals(2, s.get(0)[0]); }
    @Test public void dayOffSkipsSlot0() { Reminders.Config c = new Reminders.Config(false,true,true,true,60,540,10,120);
        for (long[] s : Reminders.slots(48*H, 0, c)) assertNotEquals(0, s[0]); assertEquals(2, Reminders.slots(48*H, 0, c).size()); }
    @Test public void earlyOffSkipsSlot1() { Reminders.Config c = new Reminders.Config(true,false,true,true,60,540,10,120);
        for (long[] s : Reminders.slots(48*H, 0, c)) assertNotEquals(1, s[0]); }
    @Test public void dueOffSkipsSlot2() { Reminders.Config c = new Reminders.Config(true,true,false,true,60,540,10,120);
        for (long[] s : Reminders.slots(48*H, 0, c)) assertNotEquals(2, s[0]); }
    @Test public void lead15Min() { Reminders.Config c = new Reminders.Config(true,true,true,true,15,540,10,120);
        List<long[]> s = Reminders.slots(20*60_000L, 0, c); assertEquals(2, s.size()); assertEquals(1, s.get(0)[0]); assertEquals(5*60_000L, s.get(0)[1]); }
    @Test public void leadLongerThanRemainingSkipsEarly() { Reminders.Config c = new Reminders.Config(true,true,true,true,120,540,10,120);
        List<long[]> s = Reminders.slots(90*60_000L, 0, c); assertEquals(1, s.size()); assertEquals(2, s.get(0)[0]); }
    @Test public void customOverdueTime() { ZoneId z = ZoneId.of("Asia/Kolkata");
        long at10 = ZonedDateTime.of(2026,12,12,10,0,0,0,z).toInstant().toEpochMilli();
        assertEquals(ZonedDateTime.of(2026,12,12,20,30,0,0,z).toInstant().toEpochMilli(), Reminders.nextOverdue(at10, z, 20*60+30)); }
    @Test public void overdueArmedEvenWhenDueAlarmOff() { ZoneId z = ZoneId.of("Asia/Kolkata");
        Reminders.Config c = new Reminders.Config(true,true,false,true,60,540,10,120);
        long now = ZonedDateTime.of(2026,12,12,10,0,0,0,z).toInstant().toEpochMilli();
        long due = now + 2*H; // 12:00, so the first 9:00 after it is tomorrow
        assertEquals(ZonedDateTime.of(2026,12,13,9,0,0,0,z).toInstant().toEpochMilli(), Reminders.overdueAt(due, now, z, c));
        assertEquals(Reminders.nextOverdue(due, z, 540), Reminders.overdueAt(due, due, z, c)); // slot 2 re-arm lands on the same time
        assertEquals(-1, Reminders.overdueAt(due, now, z, new Reminders.Config(true,true,false,false,60,540,10,120))); }
}
