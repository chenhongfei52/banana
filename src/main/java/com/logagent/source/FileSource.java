package com.logagent.source;

import com.logagent.channel.Channel;
import com.logagent.event.Event;
import com.logagent.tracker.FileProgress;
import com.logagent.tracker.SqliteTracker;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Source implementation that tails log files, supporting file patterns and rotation.
 * Uses a tracker to persist file position for resume after restart.
 */
public class FileSource implements Source {
    private static final Logger logger = LoggerFactory.getLogger(FileSource.class);

    private final String name;
    private final String filePathPattern;
    private final FileMatcher.MatchType matchType;
    private final long pollInterval;
    private final boolean recursive;
    private final boolean trackProgress;
    private SqliteTracker tracker;

    private Channel channel;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private Thread watcherThread;

    private final Map<String, TailingFile> activeFiles = new ConcurrentHashMap<>();
    private FileMatcher fileMatcher;

    /**
     * Creates a FileSource with default settings.
     * 
     * @param filePathPattern the file path or pattern to tail
     */
    public FileSource(String filePathPattern) {
        this("file-source", filePathPattern, FileMatcher.MatchType.GLOB, 1000, false, true);
    }

    /**
     * Creates a FileSource with custom settings.
     * 
     * @param name the source name
     * @param filePathPattern the file path or pattern to tail
     * @param matchType the type of pattern matching
     * @param pollInterval interval in milliseconds to check for new files
     * @param recursive whether to watch subdirectories
     * @param trackProgress whether to persist file progress
     */
    public FileSource(String name, String filePathPattern, FileMatcher.MatchType matchType,
                      long pollInterval, boolean recursive, boolean trackProgress) {
        this.name = name;
        this.filePathPattern = filePathPattern;
        this.matchType = matchType;
        this.pollInterval = pollInterval;
        this.recursive = recursive;
        this.trackProgress = trackProgress;
        this.tracker = trackProgress ? new SqliteTracker() : null;
        this.fileMatcher = new FileMatcher(extractFilePattern(filePathPattern), matchType);
    }

    /**
     * Creates a FileSource with a glob pattern.
     * 
     * @param name the source name
     * @param directory the directory to watch
     * @param filePattern the file pattern to match
     * @param recursive whether to watch subdirectories
     */
    public FileSource(String name, String directory, String filePattern, boolean recursive) {
        this(name, directory + "/" + filePattern, FileMatcher.MatchType.GLOB, 1000, recursive, true);
    }

    /**
     * Creates a FileSource with name, path pattern, and SQLite tracker db path.
     * Used by ComponentFactory.
     * 
     * @param name the source name
     * @param filePathPattern the glob pattern for files to tail
     * @param dbPath path to SQLite database for progress tracking
     */
    public FileSource(String name, String filePathPattern, String dbPath) {
        this(name, filePathPattern, FileMatcher.MatchType.GLOB, 1000, false, true);
        // Override tracker with custom dbPath
        if (this.tracker != null) {
            try {
                this.tracker.close();
            } catch (Exception e) { /* ignore */ }
        }
        this.tracker = new SqliteTracker(dbPath);
    }

    @Override
    public void setChannel(Channel channel) {
        this.channel = channel;
    }

    @Override
    public void start() {
        if (running.compareAndSet(false, true)) {
            logger.info("FileSource [{}] starting with pattern: {}", name, filePathPattern);

            // Start the file watcher thread
            watcherThread = new Thread(this::watchFiles, "file-source-watcher-" + name);
            watcherThread.setDaemon(true);
            watcherThread.start();

            logger.info("FileSource [{}] started", name);
        }
    }

    /**
     * Main loop that watches for new files matching the pattern.
     */
    private void watchFiles() {
        Path baseDirectory = getBaseDirectory();

        while (running.get()) {
            try {
                // Find all files matching the pattern
                List<Path> matchingFiles = fileMatcher.findMatchingFiles(baseDirectory, recursive);

                for (Path file : matchingFiles) {
                    String filePathStr = file.toAbsolutePath().toString();
                    
                    // Start tailing new files
                    if (!activeFiles.containsKey(filePathStr)) {
                        startTailingFile(file);
                    }
                }

                // Check for closed files and clean up
                cleanupInactiveFiles();

                Thread.sleep(pollInterval);
            } catch (IOException e) {
                logger.error("Error watching files in [{}]: {}", name, e.getMessage());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }

        logger.info("FileSource [{}] watcher thread stopped", name);
    }

    /**
     * Starts tailing a file.
     * 
     * @param filePath the path to the file
     */
    private void startTailingFile(Path filePath) {
        String filePathStr = filePath.toAbsolutePath().toString();
        
        // Check if file is already being tailed
        if (activeFiles.containsKey(filePathStr)) {
            return;
        }

        TailingFile tailingFile = new TailingFile(filePathStr, pollInterval);
        
        // Resume from saved position if available
        if (trackProgress && tracker != null) {
            FileProgress progress = tracker.getProgress(filePathStr);
            if (progress != null) {
                tailingFile.resumeFrom(progress.getPosition(), progress.getInode(), progress.getLastModified());
            }
        }

        // Set up line handler
        tailingFile.setLineHandler((line, lineNumber, path) -> {
            if (channel != null) {
                Map<String, String> headers = new HashMap<>();
                headers.put("source", name);
                headers.put("file", path);
                headers.put("line", String.valueOf(lineNumber));
                Event event = new Event(line, headers);
                try {
                    channel.put(event);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        });

        activeFiles.put(filePathStr, tailingFile);
        tailingFile.start();

        logger.info("Started tailing file: {}", filePathStr);
    }

    /**
     * Stops tailing a file and saves its progress.
     * 
     * @param filePath the path to the file
     */
    private void stopTailingFile(String filePath) {
        TailingFile tailingFile = activeFiles.remove(filePath);
        if (tailingFile != null) {
            tailingFile.stop();

            // Save progress
            if (trackProgress && tracker != null) {
                FileProgress progress = new FileProgress(
                        filePath,
                        tailingFile.getInode(),
                        tailingFile.getPosition(),
                        tailingFile.getLastModified(),
                        System.currentTimeMillis()
                );
                tracker.saveProgress(progress);
            }

            logger.info("Stopped tailing file: {}, position: {}", filePath, tailingFile.getPosition());
        }
    }

    /**
     * Cleans up files that are no longer active.
     */
    private void cleanupInactiveFiles() {
        List<String> inactiveFiles = new ArrayList<>();
        
        for (Map.Entry<String, TailingFile> entry : activeFiles.entrySet()) {
            TailingFile tf = entry.getValue();
            if (!tf.isRunning() || !Files.exists(Paths.get(entry.getKey()))) {
                inactiveFiles.add(entry.getKey());
            }
        }

        for (String filePath : inactiveFiles) {
            stopTailingFile(filePath);
        }
    }

    /**
     * Extracts just the file pattern from a full path pattern.
     * For example, "/var/log/*.log" returns "*.log".
     */
    private String extractFilePattern(String fullPath) {
        // Handle both glob and regex patterns
        if (matchType == FileMatcher.MatchType.GLOB) {
            // For glob patterns like /var/log/*.log, extract *.log
            int lastSlash = fullPath.lastIndexOf('/');
            if (lastSlash >= 0 && lastSlash < fullPath.length() - 1) {
                return fullPath.substring(lastSlash + 1);
            }
        }
        return fullPath;
    }

    /**
     * Gets the base directory from the file path pattern.
     */
    private Path getBaseDirectory() {
        if (matchType == FileMatcher.MatchType.GLOB) {
            int lastSlash = filePathPattern.lastIndexOf('/');
            if (lastSlash > 0) {
                return Paths.get(filePathPattern.substring(0, lastSlash));
            }
        }
        // For absolute paths
        Path p = Paths.get(filePathPattern);
        if (p.getParent() != null) {
            return p.getParent();
        }
        return Paths.get(".");
    }

    @Override
    public void stop() {
        if (running.compareAndSet(true, false)) {
            logger.info("FileSource [{}] stopping", name);

            // Stop all active tailing files
            Set<String> filePaths = new HashSet<>(activeFiles.keySet());
            for (String filePath : filePaths) {
                stopTailingFile(filePath);
            }

            // Stop the watcher thread
            if (watcherThread != null) {
                watcherThread.interrupt();
            }

            logger.info("FileSource [{}] stopped", name);
        }
    }

    @Override
    public String getName() {
        return name;
    }

    /**
     * Gets the file path pattern being watched.
     * 
     * @return the file path pattern
     */
    public String getFilePathPattern() {
        return filePathPattern;
    }

    /**
     * Gets the number of files currently being tailed.
     * 
     * @return the number of active files
     */
    public int getActiveFileCount() {
        return activeFiles.size();
    }

    /**
     * Checks if the source is running.
     * 
     * @return true if running
     */
    public boolean isRunning() {
        return running.get();
    }
}
