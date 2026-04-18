package com.logagent.source;

import com.logagent.channel.Channel;
import com.logagent.event.Event;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 执行命令并采集输出的Source实现
 * 例如: tail -F /var/log/app.log
 */
public class ExecSource implements Source {
    private static final Logger logger = LoggerFactory.getLogger(ExecSource.class);

    private final String name;
    private final String command;
    private Channel channel;
    private Process process;
    private Thread readerThread;
    private final AtomicBoolean running = new AtomicBoolean(false);

    public ExecSource(String command) {
        this("exec-source", command);
    }

    public ExecSource(String name, String command) {
        this.name = name;
        this.command = command;
    }

    @Override
    public void setChannel(Channel channel) {
        this.channel = channel;
    }

    @Override
    public void start() {
        if (running.compareAndSet(false, true)) {
            try {
                String[] shellCmd = getShellCommand();
                ProcessBuilder pb = new ProcessBuilder(shellCmd);
                pb.redirectErrorStream(true);
                process = pb.start();

                readerThread = new Thread(this::readOutput, "exec-source-reader-" + name);
                readerThread.setDaemon(true);
                readerThread.start();

                logger.info("ExecSource [{}] started with command: {}", name, command);
            } catch (IOException e) {
                running.set(false);
                logger.error("Failed to start ExecSource [{}]: {}", name, e.getMessage(), e);
            }
        }
    }

    private String[] getShellCommand() {
        String os = System.getProperty("os.name").toLowerCase();
        if (os.contains("win")) {
            return new String[]{"cmd.exe", "/c", command};
        } else {
            return new String[]{"/bin/sh", "-c", command};
        }
    }

    private void readOutput() {
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while (running.get() && (line = reader.readLine()) != null) {
                if (channel != null) {
                    Map<String, String> headers = new HashMap<>();
                    headers.put("source", name);
                    headers.put("command", command);
                    Event event = new Event(line, headers);
                    channel.put(event);
                }
            }
        } catch (IOException e) {
            if (running.get()) {
                logger.error("Error reading from process [{}]: {}", name, e.getMessage());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            logger.info("ExecSource [{}] reader thread interrupted", name);
        }

        logger.info("ExecSource [{}] reader thread stopped", name);
    }

    @Override
    public void stop() {
        if (running.compareAndSet(true, false)) {
            if (process != null) {
                process.destroy();
                try {
                    if (!process.waitFor(5, java.util.concurrent.TimeUnit.SECONDS)) {
                        process.destroyForcibly();
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            if (readerThread != null) {
                readerThread.interrupt();
            }
            logger.info("ExecSource [{}] stopped", name);
        }
    }

    @Override
    public String getName() {
        return name;
    }

    public String getCommand() {
        return command;
    }

    public boolean isRunning() {
        return running.get();
    }
}
