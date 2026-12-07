package com.shringara.interiors.service;

import org.junit.jupiter.api.Test;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import static org.junit.jupiter.api.Assertions.*;

class AssistantRateLimiterTest {
    @Test
    void allowsTenRequestsPerClientPerMinuteAndTracksClientsSeparately() {
        Clock clock = Clock.fixed(Instant.parse("2026-12-04T00:00:00Z"), ZoneOffset.UTC);
        AssistantRateLimiter limiter = new AssistantRateLimiter(clock);
        for (int i = 0; i < 10; i++) assertTrue(limiter.allow("192.0.2.1"));
        assertFalse(limiter.allow("192.0.2.1"));
        assertTrue(limiter.allow("192.0.2.2"));
    }
}
