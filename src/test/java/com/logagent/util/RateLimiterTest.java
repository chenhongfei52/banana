package com.logagent.util;

import org.junit.jupiter.api.*;

import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class RateLimiterTest {

    @Test
    void testAcquire() throws InterruptedException {
        RateLimiter limiter = new RateLimiter(1000, 1000);
        long start = System.nanoTime();
        limiter.acquire(1);
        long elapsed = System.nanoTime() - start;
        assertTrue(elapsed < 5_000_000, "First acquire should be near-instant");
    }

    @Test
    void testAcquireMultiple() throws InterruptedException {
        RateLimiter limiter = new RateLimiter(100, 100);
        long start = System.nanoTime();
        limiter.acquire(10);
        long elapsed = System.nanoTime() - start;
        // 10 permits at 100/sec = 0.1 sec = 100ms
        assertTrue(elapsed >= 90_000_000, "Should wait ~100ms for 10 permits at 100/sec");
        assertTrue(elapsed < 200_000_000, "Should not exceed 200ms");
    }

    @Test
    void testRateLimit() throws InterruptedException {
        RateLimiter limiter = new RateLimiter(10, 10);
        AtomicInteger successes = new AtomicInteger(0);
        long start = System.currentTimeMillis();

        // Acquire 10 permits in 1 second = 10 permits
        for (int i = 0; i < 10; i++) {
            limiter.acquire(1);
            successes.incrementAndGet();
        }

        long elapsed = System.currentTimeMillis() - start;
        // 10 permits at 10/sec = ~1 second
        assertTrue(elapsed >= 900, "Should take at least ~1 second for 10 permits at 10/sec");
    }

    @Test
    void testBurst() throws InterruptedException {
        // Initial capacity of 100, rate of 10/sec
        RateLimiter limiter = new RateLimiter(10, 100);
        // Should be able to get up to 100 instantly
        long start = System.nanoTime();
        limiter.acquire(100);
        long elapsed = System.nanoTime() - start;
        assertTrue(elapsed < 10_000_000, "Burst should be nearly instant");
    }
}
