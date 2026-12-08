package com.printapp.questlist;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

final class Reminders {
    private static final long H = 3_600_000L;

    private Reminders() {}

    /** Slots 0 (24h before), 1 (1h before), 2 (at due) whose trigger is after now. */
    static List<long[]> slots(long dueAt, long now) {
        List<long[]> out = new ArrayList<>();
        long[] at = {dueAt - 24 * H, dueAt - H, dueAt};
        for (int i = 0; i < 3; i++) if (at[i] > now) out.add(new long[] {i, at[i]});
        return out;
    }

    static int requestCode(long taskId, int slot) { return (int) (taskId * 10 + slot); }

    static long nextOverdue(long now, ZoneId zone) {
        ZonedDateTime t = ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(now), zone)
                .toLocalDate().atTime(9, 0).atZone(zone);
        if (t.toInstant().toEpochMilli() <= now) t = t.toLocalDate().plusDays(1).atTime(9, 0).atZone(zone);
        return t.toInstant().toEpochMilli();
    }

    static String displayTitle(String title, boolean locked) {
        return locked ? "A task in a locked section is due" : title;
    }
}
