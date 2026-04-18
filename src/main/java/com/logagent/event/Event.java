package com.logagent.event;

import java.util.HashMap;
import java.util.Map;

/**
 * 日志事件对象，封装单条日志数据
 */
public class Event {
    private final Map<String, String> headers;
    private final String body;
    private final long timestamp;

    public Event(String body) {
        this.headers = new HashMap<>();
        this.body = body;
        this.timestamp = System.currentTimeMillis();
    }

    public Event(String body, Map<String, String> headers) {
        this.headers = headers != null ? new HashMap<>(headers) : new HashMap<>();
        this.body = body;
        this.timestamp = System.currentTimeMillis();
    }

    public Map<String, String> getHeaders() {
        return headers;
    }

    public void setHeader(String key, String value) {
        headers.put(key, value);
    }

    public String getHeader(String key) {
        return headers.get(key);
    }

    public String getBody() {
        return body;
    }

    public long getTimestamp() {
        return timestamp;
    }

    @Override
    public String toString() {
        return "Event{" +
                "headers=" + headers +
                ", body='" + body + '\'' +
                ", timestamp=" + timestamp +
                '}';
    }
}
