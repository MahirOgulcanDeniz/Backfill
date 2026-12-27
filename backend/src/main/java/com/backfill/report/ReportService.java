package com.backfill.report;

import com.backfill.appointment.AppointmentStatus;
import com.backfill.catalog.DentistRepository;
import com.backfill.common.ClinicTime;
import com.backfill.common.TimeRange;
import com.backfill.report.ReportRepository.ReportRow;
import com.backfill.report.ReportResponse.DayCount;
import com.backfill.report.ReportResponse.DentistOccupancy;
import com.backfill.report.ReportResponse.HourCount;
import com.backfill.report.ReportResponse.Occupancy;
import com.backfill.schedule.DentistCalendar;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Figures for a range of clinic dates. Working hours have no history, so past occupancy is measured
 * against the current ones. Inactive dentists are left out of occupancy because they offer no capacity.
 */
@Service
@Transactional(readOnly = true)
class ReportService {

    private final ReportRepository appointments;
    private final DentistRepository dentists;
    private final DentistCalendar calendar;

    ReportService(ReportRepository appointments, DentistRepository dentists, DentistCalendar calendar) {
        this.appointments = appointments;
        this.dentists = dentists;
        this.calendar = calendar;
    }

    ReportResponse report(LocalDate from, LocalDate to) {
        TimeRange days = ClinicTime.days(from, to);
        List<ReportRow> rows = appointments.findRows(days.start(), days.end());
        List<ReportRow> kept = rows.stream().filter(row -> row.status() != AppointmentStatus.CANCELLED).toList();

        List<DentistOccupancy> perDentist = occupancyPerDentist(kept, from, to);
        long cancelled = rows.size() - kept.size();
        long recovered = kept.stream().filter(ReportRow::recovered).count();
        return new ReportResponse(
                Occupancy.of(
                        perDentist.stream().mapToLong(d -> d.occupancy().bookedMinutes()).sum(),
                        perDentist.stream().mapToLong(d -> d.occupancy().workingMinutes()).sum()),
                perDentist,
                countByDay(kept),
                countByHour(kept),
                cancelled,
                ReportResponse.rate(cancelled, rows.size()),
                recovered,
                ReportResponse.rate(recovered, cancelled));
    }

    private List<DentistOccupancy> occupancyPerDentist(List<ReportRow> kept, LocalDate from, LocalDate to) {
        Map<Long, Long> bookedMinutes = kept.stream().collect(Collectors.groupingBy(ReportRow::dentistId,
                Collectors.summingLong(row -> new TimeRange(row.startsAt(), row.endsAt()).minutes())));
        return dentists.findByActiveTrueOrderByFullName().stream()
                .map(dentist -> new DentistOccupancy(dentist.getId(), dentist.getFullName(), Occupancy.of(
                        bookedMinutes.getOrDefault(dentist.getId(), 0L),
                        calendar.openRanges(dentist.getId(), from, to).stream()
                                .mapToLong(TimeRange::minutes).sum())))
                .toList();
    }

    private static List<DayCount> countByDay(List<ReportRow> kept) {
        Map<DayOfWeek, Long> counts = countBy(kept, row -> row.startsAt().atZone(ClinicTime.ZONE).getDayOfWeek());
        return Arrays.stream(DayOfWeek.values())
                .map(day -> new DayCount(day, counts.getOrDefault(day, 0L)))
                .toList();
    }

    /** Covers every hour between the first and the last used one, so quiet hours show up as zero. */
    private static List<HourCount> countByHour(List<ReportRow> kept) {
        TreeMap<Integer, Long> counts = countBy(kept, row -> row.startsAt().atZone(ClinicTime.ZONE).getHour());
        if (counts.isEmpty()) {
            return List.of();
        }
        return IntStream.rangeClosed(counts.firstKey(), counts.lastKey())
                .mapToObj(hour -> new HourCount(hour, counts.getOrDefault(hour, 0L)))
                .toList();
    }

    private static <K extends Comparable<K>> TreeMap<K, Long> countBy(
            List<ReportRow> rows, Function<ReportRow, K> key) {
        return rows.stream().collect(Collectors.groupingBy(key, TreeMap::new, Collectors.counting()));
    }
}
