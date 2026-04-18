package com.logagent.sink;

import com.logagent.channel.Channel;
import com.logagent.event.Event;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 将事件输出到日志的Sink实现
 */
public class LoggerSink implements Sink {
    private static final Logger logger = LoggerFactory.getLogger(LoggerSink.class);

    private final String name;
    private Channel channel;
    private Thread workerThread;
    private final AtomicBoolean running = new AtomicBoolean(false);

    public LoggerSink() {
        this("logger-sink");
    }

    public LoggerSink(String name) {
        this.name = name;
    }

    @Override
    public void setChannel(Channel channel) {
        this.channel = channel;
    }

    @Override
    public void start() {
        if (running.compareAndSet(false, true)) {
            workerThread = new Thread(this::runWorker, "logger-sink-worker-" + name);
            workerThread.setDaemon(true);
            workerThread.start();
            logger.info("LoggerSink [{}] started", name);
        }
    }

    private void runWorker() {
        while (running.get()) {
            try {
                process();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        logger.info("LoggerSink [{}] worker thread stopped", name);
    }

    @Override
    public void stop() {
        if (running.compareAndSet(true, false)) {
            if (workerThread != null) {
                workerThread.interrupt();
            }
            logger.info("LoggerSink [{}] stopped", name);
        }
    }

    @Override
    public void process() throws InterruptedException {
        if (channel == null) {
            throw new IllegalStateException("Channel not set");
        }

        Event event = channel.take();
        if (event != null) {
            logger.info("[{}] {} | {} | {}",
                    name,
                    event.getTimestamp(),
                    event.getHeaders(),
                    event.getBody());
        }
    }

    @Override
    public String getName() {
        return name;
    }

    public boolean isRunning() {
        return running.get();
    }
}
