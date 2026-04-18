package com.logagent.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.yaml.snakeyaml.Yaml;

import java.io.*;
import java.util.*;

/**
 * 配置加载器 - 支持 YAML 和 Properties 两种格式
 */
public class ConfigLoader {
    private static final Logger logger = LoggerFactory.getLogger(ConfigLoader.class);

    /**
     * 从文件加载配置，根据文件扩展名自动选择格式
     */
    public static AgentConfig loadFromFile(String filePath) throws IOException {
        File file = new File(filePath);
        String ext = getFileExtension(filePath);

        if (ext.equalsIgnoreCase("yaml") || ext.equalsIgnoreCase("yml")) {
            return loadYaml(new FileInputStream(file));
        } else {
            return loadProperties(new FileInputStream(file));
        }
    }

    /**
     * 从 classpath 加载配置
     */
    public static AgentConfig loadFromClasspath(String resourceName) throws IOException {
        InputStream is = ConfigLoader.class.getClassLoader().getResourceAsStream(resourceName);
        if (is == null) {
            throw new IOException("Configuration file not found: " + resourceName);
        }
        String ext = getFileExtension(resourceName);
        if (ext.equalsIgnoreCase("yaml") || ext.equalsIgnoreCase("yml")) {
            return loadYaml(is);
        } else {
            return loadProperties(is);
        }
    }

    /**
     * 从 YAML InputStream 加载配置
     */
    @SuppressWarnings("unchecked")
    private static AgentConfig loadYaml(InputStream is) {
        Yaml yaml = new Yaml();
        Map<String, Object> data = yaml.load(is);

        AgentConfig config = new AgentConfig();

        // Agent name
        config.setAgentName(getString(data, "agent.name", "log-agent"));

        // Source config
        Map<String, Object> sourceMap = getMap(data, "source");
        if (sourceMap != null) {
            AgentConfig.SourceConfig sourceConfig = new AgentConfig.SourceConfig();
            sourceConfig.setType(getString(sourceMap, "type", "file"));
            sourceConfig.setName(getString(sourceMap, "name", "file-source"));
            sourceConfig.setProperties(extractProperties(sourceMap, ""));
            config.setSource(sourceConfig);
        }

        // Channel config
        Map<String, Object> channelMap = getMap(data, "channel");
        if (channelMap != null) {
            AgentConfig.ChannelConfig channelConfig = new AgentConfig.ChannelConfig();
            channelConfig.setType(getString(channelMap, "type", "memory"));
            channelConfig.setName(getString(channelMap, "name", "memory-channel"));
            channelConfig.setCapacity(getInt(channelMap, "capacity", 10000));
            config.setChannel(channelConfig);
        }

        // Sink config
        Map<String, Object> sinkMap = getMap(data, "sink");
        if (sinkMap != null) {
            Map<String, Object> kafkaMap = getMap(sinkMap, "kafka");
            if (kafkaMap != null) {
                AgentConfig.SinkConfig sinkConfig = new AgentConfig.SinkConfig();
                sinkConfig.setType("kafka");
                sinkConfig.setName(getString(sinkMap, "name", "kafka-sink"));
                Map<String, String> props = new HashMap<>();
                props.put("bootstrapServers", getString(kafkaMap, "bootstrapServers", "localhost:9092"));
                props.put("topic", getString(kafkaMap, "topic", "log-agent-topic"));
                props.put("batchSize", String.valueOf(getInt(kafkaMap, "batchSize", 100)));
                props.put("lingerMs", String.valueOf(getLong(kafkaMap, "lingerMs", 5)));
                props.put("acks", getString(kafkaMap, "acks", "1"));
                props.put("maxRequestSize", String.valueOf(getInt(kafkaMap, "maxRequestSize", 1048576)));
                props.put("rateLimit", String.valueOf(getInt(kafkaMap, "rateLimit", 10000)));
                props.put("jsonFieldFilePath", getString(kafkaMap, "jsonFieldFilePath", "filePath"));
                props.put("jsonFieldLineNumber", getString(kafkaMap, "jsonFieldLineNumber", "lineNumber"));
                props.put("jsonFieldTimestamp", getString(kafkaMap, "jsonFieldTimestamp", "timestamp"));
                props.put("jsonFieldMessage", getString(kafkaMap, "jsonFieldMessage", "message"));
                sinkConfig.setProperties(props);
                config.setSink(sinkConfig);
            } else {
                AgentConfig.SinkConfig sinkConfig = new AgentConfig.SinkConfig();
                sinkConfig.setType(getString(sinkMap, "type", "logger"));
                sinkConfig.setName(getString(sinkMap, "name", "logger-sink"));
                config.setSink(sinkConfig);
            }
        }

        // Tracker config (also store in source properties for FileSource)
        Map<String, Object> trackerMap = getMap(data, "tracker");
        if (trackerMap != null) {
            if (config.getSource() != null) {
                config.getSource().getProperties().put("dbPath", getString(trackerMap, "dbPath", "./log-agent.db"));
                config.getSource().getProperties().put("updateInterval", String.valueOf(getInt(trackerMap, "updateInterval", 10)));
            }
        }

        logger.info("Configuration loaded from YAML: agent={}, source={}, channel={}, sink={}",
                config.getAgentName(),
                config.getSource() != null ? config.getSource().getType() : "null",
                config.getChannel() != null ? config.getChannel().getType() : "null",
                config.getSink() != null ? config.getSink().getType() : "null");

        return config;
    }

    private static AgentConfig loadProperties(InputStream is) throws IOException {
        Properties props = new Properties();
        props.load(is);
        return parseProperties(props);
    }

    private static AgentConfig parseProperties(Properties props) {
        AgentConfig config = new AgentConfig();
        config.setAgentName(props.getProperty("agent.name", "log-agent"));

        AgentConfig.SourceConfig sourceConfig = new AgentConfig.SourceConfig();
        sourceConfig.setType(props.getProperty("source.type", "exec"));
        sourceConfig.setName(props.getProperty("source.name", "source-1"));
        sourceConfig.setProperties(extractProperties(props, "source."));
        config.setSource(sourceConfig);

        AgentConfig.ChannelConfig channelConfig = new AgentConfig.ChannelConfig();
        channelConfig.setType(props.getProperty("channel.type", "memory"));
        channelConfig.setName(props.getProperty("channel.name", "channel-1"));
        channelConfig.setCapacity(Integer.parseInt(props.getProperty("channel.capacity", "10000")));
        config.setChannel(channelConfig);

        AgentConfig.SinkConfig sinkConfig = new AgentConfig.SinkConfig();
        sinkConfig.setType(props.getProperty("sink.type", "logger"));
        sinkConfig.setName(props.getProperty("sink.name", "sink-1"));
        sinkConfig.setProperties(extractProperties(props, "sink."));
        config.setSink(sinkConfig);

        logger.info("Configuration loaded from properties: agent={}, source={}, channel={}, sink={}",
                config.getAgentName(),
                config.getSource().getType(),
                config.getChannel().getType(),
                config.getSink().getType());

        return config;
    }

    private static Map<String, String> extractProperties(Properties props, String prefix) {
        Map<String, String> result = new HashMap<>();
        String fullPrefix = prefix.endsWith(".") ? prefix : prefix + ".";

        for (String key : props.stringPropertyNames()) {
            if (key.startsWith(fullPrefix) && !key.equals(fullPrefix + "type") && !key.equals(fullPrefix + "name") && !key.equals(fullPrefix + "capacity")) {
                String subKey = key.substring(fullPrefix.length());
                result.put(subKey, props.getProperty(key));
            }
        }
        return result;
    }

    private static Map<String, String> extractProperties(Map<String, Object> map, String prefix) {
        Map<String, String> result = new HashMap<>();
        // Structural keys to exclude
        Set<String> exclude = Set.of("type", "name", "capacity");

        if (prefix == null || prefix.isEmpty()) {
            // Direct keys (nested YAML structure like source.path)
            for (String key : map.keySet()) {
                if (!exclude.contains(key)) {
                    Object val = map.get(key);
                    result.put(key, val != null ? String.valueOf(val) : "");
                }
            }
        } else {
            // Keys with dot-prefix (like "source.command")
            String fullPrefix = prefix.endsWith(".") ? prefix : prefix + ".";
            for (String key : map.keySet()) {
                if (key.startsWith(fullPrefix) && !exclude.contains(key.replaceFirst(fullPrefix, ""))) {
                    String subKey = key.substring(fullPrefix.length());
                    Object val = map.get(key);
                    result.put(subKey, val != null ? String.valueOf(val) : "");
                }
            }
        }
        return result;
    }

    private static String getFileExtension(String filePath) {
        int lastDot = filePath.lastIndexOf('.');
        return lastDot > 0 ? filePath.substring(lastDot + 1) : "";
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> getMap(Map<String, Object> data, String key) {
        Object val = data.get(key);
        if (val instanceof Map) {
            return (Map<String, Object>) val;
        }
        return null;
    }

    private static String getString(Map<String, Object> data, String key, String defaultValue) {
        if (key.contains(".")) {
            // Handle nested path like "agent.name"
            String[] parts = key.split("\\.", 2);
            Object sub = data.get(parts[0]);
            if (sub instanceof Map) {
                return getString((Map<String, Object>) sub, parts[1], defaultValue);
            }
            return defaultValue;
        }
        Object val = data.get(key);
        return val != null ? String.valueOf(val) : defaultValue;
    }

    @SuppressWarnings("unchecked")
    private static int getInt(Map<String, Object> data, String key, int defaultValue) {
        if (key.contains(".")) {
            String[] parts = key.split("\\.", 2);
            Object sub = data.get(parts[0]);
            if (sub instanceof Map) {
                return getInt((Map<String, Object>) sub, parts[1], defaultValue);
            }
            return defaultValue;
        }
        Object val = data.get(key);
        if (val instanceof Number) {
            return ((Number) val).intValue();
        }
        if (val != null) {
            try {
                return Integer.parseInt(String.valueOf(val));
            } catch (NumberFormatException e) {
                return defaultValue;
            }
        }
        return defaultValue;
    }

    @SuppressWarnings("unchecked")
    private static long getLong(Map<String, Object> data, String key, long defaultValue) {
        if (key.contains(".")) {
            String[] parts = key.split("\\.", 2);
            Object sub = data.get(parts[0]);
            if (sub instanceof Map) {
                return getLong((Map<String, Object>) sub, parts[1], defaultValue);
            }
            return defaultValue;
        }
        Object val = data.get(key);
        if (val instanceof Number) {
            return ((Number) val).longValue();
        }
        if (val != null) {
            try {
                return Long.parseLong(String.valueOf(val));
            } catch (NumberFormatException e) {
                return defaultValue;
            }
        }
        return defaultValue;
    }
}
