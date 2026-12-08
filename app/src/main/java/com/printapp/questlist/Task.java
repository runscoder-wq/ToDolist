package com.printapp.questlist;

public class Task {
    public long id, sectionId, createdAt;
    public String title, notes = "";
    public int difficulty, xp;
    public Long dueAt, doneAt; // nullable
    public boolean xpAwarded, deleted, unrated;
}
