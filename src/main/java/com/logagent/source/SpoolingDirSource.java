package com.logagent.source;

import com.logagent.channel.Channel;
import com.logagent.event.Event;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;

/**
 * 监控目录并读取新增文件的Source实现
 */
public class SpoolingDirSource implements Source {
    private static final Logger logger = LoggerFactory.getLogger(SpoolingDirSource.class);

    private final String name;
    private final String directory;
    private final String filePattern;
    private final long pollInterval;
    private Channel channel;
    private Thread watcherThread;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private Path completedDir;

    public SpoolingDirSource(String directory) {
        this("spooling-dir-source", directory, ".*", 1000);
    }

    public SpoolingDirSource(String name, String directory, String filePattern, long pollInterval) {
        this.name = name;
        this.directory = directory;
        this.filePattern = filePattern;
        this.pollInterval = pollInterval;
    }

    @Override
    public void setChannel(Channel channel) {
        this.channel = channel;
    }

    @Override
    public void start() {
        if (running.compareAndSet(false, true)) {
            File dir = new File(directory);
            if (!dir.exists() || !dir.isDirectory()) {
                logger.error("Directory does not exist or is not a directory: {}", directory);
                running.set(false);
                return;
            }

            completedDir = Paths.get(directory, ".completed");
            try {
                Files.createDirectories(completedDir);
            } catch (IOException e) {
                logger.error("Failed to create completed directory: {}", e.getMessage());
            }

            watcherThread = new Thread(this::watchDirectory, "spooling-dir-watcher-" + name);
            watcherThread.setDaemon(true);
            watcherThread.start();

            logger.info("SpoolingDirSource [{}] started watching: {}", name, directory);
        }
    }

    private void watchDirectory() {
        Path dirPath = Paths.get(directory);
        Pattern pattern = Pattern.compile(filePattern);

        while (running.get()) {
            try {
                Files.list(dirPath)
                        .filter(Files::isRegularFile)
                        .filter(p -> !p.getFileName().toString().startsWith("."))
                        .filter(p -> pattern.matcher(p.getFileName().toString()).matches())
                        .forEach(this::processFile);

                Thread.sleep(pollInterval);
            } catch (IOException e) {
                logger.error("Error listing directory [{}]: {}", directory, e.getMessage());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        logger.info("SpoolingDirSource [{}] watcher thread stopped", name);
    }

    private void processFile(Path file) {
        String filename = file.getFileName().toString();
        logger.info("Processing file: {}", filename);

        try (BufferedReader reader = new BufferedReader(new FileReader(file.toFile(), StandardCharsets.UTF_8))) {
            String line;
            int lineCount = 0;
            while ((line = reader.readLine()) != null) {
                if (channel != null) {
                    Map<String, String> headers = new HashMap<>();
                    headers.put("source", name);
                    headers.put("file", filename);
                    headers.put("line", String.valueOf(++lineCount));
                    Event event = new Event(line, headers);
                    channel.put(event);
                }
            }

            // Move to completed directory
            Path target = completedDir.resolve(filename);
            Files.move(file, target, StandardCopyOption.REPLACE_EXISTING);
            logger.info("Completed processing file: {}, lines: {}", filename, lineCount);
        } catch (IOException e) {
            logger.error("Error processing file [{}]: {}", filename, e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public void stop() {
        if (running.compareAndSet(true, false)) {
            if (watcherThread != null) {
                watcherThread.interrupt();
            }
            logger.info("SpoolingDirSource [{}] stopped", name);
        }
    }

    @Override
    public String getName() {
        return name;
    }

    public String getDirectory() {
        return directory;
    }

    public boolean isRunning() {
        return running.get();
    }
}
