package com.printapp.questlist;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

import org.json.JSONArray;
import org.json.JSONObject;

public class Gemini {
    // Google's "latest Flash" alias: keeps working when a numbered model is retired.
    public static final String DEFAULT_MODEL = "gemini-flash-latest";
    // Model names Google has shut down; a saved one is treated as "use the default".
    private static final String[] RETIRED = {"gemini-2.5-flash", "gemini-2.5-pro", "gemini-2.0-flash", "gemini-1.5-flash"};

    /** The model to call for a saved setting: blank or retired names fall back to the default. */
    public static String effectiveModel(String saved) {
        if (saved == null || saved.trim().isEmpty()) return DEFAULT_MODEL;
        String m = saved.trim();
        for (String r : RETIRED) if (m.equals(r)) return DEFAULT_MODEL;
        return m;
    }

    /** Outcome of one call: rating is null on failure, and then error says why in plain words. */
    public static final class Result {
        public final int[] rating;
        public final String error;
        Result(int[] rating, String error) { this.rating = rating; this.error = error; }
    }

    /** Returns {difficulty 1-5, priority 1-3} from the first digits in the reply, or null on any problem. */
    public static int[] parseRating(String responseJson) {
        try {
            // Newer models can split the answer over several parts and add "thought" parts: use the non-thought text.
            JSONArray parts = new JSONObject(responseJson).getJSONArray("candidates").getJSONObject(0)
                    .getJSONObject("content").getJSONArray("parts");
            StringBuilder sb = new StringBuilder();
            for (int k = 0; k < parts.length(); k++) {
                JSONObject pt = parts.getJSONObject(k);
                if (!pt.optBoolean("thought", false)) sb.append(pt.optString("text", ""));
            }
            String text = sb.toString();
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

    /** A short reason for a failed HTTP reply. Never contains the key (Google's text is scrubbed of AIza... strings). */
    public static String errorMessage(int code, String body) {
        String msg = "";
        String status = "";
        try {
            JSONObject err = new JSONObject(body).getJSONObject("error");
            msg = err.optString("message", "");
            status = err.optString("status", "");
        } catch (Exception ignored) {}
        msg = msg.replaceAll("AIza[0-9A-Za-z_\\-]+", "(key)");
        if (msg.length() > 120) msg = msg.substring(0, 120) + "...";
        if (msg.contains("API key not valid") || msg.contains("API_KEY_INVALID")) return "Google says this key isn't valid. Copy it again from AI Studio.";
        if (code == 404 || status.equals("NOT_FOUND")) return "Google doesn't know that model. Reset the model in Settings.";
        if (code == 429 || status.equals("RESOURCE_EXHAUSTED")) return "Free limit reached for now. Try again later.";
        if (code == 401 || code == 403) return "This key isn't allowed to use Gemini. Check it in AI Studio.";
        return "Google said (" + code + "): " + (msg.isEmpty() ? "no details" : msg);
    }

    /** Blocking network call: run off the main thread. Returns {difficulty, priority}, or null on any failure. */
    public static int[] rate(String key, String model, String title, String notes, Long dueAt, long now) {
        return rateDetailed(key, model, title, notes, dueAt, now).rating;
    }

    /** Like rate, but on failure also says why. Blocking: run off the main thread. */
    public static Result rateDetailed(String key, String model, String title, String notes, Long dueAt, long now) {
        if (key == null || key.trim().isEmpty()) return new Result(null, "No key saved yet.");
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
            // No thinking settings: newer models reject the old thinkingBudget field, and defaults work everywhere.
            byte[] body = new JSONObject().put("contents", new JSONArray().put(content)).toString().getBytes("UTF-8");

            conn = (HttpURLConnection) new URL(
                    "https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent").openConnection();
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(20000); // newer models think by default, which can take longer
            conn.setRequestMethod("POST");
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setRequestProperty("x-goog-api-key", key.trim());
            conn.setDoOutput(true);
            try (OutputStream os = conn.getOutputStream()) { os.write(body); }
            int code = conn.getResponseCode();
            String text = read(code == 200 ? conn.getInputStream() : conn.getErrorStream());
            if (code != 200) return new Result(null, errorMessage(code, text));
            int[] r = parseRating(text);
            return new Result(r, r == null ? "Google answered, but not with a rating. Try again." : null);
        } catch (java.net.SocketTimeoutException e) {
            return new Result(null, "Google took too long to answer. Try again.");
        } catch (Exception e) {
            return new Result(null, "No internet, or Google couldn't be reached.");
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String read(java.io.InputStream in) throws java.io.IOException {
        if (in == null) return "";
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        try (java.io.InputStream s = in) {
            for (int n; (n = s.read(buf)) > 0; ) out.write(buf, 0, n);
        }
        return out.toString("UTF-8");
    }
}
