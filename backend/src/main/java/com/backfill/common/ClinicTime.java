package com.backfill.common;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

public final class ClinicTime {

    public static final ZoneId ZONE = ZoneId.of("Europe/Istanbul");
    public static final int SLOT_MINUTES = 15;

    private static final LocalDate EARLIEST = LocalDate.of(2000, 1, 1);
    private static final LocalDate LATEST = LocalDate.of(2100, 1, 1);
    private static final int MAX_YEARS = 2;
    private static final long SLOT_SECONDS = SLOT_MINUTES * 60L;

    private ClinicTime() {
    }

    public static LocalDate dateOf(Instant instant) {
        return instant.atZone(ZONE).toLocalDate();
    }

    public static Instant startOf(LocalDate date) {
        return date.atStartOfDay(ZONE).toInstant();
    }

    public static TimeRange days(LocalDate from, LocalDate to) {
        if (from.isAfter(to)) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "'from' must not be after 'to'");
        }
        if (from.isBefore(EARLIEST) || to.isAfter(LATEST)) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "The date is out of range");
        }
        if (from.plusYears(MAX_YEARS).isBefore(to)) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "The date range is too long");
        }
        return new TimeRange(startOf(from), startOf(to.plusDays(1)));
    }

    public static boolean isSupported(TimeRange range) {
        return !range.start().isBefore(startOf(EARLIEST)) && !range.end().isAfter(startOf(LATEST));
    }

    // Istanbul is UTC+3, so epoch seconds line up with the 15-minute grid.
    public static boolean isOnGrid(Instant instant) {
        return instant.getNano() == 0 && instant.getEpochSecond() % SLOT_SECONDS == 0;
    }

    public static Instant ceilToGrid(Instant instant) {
        if (isOnGrid(instant)) {
            return instant;
        }
        return Instant.ofEpochSecond((Math.floorDiv(instant.getEpochSecond(), SLOT_SECONDS) + 1) * SLOT_SECONDS);
    }
}
