package com.printapp.questlist;

import static org.junit.Assert.assertEquals;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

public class GeminiTest {
    private static String wrap(String text) throws Exception {
        JSONObject part = new JSONObject().put("text", text);
        JSONObject content = new JSONObject().put("parts", new JSONArray().put(part));
        return new JSONObject().put("candidates", new JSONArray().put(new JSONObject().put("content", content))).toString();
    }

    @Test public void plainDigit() throws Exception { assertEquals(3, Gemini.parseDifficulty(wrap("3"))); }
    @Test public void chatterTakesFirstDigit() throws Exception { assertEquals(4, Gemini.parseDifficulty(wrap("Difficulty: 4"))); }
    @Test public void outOfRangeFails() throws Exception { assertEquals(-1, Gemini.parseDifficulty(wrap("7"))); }
    @Test public void emptyTextFails() throws Exception { assertEquals(-1, Gemini.parseDifficulty(wrap(""))); }
    @Test public void notJsonFails() { assertEquals(-1, Gemini.parseDifficulty("<html>quota</html>")); }
    @Test public void noCandidatesFails() { assertEquals(-1, Gemini.parseDifficulty("{}")); }
}
