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
        ReflectionTestUtils.setField(limiter, "maxCredits", 3);
        ReflectionTestUtils.setField(limiter, "windowSeconds", 3600L);
    }

    @Test
    void consumeCredit_decrementsRemainingWithinWindow() {
        assertEquals(2, limiter.consumeCredit("user@example.com"));
        assertEquals(1, limiter.consumeCredit("user@example.com"));
        assertEquals(0, limiter.consumeCredit("user@example.com"));
    }

    @Test
    void consumeCredit_throwsWhenCreditsExhausted() {
        limiter.consumeCredit("user@example.com");
        limiter.consumeCredit("user@example.com");
        limiter.consumeCredit("user@example.com");

        assertThrows(BadRequestException.class,
                () -> limiter.consumeCredit("user@example.com"));
    }

    @Test
    void differentUsersHaveIndependentCredits() {
        limiter.consumeCredit("a@example.com");
        limiter.consumeCredit("a@example.com");
        limiter.consumeCredit("a@example.com");

        assertThrows(BadRequestException.class, () -> limiter.consumeCredit("a@example.com"));
        assertEquals(2, limiter.consumeCredit("b@example.com"));
    }

    @Test
    void getRemainingCredits_doesNotConsume() {
        assertEquals(3, limiter.getRemainingCredits("user@example.com"));
        limiter.consumeCredit("user@example.com");
        assertEquals(2, limiter.getRemainingCredits("user@example.com"));
        assertEquals(2, limiter.getRemainingCredits("user@example.com")); // unchanged
    }

    @Test
    void getResetsAt_isZeroWhenNoActiveWindow() {
        assertEquals(0L, limiter.getResetsAt("fresh@example.com"));
    }

    @Test
    void getResetsAt_isInTheFutureWhenWindowActive() {
        limiter.consumeCredit("user@example.com");
        long resetsAt = limiter.getResetsAt("user@example.com");
        long now = System.currentTimeMillis();
        // resetsAt should be ~1 hour from now (3600s window)
        assertTrue(resetsAt > now);
        assertTrue(resetsAt - now <= 3600_000L + 2000L);
    }

    @Test
    void windowResetsAfterExpiry() throws InterruptedException {
        ReflectionTestUtils.setField(limiter, "windowSeconds", 1L);

        limiter.consumeCredit("user@example.com");
        limiter.consumeCredit("user@example.com");
        limiter.consumeCredit("user@example.com");

        assertThrows(BadRequestException.class, () -> limiter.consumeCredit("user@example.com"));

        Thread.sleep(1100);

        // Window resets — first request in new window succeeds
        assertEquals(2, limiter.consumeCredit("user@example.com"));
    }
}