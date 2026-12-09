package com.printapp.questlist;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;

public class BackupCodecTest {
    private static Section sec(long id, String name, int pos, String h, String s) {
        Section x = new Section();
        x.id = id; x.name = name; x.position = pos; x.pwHash = h; x.pwSalt = s;
        return x;
    }

    private static Task task(long id, long sid, String title, String notes, Long due, Long done, int pri, boolean deleted) {
        Task t = new Task();
        t.id = id; t.sectionId = sid; t.title = title; t.notes = notes;
        t.difficulty = 4; t.xp = 40; t.priority = pri; t.dueAt = due; t.doneAt = done;
        t.xpAwarded = done != null; t.deleted = deleted; t.unrated = id == 3; t.createdAt = 1000 + id;
        return t;
    }

    private static void expectRejected(String json, String msg) {
        try { BackupCodec.decode(json); fail("should throw"); }
        catch (IllegalArgumentException e) { assertEquals(msg, e.getMessage()); }
    }

    @Test public void roundTrip() {
        List<Section> ss = new ArrayList<>();
        ss.add(sec(1, "Home", 0, null, null));
        ss.add(sec(2, "Secret", 1, "hash", "salt"));
        List<Task> ts = new ArrayList<>();
        ts.add(task(1, 1, "a", "n", 5000L, null, 3, false));
        ts.add(task(2, 2, "b", null, null, 9000L, 1, true));
        ts.add(task(3, 1, "c", "", null, null, 2, false));
        BackupCodec.Backup b = BackupCodec.decode(BackupCodec.encode(ss, ts, new HashMap<String, Object>(), 77L));
        assertEquals(2, b.sections.size());
        for (int i = 0; i < 2; i++) {
            Section x = ss.get(i), y = b.sections.get(i);
            assertEquals(x.id, y.id); assertEquals(x.name, y.name); assertEquals(x.position, y.position);
            assertEquals(x.pwHash, y.pwHash); assertEquals(x.pwSalt, y.pwSalt);
        }
        assertNull(b.sections.get(0).pwHash);
        assertTrue(b.sections.get(1).isLocked());
        assertEquals(3, b.tasks.size());
        for (int i = 0; i < 3; i++) {
            Task x = ts.get(i), y = b.tasks.get(i);
            assertEquals(x.id, y.id); assertEquals(x.sectionId, y.sectionId); assertEquals(x.title, y.title);
            assertEquals(x.notes, y.notes); assertEquals(x.difficulty, y.difficulty); assertEquals(x.xp, y.xp);
            assertEquals(x.priority, y.priority); assertEquals(x.dueAt, y.dueAt); assertEquals(x.doneAt, y.doneAt);
            assertEquals(x.xpAwarded, y.xpAwarded); assertEquals(x.deleted, y.deleted);
            assertEquals(x.unrated, y.unrated); assertEquals(x.createdAt, y.createdAt);
        }
    }

    @Test public void keyNeverExported() {
        Map<String, Object> m = new HashMap<>();
        m.put("gemini_key", "AIzaSECRET");
        m.put("gemini_key_backup", "AIzaSECRET2");
        m.put("theme", "dark");
        String out = BackupCodec.encode(new ArrayList<Section>(), new ArrayList<Task>(), m, 1L);
        assertFalse(out.contains("AIzaSECRET"));
        assertFalse(out.contains("gemini_key"));
        assertEquals("dark", BackupCodec.decode(out).settings.get("theme"));
    }

    @Test public void notOurFileRejected() {
        String msg = "This isn't a TaskMaster backup.";
        expectRejected("{\"app\":\"Other\"}", msg);
        expectRejected("not json", msg);
    }

    @Test public void newerFormatRejected() {
        expectRejected("{\"app\":\"TaskMaster\",\"format\":2}", "This backup is from a newer TaskMaster. Update the app first.");
    }

    @Test public void settingsTypesSurvive() {
        Map<String, Object> m = new HashMap<>();
        m.put("on", true); m.put("n", 7); m.put("s", "x"); m.put("skipped", 1.5);
        Map<String, Object> r = BackupCodec.decode(BackupCodec.encode(new ArrayList<Section>(), new ArrayList<Task>(), m, 1L)).settings;
        assertEquals(Boolean.TRUE, r.get("on"));
        assertEquals(Integer.valueOf(7), r.get("n"));
        assertEquals("x", r.get("s"));
        assertFalse(r.containsKey("skipped"));
    }

    @Test public void settingsWhitelist() {
        assertFalse(BackupCodec.acceptSetting("rem_early_min", "60"));
        assertFalse(BackupCodec.acceptSetting("theme", 1));
        assertFalse(BackupCodec.acceptSetting("snooze_min", true));
        assertFalse(BackupCodec.acceptSetting("snooze_min", 0));
        assertFalse(BackupCodec.acceptSetting("rem_overdue_min", 99999));
        assertFalse(BackupCodec.acceptSetting("last_rank", 5));
        assertFalse(BackupCodec.acceptSetting("gemini_key", "AIzaX"));
        assertFalse(BackupCodec.acceptSetting("unknown", true));
        assertFalse(BackupCodec.acceptSetting("gemini_model", "  "));
        assertFalse(BackupCodec.acceptSetting("user_name", "01234567890123456789012345678901234567890"));
        assertTrue(BackupCodec.acceptSetting("rem_day", false));
        assertTrue(BackupCodec.acceptSetting("rem_early_min", 30));
        assertTrue(BackupCodec.acceptSetting("rem_overdue_min", 1439));
        assertTrue(BackupCodec.acceptSetting("theme", "auto"));
        assertTrue(BackupCodec.acceptSetting("user_name", "Neel"));
        assertFalse(BackupCodec.acceptSetting("gemini_model", "gemini 2.5"));
        assertFalse(BackupCodec.acceptSetting("gemini_model", "../x"));
        assertFalse(BackupCodec.acceptSetting("gemini_model", new String(new char[101]).replace('\0', 'a')));
        assertTrue(BackupCodec.acceptSetting("gemini_model", "gemini-2.5-flash"));
        assertTrue(BackupCodec.acceptSetting("sort_12", "due"));
        assertFalse(BackupCodec.acceptSetting("sort_12", "bogus"));
        assertFalse(BackupCodec.acceptSetting("sort_x", "due"));
    }
}
