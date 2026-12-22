package com.hrstack.hr_stack.security;

import com.hrstack.hr_stack.exception.BadRequestException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Component
public class ChatbotRateLimiter {

    @Value("${chatbot.credits.max:5}")
    private int maxCredits;

    /** Window length in seconds. Testing: 60. Production: 3600 (1 hour). */
    @Value("${chatbot.credits.window-seconds:3600}")
    private long windowSeconds;

    private record Window(long windowStartMs, AtomicInteger count) {}

    /** Per-user credit window. Server-side state — survives page refresh. */
    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    public int consumeCredit(String key) {
        long now = System.currentTimeMillis();
        long windowMs = windowSeconds * 1000L;

        final boolean[] exceeded = {false};

        Window w = windows.compute(key, (k, existing) -> {
            if (existing == null || now - existing.windowStartMs() >= windowMs) {
                // New window starts now
                return new Window(now, new AtomicInteger(1));
            }
            int newCount = existing.count().incrementAndGet();
            if (newCount > maxCredits) {
                exceeded[0] = true;
            }
            return existing;
        });

        if (exceeded[0] || w.count().get() > maxCredits) {
            throw new BadRequestException(
                    "You have used all " + maxCredits
                            + " chatbot credits. Please wait and try again.");
        }

        return Math.max(0, maxCredits - w.count().get());
    }

    /**
     * Read remaining credits without consuming one.
     */
    public int getRemainingCredits(String key) {
        long now = System.currentTimeMillis();
        long windowMs = windowSeconds * 1000L;

        Window w = windows.get(key);
        if (w == null || now - w.windowStartMs() >= windowMs) {
            return maxCredits;
        }
        return Math.max(0, maxCredits - w.count().get());
    }

    public long getResetsAt(String key) {
        long now = System.currentTimeMillis();
        long windowMs = windowSeconds * 1000L;

        Window w = windows.get(key);
        if (w == null || now - w.windowStartMs() >= windowMs) {
            return 0L;
        }
        return w.windowStartMs() + windowMs;
    }

    public long getWindowSeconds() {
        return windowSeconds;
    }

    public int getMaxCredits() {
        return maxCredits;
    }
}