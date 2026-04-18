package com.logagent.tracker;

import org.junit.jupiter.api.*;

import java.io.File;
import java.nio.file.*;

import static org.junit.jupiter.api.Assertions.*;

class SqliteTrackerTest {

    private SqliteTracker tracker;
    private Path tempDir;

    @BeforeEach
    void setUp() throws Exception {
        tempDir = Files.createTempDirectory("log-agent-test");
        File dbFile = tempDir.resolve("test.db").toFile();
        tracker = new SqliteTracker(dbFile.getAbsolutePath());
    }

    @AfterEach
    void tearDown() throws Exception {
        tracker.close();
        Files.walk(tempDir)
             .sorted((a, b) -> b.compareTo(a))
             .map(Path::toFile)
             .forEach(File::delete);
    }

    @Test
    void testSaveAndGetProgress() {
        FileProgress progress = new FileProgress();
        progress.setFilePath("/var/log/app.log");
        progress.setInode(12345L);
        progress.setPosition(1024L);
        progress.setLastModified(System.currentTimeMillis());
        progress.setUpdateTime(System.currentTimeMillis());

        tracker.saveProgress(progress);

        FileProgress saved = tracker.getProgress("/var/log/app.log");
        assertNotNull(saved);
        assertEquals("/var/log/app.log", saved.getFilePath());
        assertEquals(12345L, saved.getInode());
        assertEquals(1024L, saved.getPosition());
    }

    @Test
    void testGetNonExistent() {
        FileProgress result = tracker.getProgress("/non/existent/file.log");
        assertNull(result);
    }

    @Test
    void testUpdateProgress() {
        FileProgress p1 = new FileProgress();
        p1.setFilePath("/var/log/app.log");
        p1.setInode(100);
        p1.setPosition(500);
        p1.setLastModified(1000);
        p1.setUpdateTime(1000);
        tracker.saveProgress(p1);

        FileProgress p2 = new FileProgress();
        p2.setFilePath("/var/log/app.log");
        p2.setInode(200);
        p2.setPosition(1500);
        p2.setLastModified(2000);
        p2.setUpdateTime(2000);
        tracker.saveProgress(p2);

        FileProgress result = tracker.getProgress("/var/log/app.log");
        assertEquals(200L, result.getInode());
        assertEquals(1500L, result.getPosition());
    }

    @Test
    void testGetAllProgress() {
        FileProgress p1 = new FileProgress();
        p1.setFilePath("/var/log/a.log");
        p1.setInode(1); p1.setPosition(100); p1.setLastModified(1); p1.setUpdateTime(1);
        tracker.saveProgress(p1);

        FileProgress p2 = new FileProgress();
        p2.setFilePath("/var/log/b.log");
        p2.setInode(2); p2.setPosition(200); p2.setLastModified(2); p2.setUpdateTime(2);
        tracker.saveProgress(p2);

        var all = tracker.getAllProgress();
        assertEquals(2, all.size());
    }

    @Test
    void testDeleteProgress() {
        FileProgress p = new FileProgress();
        p.setFilePath("/var/log/delete-me.log");
        p.setInode(999); p.setPosition(0); p.setLastModified(1); p.setUpdateTime(1);
        tracker.saveProgress(p);

        assertTrue(tracker.deleteProgress("/var/log/delete-me.log"));
        assertNull(tracker.getProgress("/var/log/delete-me.log"));
        assertFalse(tracker.deleteProgress("/non/existent.log"));
    }

    @Test
    void testClearAll() {
        for (int i = 0; i < 3; i++) {
            FileProgress p = new FileProgress();
            p.setFilePath("/var/log/file" + i + ".log");
            p.setInode(i); p.setPosition(0); p.setLastModified(1); p.setUpdateTime(1);
            tracker.saveProgress(p);
        }

        assertEquals(3, tracker.getAllProgress().size());
        tracker.clearAll();
        assertEquals(0, tracker.getAllProgress().size());
    }

    @Test
    void testGetDbPath() {
        assertTrue(tracker.getDbPath().endsWith("test.db"));
    }
}
