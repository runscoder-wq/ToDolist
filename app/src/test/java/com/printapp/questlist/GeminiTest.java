package com.printapp.questlist;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertNull;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

public class GeminiTest {
    private static String wrap(String text) throws Exception {
        JSONObject part = new JSONObject().put("text", text);
        JSONObject content = new JSONObject().put("parts", new JSONArray().put(part));
        return new JSONObject().put("candidates", new JSONArray().put(new JSONObject().put("content", content))).toString();
    }

    @Test public void bothDigits() throws Exception { assertArrayEquals(new int[]{3, 2}, Gemini.parseRating(wrap("3 2"))); }
    @Test public void chatter() throws Exception { assertArrayEquals(new int[]{4, 3}, Gemini.parseRating(wrap("Difficulty: 4, priority: 3"))); }
    @Test public void difficultyOnlyDefaultsMidPriority() throws Exception { assertArrayEquals(new int[]{4, 2}, Gemini.parseRating(wrap("4"))); }
    @Test public void badPriorityDigitDefaultsMid() throws Exception { assertArrayEquals(new int[]{5, 2}, Gemini.parseRating(wrap("5 9"))); }
    @Test public void outOfRangeDifficultyFails() throws Exception { assertNull(Gemini.parseRating(wrap("7 2"))); }
    @Test public void emptyFails() throws Exception { assertNull(Gemini.parseRating(wrap(""))); }
    @Test public void notJsonFails() { assertNull(Gemini.parseRating("<html>quota</html>")); }
    @Test public void noCandidatesFails() { assertNull(Gemini.parseRating("{}")); }
}
