package com.logagent.channel;

import com.logagent.event.Event;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * 基于BlockingQueue的内存通道实现
 */
public class MemoryChannel implements Channel {
    private static final Logger logger = LoggerFactory.getLogger(MemoryChannel.class);

    private static final int DEFAULT_CAPACITY = 10000;

    private final String name;
    private final int capacity;
    private BlockingQueue<Event> queue;
    private volatile boolean running = false;

    public MemoryChannel() {
        this("memory-channel", DEFAULT_CAPACITY);
    }

    public MemoryChannel(String name) {
        this(name, DEFAULT_CAPACITY);
    }

    public MemoryChannel(String name, int capacity) {
        this.name = name;
        this.capacity = capacity;
    }

    @Override
    public void start() {
        if (running) {
            return;
        }
        queue = new LinkedBlockingQueue<>(capacity);
        running = true;
        logger.info("MemoryChannel [{}] started with capacity: {}", name, capacity);
    }

    @Override
    public void stop() {
        if (!running) {
            return;
        }
        running = false;
        queue.clear();
        logger.info("MemoryChannel [{}] stopped, remaining events: {}", name, queue.size());
    }

    @Override
    public void put(Event event) throws InterruptedException {
        if (!running) {
            throw new IllegalStateException("Channel is not running");
        }
        queue.put(event);
    }

    @Override
    public Event take() throws InterruptedException {
        if (!running) {
            throw new IllegalStateException("Channel is not running");
        }
        return queue.take();
    }

    /**
     * 非阻塞获取事件
     */
    public Event poll() {
        if (!running) {
            throw new IllegalStateException("Channel is not running");
        }
        return queue.poll();
    }

    /**
     * 带超时的获取事件
     */
    public Event poll(long timeout, TimeUnit unit) throws InterruptedException {
        if (!running) {
            throw new IllegalStateException("Channel is not running");
        }
        return queue.poll(timeout, unit);
    }

    @Override
    public int size() {
        return queue != null ? queue.size() : 0;
    }

    @Override
    public String getName() {
        return name;
    }

    public int getCapacity() {
        return capacity;
    }

    public boolean isRunning() {
        return running;
    }

    public int remainingCapacity() {
        return queue != null ? queue.remainingCapacity() : capacity;
    }
}
