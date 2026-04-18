package com.logagent.source;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileDescriptor;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Handles tailing a single file, reading new lines as they are appended.
 * Tracks file position to handle log rotation and resume after restart.
 */
public class TailingFile implements Runnable {
    private static final Logger logger = LoggerFactory.getLogger(TailingFile.class);

    private final Path filePath;
    private final String name;
    private final long pollInterval;
    private final AtomicBoolean running = new AtomicBoolean(false);
    
    private AtomicLong position = new AtomicLong(0);
    private AtomicLong inode = new AtomicLong(0);
    private volatile long lastModified = 0;
    
    private BufferedReader reader;
    private FileInputStream fis;
    private Thread readerThread;

    /**
     * Callback interface for when lines are read from the file.
     */
    @FunctionalInterface
    public interface LineHandler {
        void onLine(String line, long lineNumber, String filePath);
    }

    private LineHandler lineHandler;

    /**
     * Creates a TailingFile for the specified path.
     * 
     * @param filePath the path to the file to tail
     */
    public TailingFile(String filePath) {
        this(filePath, 1000);
    }

    /**
     * Creates a TailingFile for the specified path with given poll interval.
     * 
     * @param filePath the path to the file to tail
     * @param pollInterval interval in milliseconds to check for new content
     */
    public TailingFile(String filePath, long pollInterval) {
        this.filePath = Paths.get(filePath);
        this.name = this.filePath.getFileName().toString();
        this.pollInterval = pollInterval;
    }

    /**
     * Sets the handler to be called when new lines are read.
     * 
     * @param lineHandler callback for new lines
     */
    public void setLineHandler(LineHandler lineHandler) {
        this.lineHandler = lineHandler;
    }

    /**
     * Starts tailing the file.
     */
    public void start() {
        if (running.compareAndSet(false, true)) {
            readerThread = new Thread(this, "tailing-file-" + name);
            readerThread.setDaemon(true);
            readerThread.start();
            logger.info("TailingFile started: {}", filePath);
        }
    }

    /**
     * Stops tailing the file.
     */
    public void stop() {
        if (running.compareAndSet(true, false)) {
            closeReader();
            logger.info("TailingFile stopped: {}", filePath);
        }
    }

    /**
     * Resumes tailing from a saved position.
     * 
     * @param position the byte position to resume from
     * @param inode the inode of the file when position was saved
     * @param lastModified the last modified time when position was saved
     */
    public void resumeFrom(long position, long inode, long lastModified) {
        this.position.set(position);
        this.inode.set(inode);
        this.lastModified = lastModified;
        logger.info("Resuming tailing {} from position {}, inode {}, lastModified {}", 
                filePath, position, inode, lastModified);
    }

    @Override
    public void run() {
        long lineNumber = 0;

        while (running.get()) {
            try {
                if (!Files.exists(filePath)) {
                    logger.debug("File does not exist yet: {}", filePath);
                    Thread.sleep(pollInterval);
                    continue;
                }

                BasicFileAttributes attrs = Files.readAttributes(filePath, BasicFileAttributes.class);
                long currentInode = getInode(filePath);
                long currentLastModified = attrs.lastModifiedTime().toMillis();
                long currentSize = attrs.size();

                // Check for file rotation (inode changed or file was truncated)
                if (inode.get() != 0 && (currentInode != inode.get() || currentSize < position.get())) {
                    logger.info("File rotation detected for {}: inode {} -> {}, size {} -> {}", 
                            filePath, inode.get(), currentInode, position.get(), currentSize);
                    position.set(0);
                }

                // Update tracking info
                inode.set(currentInode);
                lastModified = currentLastModified;

                // If file has new content
                if (currentSize > position.get()) {
                    // Open or reopen reader if needed
                    if (reader == null) {
                        openReader(position.get());
                    }

                    String line;
                    while ((line = reader.readLine()) != null) {
                        lineNumber++;
                        position.set(position.get() + line.getBytes(StandardCharsets.UTF_8).length + 1);
                        
                        if (lineHandler != null) {
                            lineHandler.onLine(line, lineNumber, filePath.toString());
                        }
                    }
                }

                Thread.sleep(pollInterval);
            } catch (IOException e) {
                if (running.get()) {
                    logger.error("Error reading file {}: {}", filePath, e.getMessage());
                    closeReader();
                    try {
                        Thread.sleep(pollInterval * 2);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        logger.info("TailingFile thread exiting: {}", filePath);
    }

    /**
     * Opens the file reader starting from the given position.
     * 
     * @param fromPosition byte position to start reading from
     * @throws IOException if the file cannot be opened
     */
    private void openReader(long fromPosition) throws IOException {
        closeReader();
        
        fis = new FileInputStream(filePath.toFile());
        if (fromPosition > 0) {
            fis.getChannel().position(fromPosition);
        }
        reader = new BufferedReader(new InputStreamReader(fis, StandardCharsets.UTF_8));
        logger.debug("Opened reader for {} at position {}", filePath, fromPosition);
    }

    /**
     * Closes the reader and input stream.
     */
    private void closeReader() {
        try {
            if (reader != null) {
                reader.close();
                reader = null;
            }
        } catch (IOException e) {
            logger.warn("Error closing reader: {}", e.getMessage());
        }
        try {
            if (fis != null) {
                fis.close();
                fis = null;
            }
        } catch (IOException e) {
            logger.warn("Error closing input stream: {}", e.getMessage());
        }
    }

    /**
     * Gets the inode of a file (platform-dependent).
     * 
     * @param path path to the file
     * @return the inode number, or 0 if it cannot be determined
     */
    private long getInode(Path path) {
        try {
            BasicFileAttributes attrs = Files.readAttributes(path, BasicFileAttributes.class);
            // On Unix systems, fileKey is typically "ino:<inode>"
            String fileKey = attrs.fileKey().toString();
            if (fileKey != null && fileKey.startsWith("ino:")) {
                return Long.parseLong(fileKey.substring(4).split("\\)")[0]);
            }
        } catch (Exception e) {
            logger.debug("Could not get inode for {}: {}", path, e.getMessage());
        }
        return 0;
    }

    /**
     * Gets the current byte position in the file.
     * 
     * @return current position
     */
    public long getPosition() {
        return position.get();
    }

    /**
     * Gets the current inode of the file.
     * 
     * @return current inode
     */
    public long getInode() {
        return inode.get();
    }

    /**
     * Gets the last modified time of the file.
     * 
     * @return last modified timestamp in milliseconds
     */
    public long getLastModified() {
        return lastModified;
    }

    /**
     * Gets the file path being tailed.
     * 
     * @return the file path
     */
    public String getFilePath() {
        return filePath.toString();
    }

    /**
     * Gets the file name.
     * 
     * @return the file name
     */
    public String getName() {
        return name;
    }

    /**
     * Checks if the tailing is running.
     * 
     * @return true if running
     */
    public boolean isRunning() {
        return running.get();
    }

    /**
     * Gets the reader thread.
     * 
     * @return the reader thread, or null if not started
     */
    public Thread getReaderThread() {
        return readerThread;
    }
}
