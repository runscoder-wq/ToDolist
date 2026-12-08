package com.printapp.questlist;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

public class Db extends SQLiteOpenHelper {
    private static Db instance;

    public static synchronized Db get(Context c) {
        if (instance == null) instance = new Db(c.getApplicationContext());
        return instance;
    }

    private Db(Context c) { super(c, "questlist.db", null, 2); }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE section(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL,"
                + " position INTEGER NOT NULL, pw_hash TEXT NULL, pw_salt TEXT NULL)");
        db.execSQL("CREATE TABLE task(id INTEGER PRIMARY KEY AUTOINCREMENT, section_id INTEGER NOT NULL,"
                + " title TEXT NOT NULL, notes TEXT NOT NULL DEFAULT '', difficulty INTEGER NOT NULL,"
                + " xp INTEGER NOT NULL, due_at INTEGER NULL, done_at INTEGER NULL,"
                + " xp_awarded INTEGER NOT NULL DEFAULT 0, deleted INTEGER NOT NULL DEFAULT 0,"
                + " unrated INTEGER NOT NULL DEFAULT 0, created_at INTEGER NOT NULL,"
                + " priority INTEGER NOT NULL DEFAULT 2)");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int o, int n) {
        if (o < 2) db.execSQL("ALTER TABLE task ADD COLUMN priority INTEGER NOT NULL DEFAULT 2");
    }

    // ---- sections ----

    private static Section section(Cursor c) {
        Section s = new Section();
        s.id = c.getLong(0);
        s.name = c.getString(1);
        s.position = c.getInt(2);
        s.pwHash = c.getString(3);
        s.pwSalt = c.getString(4);
        return s;
    }

    private static final String SEC_COLS = "id, name, position, pw_hash, pw_salt";

    public List<Section> listSections() {
        List<Section> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT " + SEC_COLS + " FROM section ORDER BY position", null)) {
            while (c.moveToNext()) out.add(section(c));
        }
        return out;
    }

    public Section getSection(long id) {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT " + SEC_COLS + " FROM section WHERE id=?", new String[]{String.valueOf(id)})) {
            return c.moveToFirst() ? section(c) : null;
        }
    }

    public long addSection(String name) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues v = new ContentValues();
        v.put("name", name);
        try (Cursor c = db.rawQuery("SELECT COALESCE(MAX(position), -1) + 1 FROM section", null)) {
            c.moveToFirst();
            v.put("position", c.getInt(0));
        }
        return db.insert("section", null, v);
    }

    public void renameSection(long id, String name) {
        ContentValues v = new ContentValues();
        v.put("name", name);
        getWritableDatabase().update("section", v, "id=?", new String[]{String.valueOf(id)});
    }

    public void setSectionLock(long id, String hashOrNull, String saltOrNull) {
        ContentValues v = new ContentValues();
        v.put("pw_hash", hashOrNull);
        v.put("pw_salt", saltOrNull);
        getWritableDatabase().update("section", v, "id=?", new String[]{String.valueOf(id)});
    }

    public void moveSection(long id, int delta) {
        List<Section> all = listSections();
        int i = -1;
        for (int k = 0; k < all.size(); k++) if (all.get(k).id == id) i = k;
        int j = i + delta;
        if (i < 0 || j < 0 || j >= all.size() || delta == 0) return;
        Section a = all.get(i), b = all.get(j);
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            setPosition(db, a.id, b.position);
            setPosition(db, b.id, a.position);
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    private static void setPosition(SQLiteDatabase db, long id, int pos) {
        ContentValues v = new ContentValues();
        v.put("position", pos);
        db.update("section", v, "id=?", new String[]{String.valueOf(id)});
    }

    public void deleteSection(long id) {
        SQLiteDatabase db = getWritableDatabase();
        String[] arg = {String.valueOf(id)};
        db.beginTransaction();
        try {
            // done tasks stay as hidden, wiped rows so their XP is kept
            db.execSQL("UPDATE task SET deleted=1, title='', notes='' WHERE section_id=? AND done_at IS NOT NULL", arg);
            db.delete("task", "section_id=? AND done_at IS NULL", arg);
            db.delete("section", "id=?", arg);
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    public int openTaskCount(long sectionId) {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM task WHERE section_id=? AND done_at IS NULL AND deleted=0",
                new String[]{String.valueOf(sectionId)})) {
            c.moveToFirst();
            return c.getInt(0);
        }
    }

    public int lateTaskCount(long sectionId, long now) {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM task WHERE section_id=? AND done_at IS NULL AND deleted=0 AND due_at < ?",
                new String[]{String.valueOf(sectionId), String.valueOf(now)})) {
            c.moveToFirst();
            return c.getInt(0);
        }
    }

    // ---- tasks ----

    private static final String TASK_COLS = "id, section_id, title, notes, difficulty, xp, due_at,"
            + " done_at, xp_awarded, deleted, unrated, created_at, priority";

    private static Task task(Cursor c) {
        Task t = new Task();
        t.id = c.getLong(0);
        t.sectionId = c.getLong(1);
        t.title = c.getString(2);
        t.notes = c.getString(3);
        t.difficulty = c.getInt(4);
        t.xp = c.getInt(5);
        t.dueAt = c.isNull(6) ? null : c.getLong(6);
        t.doneAt = c.isNull(7) ? null : c.getLong(7);
        t.xpAwarded = c.getInt(8) != 0;
        t.deleted = c.getInt(9) != 0;
        t.unrated = c.getInt(10) != 0;
        t.createdAt = c.getLong(11);
        t.priority = c.getInt(12);
        return t;
    }

    private List<Task> queryTasks(String where, String[] args, String order) {
        List<Task> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT " + TASK_COLS + " FROM task WHERE " + where + " ORDER BY " + order, args)) {
            while (c.moveToNext()) out.add(task(c));
        }
        return out;
    }

    public List<Task> listTasks(long sectionId) {
        return queryTasks("section_id=? AND deleted=0", new String[]{String.valueOf(sectionId)},
                "(done_at IS NOT NULL), "
                + "CASE WHEN done_at IS NULL THEN (due_at IS NULL) END, "
                + "CASE WHEN done_at IS NULL THEN due_at END, "
                + "done_at DESC, id");
    }

    public Task getTask(long id) {
        List<Task> l = queryTasks("id=?", new String[]{String.valueOf(id)}, "id");
        return l.isEmpty() ? null : l.get(0);
    }

    public List<Task> allPendingTasks() {
        return queryTasks("done_at IS NULL AND deleted=0 AND due_at IS NOT NULL", null, "due_at");
    }

    public List<Task> unratedTasks() {
        return queryTasks("unrated=1 AND done_at IS NULL AND deleted=0", null, "id");
    }

    private static ContentValues values(Task t) {
        ContentValues v = new ContentValues();
        v.put("section_id", t.sectionId);
        v.put("title", t.title);
        v.put("notes", t.notes == null ? "" : t.notes);
        v.put("difficulty", t.difficulty);
        v.put("xp", Xp.forDifficulty(t.difficulty));
        v.put("due_at", t.dueAt);
        v.put("unrated", t.unrated ? 1 : 0);
        v.put("priority", t.priority);
        return v;
    }

    public long addTask(Task t) {
        ContentValues v = values(t);
        v.put("created_at", System.currentTimeMillis());
        return getWritableDatabase().insert("task", null, v);
    }

    public void updateTask(Task t) {
        getWritableDatabase().update("task", values(t), "id=?", new String[]{String.valueOf(t.id)});
    }

    public void setDone(long id, boolean done) {
        ContentValues v = new ContentValues();
        if (done) v.put("done_at", System.currentTimeMillis()); else v.putNull("done_at");
        v.put("xp_awarded", done ? 1 : 0);
        getWritableDatabase().update("task", v, "id=?", new String[]{String.valueOf(id)});
    }

    public void deleteTask(long id) {
        SQLiteDatabase db = getWritableDatabase();
        String[] arg = {String.valueOf(id)};
        // done tasks stay as hidden rows so their XP is kept
        db.execSQL("UPDATE task SET deleted=1 WHERE id=? AND done_at IS NOT NULL", arg);
        db.delete("task", "id=? AND done_at IS NULL", arg);
    }

    // ---- backup ----

    public List<Section> allSections() {
        return listSections();
    }

    /** Every row, deleted ones included, so XP survives a restore. */
    public List<Task> allTasksForBackup() {
        return queryTasks("1", null, "id");
    }

    /** Wipes both tables and inserts the given rows with their ids, all or nothing. */
    public void replaceAll(List<Section> sections, List<Task> tasks) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete("task", null, null);
            db.delete("section", null, null);
            for (Section s : sections) {
                ContentValues v = new ContentValues();
                v.put("id", s.id);
                v.put("name", s.name == null ? "" : s.name);
                v.put("position", s.position);
                v.put("pw_hash", s.pwHash);
                v.put("pw_salt", s.pwSalt);
                db.insertOrThrow("section", null, v);
            }
            for (Task t : tasks) {
                ContentValues v = values(t);
                if (t.title == null) v.put("title", "");
                v.put("id", t.id);
                v.put("xp", t.xp);
                v.put("done_at", t.doneAt);
                v.put("xp_awarded", t.xpAwarded ? 1 : 0);
                v.put("deleted", t.deleted ? 1 : 0);
                v.put("created_at", t.createdAt);
                db.insertOrThrow("task", null, v);
            }
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    public int totalXp() {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT COALESCE(SUM(xp), 0) FROM task WHERE xp_awarded=1", null)) {
            c.moveToFirst();
            return c.getInt(0);
        }
    }
}
