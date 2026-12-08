package com.printapp.questlist;

public class Section {
    public long id;
    public String name;
    public int position;
    public String pwHash, pwSalt;

    public boolean isLocked() { return pwHash != null; }
}
