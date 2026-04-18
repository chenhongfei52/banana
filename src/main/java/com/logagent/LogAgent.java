package com.logagent;

import com.logagent.channel.Channel;
import com.logagent.config.AgentConfig;
import com.logagent.config.ComponentFactory;
import com.logagent.config.ConfigLoader;
import com.logagent.sink.Sink;
import com.logagent.source.Source;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Log Agent 主启动类
 *
 * 使用方式:
 *   java -jar log-agent.jar config.properties
 *   java -jar log-agent.jar  # 使用默认配置
 */
public class LogAgent {
    private static final Logger logger = LoggerFactory.getLogger(LogAgent.class);

    private static final String DEFAULT_CONFIG = "agent.properties";

    private final AgentConfig config;
    private Source source;
    private Channel channel;
    private Sink sink;
    private volatile boolean running = false;

    public LogAgent(AgentConfig config) {
        this.config = config;
    }

    public void start() {
        if (running) {
            logger.warn("Agent is already running");
            return;
        }

        try {
            // 创建组件
            source = ComponentFactory.createSource(config.getSource());
            channel = ComponentFactory.createChannel(config.getChannel());
            sink = ComponentFactory.createSink(config.getSink());

            // 连接组件
            source.setChannel(channel);
            sink.setChannel(channel);

            // 启动顺序: Channel -> Sink -> Source
            channel.start();
            sink.start();
            source.start();

            running = true;
            logger.info("LogAgent [{}] started successfully", config.getAgentName());

            // 注册关闭钩子
            Runtime.getRuntime().addShutdownHook(new Thread(this::stop, "shutdown-hook"));

        } catch (Exception e) {
            logger.error("Failed to start LogAgent: {}", e.getMessage(), e);
            stop();
            throw new RuntimeException("Failed to start LogAgent", e);
        }
    }

    public void stop() {
        if (!running) {
            return;
        }

        running = false;
        logger.info("Stopping LogAgent [{}]...", config.getAgentName());

        // 停止顺序: Source -> Sink -> Channel
        if (source != null) {
            source.stop();
        }
        if (sink != null) {
            sink.stop();
        }
        if (channel != null) {
            channel.stop();
        }

        logger.info("LogAgent [{}] stopped", config.getAgentName());
    }

    public boolean isRunning() {
        return running;
    }

    public static void main(String[] args) {
        try {
            AgentConfig config = loadConfig(args);
            LogAgent agent = new LogAgent(config);
            agent.start();

            // 主线程等待
            while (agent.isRunning()) {
                Thread.sleep(1000);
            }
        } catch (Exception e) {
            logger.error("LogAgent terminated with error: {}", e.getMessage(), e);
            System.exit(1);
        }
    }

    private static AgentConfig loadConfig(String[] args) throws Exception {
        String configFile;
        if (args.length > 0) {
            configFile = args[0];
            logger.info("Loading configuration from: {}", configFile);
            return ConfigLoader.loadFromFile(configFile);
        } else {
            // Try classpath default: config.yaml first, then agent.properties
            try {
                return ConfigLoader.loadFromClasspath("config.yaml");
            } catch (Exception e1) {
                try {
                    return ConfigLoader.loadFromClasspath("agent.properties");
                } catch (Exception e2) {
                    logger.info("No configuration file found, using defaults");
                    return createDefaultConfig();
                }
            }
        }
    }

    private static AgentConfig createDefaultConfig() {
        AgentConfig config = new AgentConfig();
        config.setAgentName("default-agent");

        // 默认Source配置
        AgentConfig.SourceConfig sourceConfig = new AgentConfig.SourceConfig();
        sourceConfig.setType("exec");
        sourceConfig.setName("default-source");
        sourceConfig.getProperties().put("command", "echo 'Hello from Log Agent'");
        config.setSource(sourceConfig);

        // 默认Channel配置
        AgentConfig.ChannelConfig channelConfig = new AgentConfig.ChannelConfig();
        channelConfig.setType("memory");
        channelConfig.setName("default-channel");
        channelConfig.setCapacity(10000);
        config.setChannel(channelConfig);

        // 默认Sink配置
        AgentConfig.SinkConfig sinkConfig = new AgentConfig.SinkConfig();
        sinkConfig.setType("logger");
        sinkConfig.setName("default-sink");
        config.setSink(sinkConfig);

        return config;
    }
}
