package com.printapp.questlist;

import static org.junit.Assert.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

public class TaskOrderTest {
    static final long now = 1_000_000_000L;
    static final long H = 3_600_000L;

    static Task t(long id, int priority, Long dueAt, long createdAt, int xp) {
        Task k = new Task();
        k.id = id; k.priority = priority; k.dueAt = dueAt; k.createdAt = createdAt; k.xp = xp;
        return k;
    }

    static List<Task> list(Task... ts) { return new ArrayList<>(Arrays.asList(ts)); }

    @Test public void lateFirstInEveryMode() { for (String m : TaskOrder.MODES) {
        List<Task> r = TaskOrder.arrange(list(t(1,3,now+H,5,20), t(2,1,now-H,1,20)), m, now); assertEquals(2, r.get(0).id); } }
    @Test public void lateOldestDueFirst() { List<Task> r = TaskOrder.arrange(list(t(1,1,now-H,0,0), t(2,1,now-5*H,0,0)), "priority", now); assertEquals(2, r.get(0).id); }
    @Test public void priorityModeHighFirstThenSoonestDue() { List<Task> r = TaskOrder.arrange(list(t(1,2,now+H,0,0), t(2,3,null,0,0), t(3,3,now+2*H,0,0)), "priority", now);
        assertEquals(3, r.get(0).id); assertEquals(2, r.get(1).id); assertEquals(1, r.get(2).id); }
    @Test public void dueModeLateFirstNoDueLast() { List<Task> r = TaskOrder.arrange(list(t(1,1,null,0,0), t(2,1,now+2*H,0,0), t(3,1,now-H,0,0), t(4,3,now+H,0,0)), "due", now);
        assertEquals(3, r.get(0).id); assertEquals(4, r.get(1).id); assertEquals(2, r.get(2).id); assertEquals(1, r.get(3).id); }
    @Test public void newestAndOldest() { List<Task> in = list(t(1,1,null,10,0), t(2,1,null,30,0));
        assertEquals(2, TaskOrder.arrange(in, "newest", now).get(0).id); assertEquals(1, TaskOrder.arrange(in, "oldest", now).get(0).id); }
    @Test public void mostXp() { assertEquals(2, TaskOrder.arrange(list(t(1,1,null,0,20), t(2,1,null,0,80)), "xp", now).get(0).id); }
    @Test public void inputNotMutated() { List<Task> in = list(t(1,1,null,0,0), t(2,3,null,0,0)); TaskOrder.arrange(in, "priority", now); assertEquals(1, in.get(0).id); }
    @Test public void lateLabels() { assertEquals("1 h late", TaskOrder.lateLabel(now - H/2, now)); assertEquals("5 h late", TaskOrder.lateLabel(now - 5*H, now));
        assertEquals("1 day late", TaskOrder.lateLabel(now - 26*H, now)); assertEquals("2 days late", TaskOrder.lateLabel(now - 49*H, now)); }
}
