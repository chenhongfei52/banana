package com.logagent.config;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.io.*;
import java.nio.file.*;

import static org.junit.jupiter.api.Assertions.*;

class ConfigLoaderTest {

    @TempDir
    Path tempDir;

    @Test
    void testLoadYamlConfig() throws Exception {
        String yaml = """
            agent:
              name: "test-agent"
            source:
              type: "file"
              name: "file-source"
              path: "/var/log/*.log"
              dbPath: "./test.db"
            channel:
              type: "memory"
              name: "test-channel"
              capacity: 5000
            sink:
              name: "kafka-sink"
              kafka:
                bootstrapServers: "kafka:9092"
                topic: "test-topic"
                batchSize: 50
                rateLimit: 5000
            """;

        Path yamlFile = tempDir.resolve("config.yaml");
        Files.writeString(yamlFile, yaml);

        AgentConfig config = ConfigLoader.loadFromFile(yamlFile.toString());

        assertEquals("test-agent", config.getAgentName());
        assertEquals("file", config.getSource().getType());
        assertEquals("/var/log/*.log", config.getSource().getProperty("path"));
        assertEquals("./test.db", config.getSource().getProperty("dbPath"));
        assertEquals("memory", config.getChannel().getType());
        assertEquals(5000, config.getChannel().getCapacity());
        assertEquals("kafka:9092", config.getSink().getProperty("bootstrapServers"));
        assertEquals("test-topic", config.getSink().getProperty("topic"));
        assertEquals(50, Integer.parseInt(config.getSink().getProperty("batchSize")));
    }

    @Test
    void testLoadPropertiesConfig() throws Exception {
        String props = """
            agent.name=test-agent
            source.type=exec
            source.name=exec-source
            source.command=tail -F /var/log/app.log
            channel.type=memory
            channel.capacity=2000
            sink.type=logger
            """;

        Path propsFile = tempDir.resolve("agent.properties");
        Files.writeString(propsFile, props);

        AgentConfig config = ConfigLoader.loadFromFile(propsFile.toString());

        assertEquals("test-agent", config.getAgentName());
        assertEquals("exec", config.getSource().getType());
        assertEquals("tail -F /var/log/app.log", config.getSource().getProperty("command"));
        assertEquals(2000, config.getChannel().getCapacity());
    }

    @Test
    void testAgentConfigDefaults() {
        AgentConfig config = new AgentConfig();
        config.setAgentName("default-agent");

        AgentConfig.SourceConfig source = new AgentConfig.SourceConfig();
        source.setType("file");
        config.setSource(source);

        AgentConfig.ChannelConfig channel = new AgentConfig.ChannelConfig();
        channel.setCapacity(10000);
        config.setChannel(channel);

        assertEquals("default-agent", config.getAgentName());
        assertEquals(10000, config.getChannel().getCapacity());
    }

    @Test
    void testFileExtensionDetection() throws Exception {
        Path yaml = tempDir.resolve("test.yaml");
        Path yml = tempDir.resolve("test.yml");
        Path props = tempDir.resolve("test.properties");

        Files.writeString(yaml, "agent:\n  name: test\n");
        Files.writeString(yml, "agent:\n  name: test\n");
        Files.writeString(props, "agent.name=test\n");

        AgentConfig c1 = ConfigLoader.loadFromFile(yaml.toString());
        AgentConfig c2 = ConfigLoader.loadFromFile(yml.toString());
        AgentConfig c3 = ConfigLoader.loadFromFile(props.toString());

        assertEquals("test", c1.getAgentName());
        assertEquals("test", c2.getAgentName());
        assertEquals("test", c3.getAgentName());
    }
}
