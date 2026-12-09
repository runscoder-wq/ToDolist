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

    @Test public void skipsThoughtPartsAndJoinsText() throws Exception {
        JSONArray parts = new JSONArray()
                .put(new JSONObject().put("text", "thinking about 9 things").put("thought", true))
                .put(new JSONObject().put("text", "4")).put(new JSONObject().put("text", " 3"));
        String json = new JSONObject().put("candidates", new JSONArray().put(new JSONObject()
                .put("content", new JSONObject().put("parts", parts)))).toString();
        assertArrayEquals(new int[]{4, 3}, Gemini.parseRating(json));
    }

    @Test public void retiredOrBlankModelUsesDefault() {
        org.junit.Assert.assertEquals(Gemini.DEFAULT_MODEL, Gemini.effectiveModel("gemini-2.5-flash"));
        org.junit.Assert.assertEquals(Gemini.DEFAULT_MODEL, Gemini.effectiveModel(" "));
        org.junit.Assert.assertEquals(Gemini.DEFAULT_MODEL, Gemini.effectiveModel(null));
        org.junit.Assert.assertEquals("gemini-3.5-flash-lite", Gemini.effectiveModel("gemini-3.5-flash-lite"));
    }

    @Test public void errorMessagesArePlainAndNeverShowTheKey() {
        String bad = "{\"error\":{\"code\":400,\"message\":\"API key not valid. Please pass a valid API key. AIzaSyFAKE123\",\"status\":\"INVALID_ARGUMENT\"}}";
        String m = Gemini.errorMessage(400, bad);
        org.junit.Assert.assertTrue(m.contains("isn't valid"));
        org.junit.Assert.assertFalse(m.contains("AIza"));
        org.junit.Assert.assertTrue(Gemini.errorMessage(404, "{\"error\":{\"status\":\"NOT_FOUND\"}}").contains("model"));
        org.junit.Assert.assertTrue(Gemini.errorMessage(429, "").contains("limit"));
        String other = Gemini.errorMessage(400, "{\"error\":{\"message\":\"Bad field AIzaSyLEAK\"}}");
        org.junit.Assert.assertTrue(other.startsWith("Google said (400)"));
        org.junit.Assert.assertFalse(other.contains("AIza"));
    }
}
