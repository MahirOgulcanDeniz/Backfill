package com.backfill.report;

import java.time.DayOfWeek;
import java.util.List;

/** Rates are between 0 and 1, and null when there is nothing to divide by. */
public record ReportResponse(
        Occupancy occupancy,
        List<DentistOccupancy> dentists,
        List<DayCount> days,
        List<HourCount> hours,
        long cancelled,
        Double cancellationRate,
        long recovered,
        Double recoveryRate) {

    public record Occupancy(long bookedMinutes, long workingMinutes, Double rate) {

        static Occupancy of(long bookedMinutes, long workingMinutes) {
            return new Occupancy(bookedMinutes, workingMinutes, ReportResponse.rate(bookedMinutes, workingMinutes));
        }
    }

    public record DentistOccupancy(Long dentistId, String fullName, Occupancy occupancy) {
    }

    public record DayCount(DayOfWeek day, long appointments) {
    }

    /** Appointments that start within the hour. */
    public record HourCount(int hour, long appointments) {
    }

    static Double rate(long part, long whole) {
        return whole == 0 ? null : (double) part / whole;
    }
}
