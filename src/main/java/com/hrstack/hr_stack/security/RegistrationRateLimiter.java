package com.hrstack.hr_stack.security;

import com.hrstack.hr_stack.exception.BadRequestException;
import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;

/**
 * Very small per-IP rate limiter for the public self-register endpoint.
 * Not distributed: fine for one backend instance. If we scale out,
 * move this to Redis later.
 */
@Component
public class RegistrationRateLimiter {

    private static final int  MAX_PER_HOUR = 5;
    private static final long HOUR_MS      = 60L * 60 * 1000;
    private static final long CLEANUP_EVERY = 10 * 60 * 1000; // 10 min

    private record State(int count, long resetAt) {}

    private final ConcurrentHashMap<String, State> attempts = new ConcurrentHashMap<>();
    private volatile long lastCleanup = System.currentTimeMillis();

    /** Throws 400 when the caller has used up their quota. Caller-friendly wording. */
    public void checkAllowed(String ip) {
        cleanupIfNeeded();
        long now = System.currentTimeMillis();
        State state = attempts.get(key(ip));
        if (state != null && state.resetAt() > now && state.count() >= MAX_PER_HOUR) {
            long minutesLeft = Math.max(1, (state.resetAt() - now) / 60_000);
            throw new BadRequestException(
                    "Too many registration attempts. Try again in " + minutesLeft + " minutes.");
        }
    }

    public void recordAttempt(String ip) {
        cleanupIfNeeded();
        long now = System.currentTimeMillis();
        attempts.compute(key(ip), (k, current) -> {
            if (current == null || current.resetAt() <= now) {
                return new State(1, now + HOUR_MS);
            }
            return new State(current.count() + 1, current.resetAt());
        });
    }

    private String key(String ip) {
        return ip == null ? "unknown" : ip;
    }

    private void cleanupIfNeeded() {
        long now = System.currentTimeMillis();
        if (now - lastCleanup < CLEANUP_EVERY) return;
        attempts.entrySet().removeIf(e -> e.getValue().resetAt() <= now);
        lastCleanup = now;
    }
}