package com.printapp.questlist;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

import org.json.JSONArray;
import org.json.JSONObject;

public class Gemini {
    public static final String DEFAULT_MODEL = "gemini-2.5-flash";

    /** Returns 1-5 from the first digit in the reply text, or -1 on any problem. */
    public static int parseDifficulty(String responseJson) {
        try {
            String text = new JSONObject(responseJson).getJSONArray("candidates").getJSONObject(0)
                    .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text");
            for (char c : text.toCharArray()) {
                if (Character.isDigit(c)) {
                    int d = c - '0';
                    return d >= 1 && d <= 5 ? d : -1;
                }
            }
        } catch (Exception e) {
            // fall through
        }
        return -1;
    }

    /** Blocking network call: run off the main thread. Returns 1-5, or -1 on any failure. */
    public static int rate(String key, String model, String title, String notes) {
        if (key == null || key.trim().isEmpty()) return -1;
        HttpURLConnection conn = null;
        try {
            String prompt = "Rate how hard this to-do task is from 1 (trivial, minutes) to 5 (major, days of effort). "
                    + "Reply with one digit only.\nTask: " + title + "\nNotes: " + notes;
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
            if (conn.getResponseCode() != 200) return -1;

            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            try (java.io.InputStream in = conn.getInputStream()) {
                for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
            }
            return parseDifficulty(out.toString("UTF-8"));
        } catch (Exception e) {
            return -1;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }
}
