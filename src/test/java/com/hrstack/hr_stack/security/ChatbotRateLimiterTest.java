package com.hrstack.hr_stack.security;

import com.hrstack.hr_stack.exception.BadRequestException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;

class ChatbotRateLimiterTest {

    private ChatbotRateLimiter limiter;

    @BeforeEach
    void setUp() {
        limiter = new ChatbotRateLimiter();
        ReflectionTestUtils.setField(limiter, "maxPerMinute", 3);
    }

    @Test
    void allowsRequestsWithinLimit() {
        limiter.checkAllowed("user@example.com");
        limiter.checkAllowed("user@example.com");
        limiter.checkAllowed("user@example.com");
    }

    @Test
    void rejectsRequestOverLimit() {
        limiter.checkAllowed("user@example.com");
        limiter.checkAllowed("user@example.com");
        limiter.checkAllowed("user@example.com");
        assertThrows(BadRequestException.class,
                () -> limiter.checkAllowed("user@example.com"));
    }

    @Test
    void differentUsersHaveIndependentLimits() {
        limiter.checkAllowed("a@example.com");
        limiter.checkAllowed("a@example.com");
        limiter.checkAllowed("a@example.com");

        assertDoesNotThrow(() -> limiter.checkAllowed("b@example.com"));
    }
}