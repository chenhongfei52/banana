package com.logagent.util;

import java.util.concurrent.atomic.AtomicLong;

/**
 * 基于令牌桶算法的限流器
 */
public class RateLimiter {
    private final long maxPermits;
    private final double refillRate;
    private final AtomicLong availablePermits;
    private final AtomicLong lastRefillTime;
    private final double microsecondsPerPermit;

    public RateLimiter(long maxPermits, double permitsPerSecond) {
        this.maxPermits = maxPermits;
        this.refillRate = permitsPerSecond;
        this.availablePermits = new AtomicLong(maxPermits);
        this.lastRefillTime = new AtomicLong(System.nanoTime());
        this.microsecondsPerPermit = 1_000_000.0 / permitsPerSecond;
    }

    public static RateLimiter create(long maxPermits, double permitsPerSecond) {
        return new RateLimiter(maxPermits, permitsPerSecond);
    }

    public boolean tryAcquire() {
        return tryAcquire(1);
    }

    public boolean tryAcquire(long permits) {
        long now = System.nanoTime();
        refill(now);

        while (true) {
            long current = availablePermits.get();
            if (current < permits) {
                return false;
            }
            long expected = current - permits;
            if (availablePermits.compareAndSet(current, expected)) {
                return true;
            }
        }
    }

    public void acquire() throws InterruptedException {
        acquire(1);
    }

    public void acquire(long permits) throws InterruptedException {
        while (!tryAcquire(permits)) {
            Thread.sleep(1);
        }
    }

    private void refill(long now) {
        long lastRefill = lastRefillTime.get();
        long elapsed = now - lastRefill;
        if (elapsed > 0) {
            long permitsToAdd = (long) (elapsed / microsecondsPerPermit);
            if (permitsToAdd > 0) {
                long newPermits = Math.min(maxPermits, availablePermits.get() + permitsToAdd);
                availablePermits.set(newPermits);
                lastRefillTime.set(now);
            }
        }
    }

    public long getAvailablePermits() {
        return availablePermits.get();
    }

    public double getRefillRate() {
        return refillRate;
    }

    @Override
    public String toString() {
        return "RateLimiter{" +
                "maxPermits=" + maxPermits +
                ", available=" + availablePermits.get() +
                ", refillRate=" + refillRate +
                '}';
    }
}
