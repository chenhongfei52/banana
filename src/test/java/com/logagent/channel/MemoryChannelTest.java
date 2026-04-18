package com.logagent.channel;

import com.logagent.event.Event;
import org.junit.jupiter.api.*;

import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class MemoryChannelTest {

    private MemoryChannel channel;

    @BeforeEach
    void setUp() {
        channel = new MemoryChannel("test-channel", 100);
        channel.start();
    }

    @AfterEach
    void tearDown() {
        channel.stop();
    }

    @Test
    void testPutAndTake() throws InterruptedException {
        Event event = new Event("test message");
        channel.put(event);
        Event result = channel.take();
        assertEquals("test message", result.getBody());
    }

    @Test
    void testPoll() throws InterruptedException {
        Event event = new Event("poll test");
        channel.put(event);

        Event result = channel.poll(1, TimeUnit.SECONDS);
        assertNotNull(result);
        assertEquals("poll test", result.getBody());
    }

    @Test
    void testPollTimeout() throws InterruptedException {
        Event result = channel.poll(100, TimeUnit.MILLISECONDS);
        assertNull(result);
    }

    @Test
    void testSize() throws InterruptedException {
        assertEquals(0, channel.size());

        channel.put(new Event("msg1"));
        channel.put(new Event("msg2"));

        assertEquals(2, channel.size());
    }

    @Test
    void testRemainingCapacity() {
        assertEquals(100, channel.remainingCapacity());
        assertTrue(channel.remainingCapacity() > 0);
    }

    @Test
    void testGetName() {
        assertEquals("test-channel", channel.getName());
    }

    @Test
    void testPutAfterStop() {
        channel.stop();
        assertThrows(IllegalStateException.class, () -> {
            channel.put(new Event("test"));
        });
    }
}
