package com.printapp.questlist;

public class Task {
    public long id, sectionId, createdAt;
    public String title, notes = "";
    public int difficulty, xp;
    public int priority = 2; // 1 low, 2 mid, 3 high
    public Long dueAt, doneAt; // nullable
    public boolean xpAwarded, deleted, unrated;
}
