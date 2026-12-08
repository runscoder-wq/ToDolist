package com.printapp.questlist;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class TaskOrder {
    public static final String[] MODES = {"priority", "due", "newest", "oldest", "xp"};
    public static final String[] LABELS = {"Priority (high first)", "Due date (soonest)", "Newest first", "Oldest first", "Most XP"};
    private static final long HOUR = 3_600_000L;

    private TaskOrder() {}

    public static boolean isLate(Task t, long now) {
        return t.doneAt == null && t.dueAt != null && t.dueAt < now;
    }

    public static List<Task> arrange(List<Task> open, String mode, long now) {
        List<Task> late = new ArrayList<>();
        List<Task> rest = new ArrayList<>();
        for (Task t : open) (isLate(t, now) ? late : rest).add(t);
        late.sort(Comparator.comparingLong((Task t) -> t.dueAt).thenComparingLong(t -> t.id));
        rest.sort(comparator(mode));
        late.addAll(rest);
        return late;
    }

    private static Comparator<Task> comparator(String mode) {
        Comparator<Task> byDue = Comparator.comparingLong(t -> t.dueAt == null ? Long.MAX_VALUE : t.dueAt);
        Comparator<Task> byId = Comparator.comparingLong(t -> t.id);
        Comparator<Task> byPriority = (a, b) -> Integer.compare(b.priority, a.priority);
        if ("due".equals(mode)) return byDue.thenComparing(byPriority).thenComparing(byId);
        if ("newest".equals(mode)) return ((Comparator<Task>) (a, b) -> Long.compare(b.createdAt, a.createdAt)).thenComparing(byId);
        if ("oldest".equals(mode)) return Comparator.<Task>comparingLong(t -> t.createdAt).thenComparing(byId);
        if ("xp".equals(mode)) return ((Comparator<Task>) (a, b) -> Integer.compare(b.xp, a.xp)).thenComparing(byDue).thenComparing(byId);
        return byPriority.thenComparing(byDue).thenComparing(byId); // priority; unknown modes too
    }

    public static String lateLabel(long dueAt, long now) {
        long h = Math.max(1, (now - dueAt) / HOUR);
        if (h < 24) return h + " h late";
        long d = h / 24;
        return d + (d == 1 ? " day late" : " days late");
    }
}
