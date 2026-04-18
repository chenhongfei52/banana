package com.logagent.tracker;

/**
 * Data model representing the progress of file tracking.
 * Corresponds to the file_progress table in SQLite.
 */
public class FileProgress {
    
    private String filePath;
    private long inode;
    private long position;
    private long lastModified;
    private long updateTime;
    
    public FileProgress() {
    }
    
    public FileProgress(String filePath, long inode, long position, long lastModified, long updateTime) {
        this.filePath = filePath;
        this.inode = inode;
        this.position = position;
        this.lastModified = lastModified;
        this.updateTime = updateTime;
    }
    
    public String getFilePath() {
        return filePath;
    }
    
    public void setFilePath(String filePath) {
        this.filePath = filePath;
    }
    
    public long getInode() {
        return inode;
    }
    
    public void setInode(long inode) {
        this.inode = inode;
    }
    
    public long getPosition() {
        return position;
    }
    
    public void setPosition(long position) {
        this.position = position;
    }
    
    public long getLastModified() {
        return lastModified;
    }
    
    public void setLastModified(long lastModified) {
        this.lastModified = lastModified;
    }
    
    public long getUpdateTime() {
        return updateTime;
    }
    
    public void setUpdateTime(long updateTime) {
        this.updateTime = updateTime;
    }
    
    @Override
    public String toString() {
        return "FileProgress{" +
                "filePath='" + filePath + '\'' +
                ", inode=" + inode +
                ", position=" + position +
                ", lastModified=" + lastModified +
                ", updateTime=" + updateTime +
                '}';
    }
}
