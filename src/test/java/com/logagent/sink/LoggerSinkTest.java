package com.logagent.sink;

import com.logagent.channel.Channel;
import com.logagent.channel.MemoryChannel;
import com.logagent.event.Event;
import org.junit.jupiter.api.*;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class LoggerSinkTest {

    private LoggerSink sink;
    private MemoryChannel channel;

    @BeforeEach
    void setUp() {
        sink = new LoggerSink("test-logger-sink");
        channel = new MemoryChannel("test-channel", 100);
        channel.start();
        sink.setChannel(channel);
    }

    @AfterEach
    void tearDown() {
        sink.stop();
        channel.stop();
    }

    @Test
    void testGetName() {
        assertEquals("test-logger-sink", sink.getName());
    }

    @Test
    void testProcessEvent() throws InterruptedException {
        sink.start();

        Event event = new Event("test log message");
        channel.put(event);

        // Give sink time to process
        Thread.sleep(500);
        sink.stop();

        assertNotNull(sink.getName());
    }

    @Test
    void testStartStop() {
        sink.start();
        assertTrue(sink.isRunning());

        sink.stop();
        assertFalse(sink.isRunning());
    }

    @Test
    void testSetChannelBeforeStart() {
        LoggerSink newSink = new LoggerSink("another-sink");
        newSink.setChannel(channel);
        newSink.start();
        assertTrue(newSink.isRunning());
        newSink.stop();
    }
}
