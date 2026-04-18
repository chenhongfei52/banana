package com.logagent.tracker;

import org.sqlite.SQLiteDataSource;
import org.sqlite.SQLiteConfig;

import javax.sql.DataSource;
import java.io.Closeable;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * SQLite-based tracker for persisting file progress information.
 * Manages the file_progress table in SQLite to track which parts of log files
 * have been processed, enabling resume of processing after restart.
 */
public class SqliteTracker implements Closeable {

    private static final String TABLE_NAME = "file_progress";
    private static final String DB_PATH = "log-agent.db";

    private final DataSource dataSource;
    private final String dbPath;

    public SqliteTracker() {
        this(DB_PATH);
    }

    public SqliteTracker(String dbPath) {
        this.dbPath = dbPath;
        SQLiteConfig config = new SQLiteConfig();
        config.setJournalMode(SQLiteConfig.JournalMode.WAL);
        config.setSynchronous(SQLiteConfig.SynchronousMode.NORMAL);
        config.setCacheSize(10000);
        config.setTempStore(SQLiteConfig.TempStore.MEMORY);

        SQLiteDataSource ds = new SQLiteDataSource(config);
        ds.setUrl("jdbc:sqlite:" + dbPath);
        this.dataSource = ds;
        initializeTable();
    }

    private void initializeTable() {
        String q = "\"";
        String createTableSql =
            "CREATE TABLE IF NOT EXISTS " + q + TABLE_NAME + q + " (" +
            "file_path TEXT PRIMARY KEY," +
            "inode INTEGER NOT NULL," +
            "position INTEGER NOT NULL," +
            "last_modified INTEGER NOT NULL," +
            "update_time INTEGER NOT NULL" +
            ")";

        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.execute(createTableSql);
        } catch (SQLException e) {
            throw new RuntimeException("Failed to initialize tracker table", e);
        }
    }

    private Connection getConnection() throws SQLException {
        return dataSource.getConnection();
    }

    public void saveProgress(FileProgress progress) {
        String q = "\"";
        String upsertSql =
            "INSERT INTO " + q + TABLE_NAME + q +
            " (file_path, inode, position, last_modified, update_time) " +
            "VALUES (?, ?, ?, ?, ?) " +
            "ON CONFLICT(file_path) DO UPDATE SET " +
            "inode = excluded.inode, " +
            "position = excluded.position, " +
            "last_modified = excluded.last_modified, " +
            "update_time = excluded.update_time";

        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(upsertSql)) {
            pstmt.setString(1, progress.getFilePath());
            pstmt.setLong(2, progress.getInode());
            pstmt.setLong(3, progress.getPosition());
            pstmt.setLong(4, progress.getLastModified());
            pstmt.setLong(5, progress.getUpdateTime());
            pstmt.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Failed to save file progress: " + progress.getFilePath(), e);
        }
    }

    public FileProgress getProgress(String filePath) {
        String q = "\"";
        String selectSql =
            "SELECT file_path, inode, position, last_modified, update_time " +
            "FROM " + q + TABLE_NAME + q + " " +
            "WHERE file_path = ?";

        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(selectSql)) {
            pstmt.setString(1, filePath);

            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    return extractFileProgress(rs);
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to get file progress: " + filePath, e);
        }
        return null;
    }

    public List<FileProgress> getAllProgress() {
        String q = "\"";
        String selectSql =
            "SELECT file_path, inode, position, last_modified, update_time " +
            "FROM " + q + TABLE_NAME + q;

        List<FileProgress> progressList = new ArrayList<>();

        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(selectSql)) {

            while (rs.next()) {
                progressList.add(extractFileProgress(rs));
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to get all file progress", e);
        }
        return progressList;
    }

    public boolean deleteProgress(String filePath) {
        String q = "\"";
        String deleteSql =
            "DELETE FROM " + q + TABLE_NAME + q + " WHERE file_path = ?";

        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(deleteSql)) {
            pstmt.setString(1, filePath);
            int affected = pstmt.executeUpdate();
            return affected > 0;
        } catch (SQLException e) {
            throw new RuntimeException("Failed to delete file progress: " + filePath, e);
        }
    }

    public void clearAll() {
        String deleteSql = "DELETE FROM " + TABLE_NAME;

        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.execute(deleteSql);
        } catch (SQLException e) {
            throw new RuntimeException("Failed to clear all file progress", e);
        }
    }

    private FileProgress extractFileProgress(ResultSet rs) throws SQLException {
        FileProgress progress = new FileProgress();
        progress.setFilePath(rs.getString("file_path"));
        progress.setInode(rs.getLong("inode"));
        progress.setPosition(rs.getLong("position"));
        progress.setLastModified(rs.getLong("last_modified"));
        progress.setUpdateTime(rs.getLong("update_time"));
        return progress;
    }

    @Override
    public void close() {
        // SQLite DataSource does not require explicit close
    }

    public String getDbPath() {
        return dbPath;
    }
}
