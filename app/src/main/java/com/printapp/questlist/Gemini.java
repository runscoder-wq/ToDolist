package com.printapp.questlist;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

import org.json.JSONArray;
import org.json.JSONObject;

public class Gemini {
    public static final String DEFAULT_MODEL = "gemini-2.5-flash";

    /** Returns {difficulty 1-5, priority 1-3} from the first digits in the reply, or null on any problem. */
    public static int[] parseRating(String responseJson) {
        try {
            String text = new JSONObject(responseJson).getJSONArray("candidates").getJSONObject(0)
                    .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text");
            int i = 0;
            while (i < text.length() && !Character.isDigit(text.charAt(i))) i++;
            if (i == text.length()) return null;
            int d = text.charAt(i) - '0';
            if (d < 1 || d > 5) return null;
            int p = 2;
            for (i++; i < text.length(); i++) {
                if (Character.isDigit(text.charAt(i))) {
                    int q = text.charAt(i) - '0';
                    if (q >= 1 && q <= 3) p = q;
                    break;
                }
            }
            return new int[]{d, p};
        } catch (Exception e) {
            return null;
        }
    }

    /** Blocking network call: run off the main thread. Returns {difficulty, priority}, or null on any failure. */
    public static int[] rate(String key, String model, String title, String notes, Long dueAt, long now) {
        if (key == null || key.trim().isEmpty()) return null;
        HttpURLConnection conn = null;
        try {
            String due;
            if (dueAt == null) due = "no due date";
            else if (dueAt < now) due = "overdue";
            else {
                long h = (dueAt - now) / 3600000L;
                due = h < 48 ? "in " + h + " hours" : "in " + (h / 24) + " days";
            }
            String prompt = "Rate this to-do task. First digit: difficulty 1 (trivial, minutes) to 5 (major, days of effort). "
                    + "Second digit: priority 1 (low) to 3 (high), considering how soon it is due. "
                    + "Reply with two digits separated by a space, nothing else.\n"
                    + "Task: " + title + "\nNotes: " + notes + "\nDue: " + due;
            JSONObject part = new JSONObject().put("text", prompt);
            JSONObject content = new JSONObject().put("parts", new JSONArray().put(part));
            JSONObject gen = new JSONObject().put("thinkingConfig", new JSONObject().put("thinkingBudget", 0)); // no thinking: fits the 8 s timeout
            byte[] body = new JSONObject().put("contents", new JSONArray().put(content))
                    .put("generationConfig", gen).toString().getBytes("UTF-8");

            conn = (HttpURLConnection) new URL(
                    "https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent").openConnection();
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(8000);
            conn.setRequestMethod("POST");
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setRequestProperty("x-goog-api-key", key.trim());
            conn.setDoOutput(true);
            try (OutputStream os = conn.getOutputStream()) { os.write(body); }
            if (conn.getResponseCode() != 200) return null;

            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            try (java.io.InputStream in = conn.getInputStream()) {
                for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
            }
            return parseRating(out.toString("UTF-8"));
        } catch (Exception e) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }
}
