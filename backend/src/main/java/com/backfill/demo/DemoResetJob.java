package com.backfill.demo;

import jakarta.annotation.PostConstruct;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationStartedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Restores the sample data once an hour. The free host may put the application to sleep,
 * so the age of the data is checked at startup and every minute.
 */
@Component
@ConditionalOnProperty("backfill.demo-mode")
public class DemoResetJob {

    private static final Logger log = LoggerFactory.getLogger(DemoResetJob.class);
    private static final Duration MAX_AGE = Duration.ofHours(1);

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;
    private final DemoSeeder seeder;
    private final Clock clock;

    DemoResetJob(JdbcTemplate jdbc, TransactionTemplate transaction, DemoSeeder seeder, Clock clock) {
        this.jdbc = jdbc;
        this.transaction = transaction;
        this.seeder = seeder;
        this.clock = clock;
    }

    /** The demo deletes all data and lets anyone in as admin, so it must never run on a real database. */
    @PostConstruct
    void refuseRealData() {
        Integer realUsers = jdbc.queryForObject(
                "SELECT count(*) FROM app_user WHERE email NOT LIKE '%@demo.invalid'", Integer.class);
        if (realUsers > 0) {
            throw new IllegalStateException(
                    "DEMO_MODE is on, but the database has real users. Turn it off or use an empty database.");
        }
    }

    @EventListener(ApplicationStartedEvent.class)
    @Scheduled(initialDelay = 1, fixedDelay = 1, timeUnit = TimeUnit.MINUTES)
    public void resetIfStale() {
        try {
            transaction.executeWithoutResult(status -> reset());
        } catch (DataAccessException ex) {
            log.warn("Demo reset failed, trying again in a minute: {}", ex.getMessage());
        }
    }

    private void reset() {
        // Shorter than PostgreSQL's deadlock_timeout (1 s): if a request is in the way,
        // the reset is what gives up, not the request.
        jdbc.execute("SET LOCAL lock_timeout = '500ms'");
        Instant now = clock.instant();
        Timestamp lastReset = jdbc.queryForObject(
                "SELECT last_reset_at FROM demo_state WHERE id = 1 FOR UPDATE", Timestamp.class);
        if (lastReset != null && now.isBefore(lastReset.toInstant().plus(MAX_AGE))) {
            return;
        }
        seeder.replaceAll();
        jdbc.update("UPDATE demo_state SET last_reset_at = ? WHERE id = 1", Timestamp.from(now));
        log.info("Demo data has been reset");
    }
}
