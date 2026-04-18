package com.logagent.source;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Matches files based on glob or regex patterns.
 * Supports both simple glob patterns (like *.log) and full regex patterns.
 */
public class FileMatcher {
    private static final Logger logger = LoggerFactory.getLogger(FileMatcher.class);

    /**
     * Enum representing the type of pattern matching.
     */
    public enum MatchType {
        GLOB,      // Simple glob patterns like *.log, test.*
        REGEX      // Full regular expressions
    }

    private final String pattern;
    private final MatchType matchType;
    private final Pattern compiledPattern;
    private final boolean caseSensitive;

    /**
     * Creates a FileMatcher with a glob pattern.
     * 
     * @param pattern glob pattern (e.g., "*.log", "access*.log")
     */
    public FileMatcher(String pattern) {
        this(pattern, MatchType.GLOB, true);
    }

    /**
     * Creates a FileMatcher with specified pattern and match type.
     * 
     * @param pattern the pattern string
     * @param matchType the type of pattern matching
     */
    public FileMatcher(String pattern, MatchType matchType) {
        this(pattern, matchType, true);
    }

    /**
     * Creates a FileMatcher with full options.
     * 
     * @param pattern the pattern string
     * @param matchType the type of pattern matching
     * @param caseSensitive whether the matching is case sensitive
     */
    public FileMatcher(String pattern, MatchType matchType, boolean caseSensitive) {
        this.pattern = pattern;
        this.matchType = matchType;
        this.caseSensitive = caseSensitive;

        if (matchType == MatchType.REGEX) {
            int flags = caseSensitive ? 0 : Pattern.CASE_INSENSITIVE;
            this.compiledPattern = Pattern.compile(pattern, flags);
        } else {
            // For glob patterns, we convert to regex
            this.compiledPattern = compileGlobToRegex(pattern, caseSensitive);
        }
    }

    /**
     * Checks if a file name matches the pattern.
     * 
     * @param fileName the file name to check
     * @return true if the file matches
     */
    public boolean matches(String fileName) {
        if (fileName == null) {
            return false;
        }
        return compiledPattern.matcher(fileName).matches();
    }

    /**
     * Checks if a path matches the pattern (uses just the file name).
     * 
     * @param path the path to check
     * @return true if the path matches
     */
    public boolean matches(Path path) {
        return matches(path.getFileName().toString());
    }

    /**
     * Finds all files in a directory that match this pattern.
     * 
     * @param directory the directory to search
     * @param recursive whether to search recursively
     * @return list of matching file paths
     * @throws IOException if the directory cannot be read
     */
    public List<Path> findMatchingFiles(Path directory, boolean recursive) throws IOException {
        List<Path> matchingFiles = new ArrayList<>();

        if (!Files.isDirectory(directory)) {
            logger.warn("Not a directory: {}", directory);
            return matchingFiles;
        }

        Files.walkFileTree(directory, new SimpleFileVisitor<Path>() {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                if (attrs.isRegularFile() && matches(file)) {
                    matchingFiles.add(file);
                }
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) throws IOException {
                if (!recursive && !dir.equals(directory)) {
                    return FileVisitResult.SKIP_SUBTREE;
                }
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFileFailed(Path file, IOException exc) throws IOException {
                logger.warn("Failed to visit file {}: {}", file, exc.getMessage());
                return FileVisitResult.CONTINUE;
            }
        });

        return matchingFiles;
    }

    /**
     * Finds all files matching a pattern in a directory.
     * Non-recursive by default.
     * 
     * @param directory the directory to search
     * @return list of matching file paths
     * @throws IOException if the directory cannot be read
     */
    public List<Path> findMatchingFiles(Path directory) throws IOException {
        return findMatchingFiles(directory, false);
    }

    /**
     * Converts a glob pattern to a regular expression pattern.
     * 
     * @param glob the glob pattern
     * @param caseSensitive whether the glob is case sensitive
     * @return compiled regex pattern
     */
    private Pattern compileGlobToRegex(String glob, boolean caseSensitive) {
        StringBuilder regex = new StringBuilder("^");
        int i = 0;
        int len = glob.length();
        
        while (i < len) {
            char c = glob.charAt(i);
            
            switch (c) {
                case '*':
                    // ** matches any path, * matches any characters except path separator
                    if (i + 1 < len && glob.charAt(i + 1) == '*') {
                        if (i + 2 < len && glob.charAt(i + 2) == '/') {
                            // **/ matches zero or more directories
                            regex.append(".*/");
                            i += 3;
                        } else if (i == 0 || (i > 0 && glob.charAt(i - 1) == '/')) {
                            // /** at start or after / matches everything
                            regex.append(".*");
                            i += 2;
                        } else {
                            // ** not after /, treat as regular **
                            regex.append("*");
                            i++;
                        }
                    } else {
                        // Single * matches any characters except /
                        regex.append("[^/]*");
                        i++;
                    }
                    break;
                    
                case '?':
                    // ? matches any single character except /
                    regex.append("[^/]");
                    i++;
                    break;
                    
                case '.':
                case '(':
                case ')':
                case '+':
                case '|':
                case '^':
                case '$':
                case '@':
                case '%':
                case '[':
                case ']':
                case '{':
                case '}':
                case '\\':
                    // Escape regex special characters
                    regex.append("\\").append(c);
                    i++;
                    break;
                    
                case '/':
                    // Path separator - handle specially
                    if (i > 0 && glob.charAt(i - 1) == '*' && i > 1 && glob.charAt(i - 2) == '*') {
                        // Already handled above for **/
                    }
                    regex.append("/");
                    i++;
                    break;
                    
                default:
                    regex.append(c);
                    i++;
                    break;
            }
        }
        
        regex.append("$");
        
        int flags = caseSensitive ? 0 : Pattern.CASE_INSENSITIVE;
        return Pattern.compile(regex.toString(), flags);
    }

    /**
     * Gets the pattern string.
     * 
     * @return the pattern
     */
    public String getPattern() {
        return pattern;
    }

    /**
     * Gets the match type.
     * 
     * @return the match type
     */
    public MatchType getMatchType() {
        return matchType;
    }

    /**
     * Checks if matching is case sensitive.
     * 
     * @return true if case sensitive
     */
    public boolean isCaseSensitive() {
        return caseSensitive;
    }

    @Override
    public String toString() {
        return "FileMatcher{" +
                "pattern='" + pattern + '\'' +
                ", matchType=" + matchType +
                ", caseSensitive=" + caseSensitive +
                '}';
    }
}
