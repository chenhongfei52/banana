package com.logagent.util;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.Map;

/**
 * JSON工具类，提供JSON序列化和反序列化功能
 */
public class JsonUtil {
    private static final Logger logger = LoggerFactory.getLogger(JsonUtil.class);
    private static final ObjectMapper mapper = new ObjectMapper();

    private JsonUtil() {
    }

    public static String toJson(Object obj) {
        if (obj == null) {
            return null;
        }
        try {
            return mapper.writeValueAsString(obj);
        } catch (JsonProcessingException e) {
            logger.error("Failed to serialize object to JSON", e);
            return null;
        }
    }

    public static String toJsonPretty(Object obj) {
        if (obj == null) {
            return null;
        }
        try {
            return mapper.writerWithDefaultPrettyPrinter().writeValueAsString(obj);
        } catch (JsonProcessingException e) {
            logger.error("Failed to serialize object to pretty JSON", e);
            return null;
        }
    }

    public static <T> T fromJson(String json, Class<T> clazz) {
        if (json == null || json.isEmpty()) {
            return null;
        }
        try {
            return mapper.readValue(json, clazz);
        } catch (IOException e) {
            logger.error("Failed to deserialize JSON to object", e);
            return null;
        }
    }

    public static JsonNode parse(String json) {
        if (json == null || json.isEmpty()) {
            return null;
        }
        try {
            return mapper.readTree(json);
        } catch (IOException e) {
            logger.error("Failed to parse JSON", e);
            return null;
        }
    }

    public static ObjectNode createObjectNode() {
        return mapper.createObjectNode();
    }

    public static Map<String, Object> toMap(String json) {
        JsonNode node = parse(json);
        if (node == null || !node.isObject()) {
            return null;
        }
        return mapper.convertValue(node, Map.class);
    }

    public static Map<String, Object> objectToMap(Object obj) {
        if (obj == null) {
            return null;
        }
        return mapper.convertValue(obj, Map.class);
    }

    public static boolean isValidJson(String json) {
        if (json == null || json.isEmpty()) {
            return false;
        }
        try {
            mapper.readTree(json);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * Formats log event fields as a JSON string.
     * Used by KafkaSink to produce structured JSON records.
     */
    public static String toJson(String filePath, long lineNumber, long timestamp,
                                String message,
                                String jsonFieldFilePath, String jsonFieldLineNumber,
                                String jsonFieldTimestamp, String jsonFieldMessage) {
        try {
            ObjectNode node = mapper.createObjectNode();
            node.put(jsonFieldFilePath, filePath != null ? filePath : "");
            node.put(jsonFieldLineNumber, lineNumber);
            node.put(jsonFieldTimestamp, timestamp);
            node.put(jsonFieldMessage, message != null ? message : "");
            return mapper.writeValueAsString(node);
        } catch (JsonProcessingException e) {
            logger.error("Failed to serialize log event to JSON", e);
            return "{}";
        }
    }
}
