package com.hrstack.hr_stack.security;

import com.hrstack.hr_stack.exception.BadRequestException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Component
public class ChatbotRateLimiter {

    @Value("${chatbot.rate-limit.max-per-minute:10}")
    private int maxPerMinute;

    private record Window(long minute, AtomicInteger count) {}

    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    public void checkAllowed(String key) {
        long minute = System.currentTimeMillis() / 60_000L;
        Window w = windows.compute(key, (k, existing) -> {
            if (existing == null || existing.minute() != minute) {
                return new Window(minute, new AtomicInteger(1));
            }
            existing.count().incrementAndGet();
            return existing;
        });
        if (w.count().get() > maxPerMinute) {
            throw new BadRequestException("Too many chatbot requests. Please wait a minute and try again.");
        }
    }
}