package com.artisan.cafe;

import com.artisan.cafe.configuration.PublicOrderRateLimiter;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PublicOrderRateLimiterTests {

    private static final class MovingClock extends Clock {
        private Instant now = Instant.parse("2026-12-01T00:00:00Z");

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }

        void advance(Duration d) {
            now = now.plus(d);
        }
    }

    @Test
    void blocksAfterLimitAndReleasesWhenWindowPasses() {
        MovingClock clock = new MovingClock();
        var limiter = new PublicOrderRateLimiter(clock, 3, Duration.ofMinutes(10), 100);
        assertThat(limiter.tryAcquire("1.1.1.1")).isTrue();
        assertThat(limiter.tryAcquire("1.1.1.1")).isTrue();
        assertThat(limiter.tryAcquire("1.1.1.1")).isTrue();
        assertThat(limiter.tryAcquire("1.1.1.1")).isFalse();
        assertThat(limiter.tryAcquire("2.2.2.2")).isTrue();
        clock.advance(Duration.ofMinutes(10));
        assertThat(limiter.tryAcquire("1.1.1.1")).isTrue();
    }

    @Test
    void memoryStaysBoundedByEvictingOldestIps() {
        var limiter = new PublicOrderRateLimiter(new MovingClock(), 1, Duration.ofMinutes(10), 2);
        assertThat(limiter.tryAcquire("a")).isTrue();
        assertThat(limiter.tryAcquire("b")).isTrue();
        assertThat(limiter.tryAcquire("c")).isTrue(); // đẩy "a" ra
        assertThat(limiter.tryAcquire("a")).isTrue();
        assertThat(limiter.tryAcquire("c")).isFalse();
    }
}
