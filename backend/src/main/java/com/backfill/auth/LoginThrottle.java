package com.backfill.auth;

import com.backfill.common.ApiException;
import com.backfill.common.ErrorCode;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Component;

/** Blocks an email address for 15 minutes after 10 wrong passwords. Kept in memory, so a restart clears it. */
@Component
class LoginThrottle {

    private static final int MAX_FAILURES = 10;

    private final Cache<String, Integer> failures;

    LoginThrottle(Clock clock) {
        failures = Caffeine.newBuilder()
                .maximumSize(10_000)
                .expireAfterWrite(Duration.ofMinutes(15))
                .ticker(() -> TimeUnit.MILLISECONDS.toNanos(clock.millis()))
                .build();
    }

    void check(String email) {
        Integer count = failures.getIfPresent(email);
        if (count != null && count >= MAX_FAILURES) {
            throw new ApiException(ErrorCode.TOO_MANY_ATTEMPTS, "Too many failed attempts, try again later");
        }
    }

    void failed(String email) {
        failures.asMap().merge(email, 1, Integer::sum);
    }

    void succeeded(String email) {
        failures.invalidate(email);
    }
}
