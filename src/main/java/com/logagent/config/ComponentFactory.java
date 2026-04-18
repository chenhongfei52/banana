package com.logagent.config;

import com.logagent.channel.Channel;
import com.logagent.channel.MemoryChannel;
import com.logagent.sink.KafkaSink;
import com.logagent.sink.LoggerSink;
import com.logagent.sink.Sink;
import com.logagent.source.ExecSource;
import com.logagent.source.FileSource;
import com.logagent.source.SpoolingDirSource;
import com.logagent.source.Source;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 组件工厂 - 根据配置创建组件实例
 */
public class ComponentFactory {
    private static final Logger logger = LoggerFactory.getLogger(ComponentFactory.class);

    public static Source createSource(AgentConfig.SourceConfig config) {
        String type = config.getType();
        String name = config.getName();

        Source source;
        switch (type.toLowerCase()) {
            case "exec":
                String command = config.getProperty("command");
                if (command == null || command.isEmpty()) {
                    throw new IllegalArgumentException("ExecSource requires 'command' property");
                }
                source = new ExecSource(name, command);
                break;

            case "spooling":
            case "spooldir":
                String directory = config.getProperty("directory");
                if (directory == null || directory.isEmpty()) {
                    throw new IllegalArgumentException("SpoolingDirSource requires 'directory' property");
                }
                String pattern = config.getProperty("pattern", ".*");
                long pollInterval = Long.parseLong(config.getProperty("pollInterval", "1000"));
                source = new SpoolingDirSource(name, directory, pattern, pollInterval);
                break;

            case "file":
            case "tail":
            case "filesource":
                String path = config.getProperty("path");
                if (path == null || path.isEmpty()) {
                    throw new IllegalArgumentException("FileSource requires 'path' property (glob pattern)");
                }
                String dbPath = config.getProperty("dbPath", "log-agent.db");
                source = new FileSource(name, path, dbPath);
                break;

            default:
                throw new IllegalArgumentException("Unknown source type: " + type);
        }

        logger.info("Created Source: type={}, name={}", type, name);
        return source;
    }

    public static Channel createChannel(AgentConfig.ChannelConfig config) {
        String type = config.getType();
        String name = config.getName();
        int capacity = config.getCapacity();

        Channel channel;
        switch (type.toLowerCase()) {
            case "memory":
                channel = new MemoryChannel(name, capacity);
                break;

            default:
                throw new IllegalArgumentException("Unknown channel type: " + type);
        }

        logger.info("Created Channel: type={}, name={}, capacity={}", type, name, capacity);
        return channel;
    }

    public static Sink createSink(AgentConfig.SinkConfig config) {
        String type = config.getType();
        String name = config.getName();

        Sink sink;
        switch (type.toLowerCase()) {
            case "logger":
                sink = new LoggerSink(name);
                break;

            case "kafka":
                String bootstrapServers = config.getProperty("bootstrapServers", "localhost:9092");
                String topic = config.getProperty("topic");
                if (topic == null || topic.isEmpty()) {
                    throw new IllegalArgumentException("KafkaSink requires 'topic' property");
                }
                int batchSize = Integer.parseInt(config.getProperty("batchSize", "100"));
                long lingerMs = Long.parseLong(config.getProperty("lingerMs", "5"));
                String acks = config.getProperty("acks", "1");
                int rateLimit = Integer.parseInt(config.getProperty("rateLimit", "10000"));
                sink = new KafkaSink(name, bootstrapServers, topic, batchSize, lingerMs, acks, rateLimit);
                break;

            default:
                throw new IllegalArgumentException("Unknown sink type: " + type);
        }

        logger.info("Created Sink: type={}, name={}", type, name);
        return sink;
    }
}
