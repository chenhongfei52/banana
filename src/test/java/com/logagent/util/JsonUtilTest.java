package com.logagent.util;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class JsonUtilTest {

    @Test
    void testToJson() {
        String json = JsonUtil.toJson(
            "/var/log/app.log", 123L, 1713000000000L, "test message",
            "filePath", "lineNumber", "timestamp", "message"
        );

        assertNotNull(json);
        assertTrue(json.contains("\"filePath\":\"/var/log/app.log\""));
        assertTrue(json.contains("\"lineNumber\":123"));
        assertTrue(json.contains("\"timestamp\":1713000000000"));
        assertTrue(json.contains("\"message\":\"test message\""));
    }

    @Test
    void testToJsonWithNullFilePath() {
        String json = JsonUtil.toJson(
            null, 1L, System.currentTimeMillis(), "msg",
            "fp", "ln", "ts", "msg"
        );
        assertNotNull(json);
        assertTrue(json.contains("\"fp\":\"\""));
    }

    @Test
    void testToJsonWithNullMessage() {
        String json = JsonUtil.toJson(
            "/path", 1L, System.currentTimeMillis(), null,
            "fp", "ln", "ts", "msg"
        );
        assertNotNull(json);
        assertTrue(json.contains("\"msg\":\"\""));
    }

    @Test
    void testIsValidJson() {
        assertTrue(JsonUtil.isValidJson("{\"key\":\"value\"}"));
        assertTrue(JsonUtil.isValidJson("{}"));
        assertFalse(JsonUtil.isValidJson("not json"));
        assertFalse(JsonUtil.isValidJson(null));
        assertFalse(JsonUtil.isValidJson(""));
    }

    @Test
    void testPrettyPrint() {
        String raw = "{\"key\":\"value\"}";
        String pretty = JsonUtil.toJsonPretty(new java.util.HashMap<String, String>() {{ put("key", "value"); }});
        assertNotNull(pretty);
        assertTrue(pretty.contains("\n"));
    }

    @Test
    void testToMap() {
        String json = "{\"message\":\"hello\",\"lineNumber\":42}";
        var map = JsonUtil.toMap(json);
        assertNotNull(map);
        assertEquals("hello", map.get("message"));
        assertEquals(42, ((Number) map.get("lineNumber")).intValue());
    }
}
