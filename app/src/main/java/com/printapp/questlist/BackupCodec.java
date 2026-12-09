package com.printapp.questlist;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Backup file <-> objects. Pure Java (org.json only) so it is JVM-tested. Never writes the API key. */
public final class BackupCodec {
    public static final int FORMAT = 1;
    private static final String NOT_OURS = "This isn't a TaskMaster backup.";
    private static final String TOO_NEW = "This backup is from a newer TaskMaster. Update the app first.";

    public static final class Backup {
        public final List<Section> sections = new ArrayList<>();
        public final List<Task> tasks = new ArrayList<>();
        public final Map<String, Object> settings = new HashMap<>();
    }

    private BackupCodec() {}

    private static Object orNull(Object v) { return v == null ? JSONObject.NULL : v; }

    public static String encode(List<Section> sections, List<Task> tasks, Map<String, ?> settings, long exportedAt) {
        try {
            JSONArray sa = new JSONArray();
            for (Section s : sections) {
                sa.put(new JSONObject().put("id", s.id).put("name", orNull(s.name)).put("position", s.position)
                        .put("pwHash", orNull(s.pwHash)).put("pwSalt", orNull(s.pwSalt)));
            }
            JSONArray ta = new JSONArray();
            for (Task t : tasks) {
                ta.put(new JSONObject().put("id", t.id).put("sectionId", t.sectionId).put("title", orNull(t.title))
                        .put("notes", orNull(t.notes)).put("difficulty", t.difficulty).put("xp", t.xp)
                        .put("priority", t.priority).put("dueAt", orNull(t.dueAt)).put("doneAt", orNull(t.doneAt))
                        .put("xpAwarded", t.xpAwarded).put("deleted", t.deleted).put("unrated", t.unrated)
                        .put("createdAt", t.createdAt));
            }
            JSONObject st = new JSONObject();
            for (Map.Entry<String, ?> e : settings.entrySet()) {
                Object v = e.getValue();
                boolean okType = v instanceof Boolean || v instanceof Integer || v instanceof String;
                if (okType && !e.getKey().startsWith("gemini_key")) st.put(e.getKey(), v);
            }
            return new JSONObject().put("app", "TaskMaster").put("format", FORMAT).put("exportedAt", exportedAt)
                    .put("sections", sa).put("tasks", ta).put("settings", st).toString();
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    private static final java.util.Set<String> BOOLS = new java.util.HashSet<>(java.util.Arrays.asList(
            "rem_day", "rem_early", "rem_due", "rem_overdue", "ai_private_locked", "asked_notif"));

    /** The model name goes into the request URL, so only a plain id is allowed. */
    public static boolean validModel(String s) { return s.length() <= 100 && s.matches("[A-Za-z0-9._-]+"); }

    /** Restore whitelist: only known keys with the type the app reads and a value it can use, so a bad file can't crash a reader. */
    public static boolean acceptSetting(String k, Object v) {
        if (k == null || k.startsWith("gemini_key")) return false;
        if (BOOLS.contains(k)) return v instanceof Boolean;
        if (v instanceof Integer) {
            int i = (Integer) v;
            switch (k) {
                case "rem_early_min": return i == 15 || i == 30 || i == 60 || i == 120;
                case "snooze_min": return i == 5 || i == 10 || i == 15;
                case "ring_sec": return i == 60 || i == 120 || i == 300;
                case "rem_overdue_min": case "due_default_min": return i >= 0 && i <= 1439;
                case "last_rank": return i >= 0 && i <= 4;
                default: return false;
            }
        }
        if (!(v instanceof String)) return false;
        String s = (String) v;
        switch (k) {
            case "theme": return s.equals("light") || s.equals("dark") || s.equals("auto");
            case "user_name": return s.equals(s.trim()) && s.length() <= 40;
            case "gemini_model": return validModel(s);
            default: return k.matches("sort_[0-9]+") && java.util.Arrays.asList(TaskOrder.MODES).contains(s);
        }
    }

    private static String str(JSONObject o, String k) throws JSONException { return o.isNull(k) ? null : o.getString(k); }
    private static Long lng(JSONObject o, String k) throws JSONException { return o.isNull(k) ? null : o.getLong(k); }

    public static Backup decode(String json) {
        try {
            JSONObject root = new JSONObject(json);
            if (!"TaskMaster".equals(root.optString("app"))) throw new IllegalArgumentException(NOT_OURS);
            if (root.optInt("format", 1) > FORMAT) throw new IllegalArgumentException(TOO_NEW);
            Backup b = new Backup();
            JSONArray sa = root.optJSONArray("sections");
            for (int i = 0; sa != null && i < sa.length(); i++) {
                JSONObject o = sa.getJSONObject(i);
                Section s = new Section();
                s.id = o.getLong("id"); s.name = str(o, "name"); s.position = o.getInt("position");
                s.pwHash = str(o, "pwHash"); s.pwSalt = str(o, "pwSalt");
                b.sections.add(s);
            }
            JSONArray ta = root.optJSONArray("tasks");
            for (int i = 0; ta != null && i < ta.length(); i++) {
                JSONObject o = ta.getJSONObject(i);
                Task t = new Task();
                t.id = o.getLong("id"); t.sectionId = o.getLong("sectionId"); t.title = str(o, "title");
                t.notes = str(o, "notes"); t.difficulty = o.getInt("difficulty"); t.xp = o.getInt("xp");
                t.priority = o.optInt("priority", 2); t.dueAt = lng(o, "dueAt"); t.doneAt = lng(o, "doneAt");
                t.xpAwarded = o.optBoolean("xpAwarded"); t.deleted = o.optBoolean("deleted");
                t.unrated = o.optBoolean("unrated"); t.createdAt = o.getLong("createdAt");
                b.tasks.add(t);
            }
            JSONObject st = root.optJSONObject("settings");
            if (st != null) {
                for (Iterator<String> it = st.keys(); it.hasNext(); ) {
                    String k = it.next();
                    Object v = st.get(k);
                    if (k.startsWith("gemini_key")) continue; // a hand-edited file must not set the key either
                    if (v instanceof Boolean || v instanceof Integer || v instanceof String) b.settings.put(k, v);
                }
            }
            return b;
        } catch (JSONException e) {
            throw new IllegalArgumentException(NOT_OURS);
        }
    }
}
