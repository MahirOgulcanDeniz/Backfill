package com.backfill.schedule;

import com.backfill.appointment.Appointment;
import com.backfill.appointment.AppointmentRepository;
import com.backfill.appointment.AppointmentResponse;
import com.backfill.catalog.DentistRepository;
import com.backfill.common.ApiException;
import com.backfill.common.ClinicTime;
import com.backfill.common.ErrorCode;
import com.backfill.common.TimeRange;
import com.backfill.schedule.ScheduleDtos.IntervalDto;
import com.backfill.schedule.ScheduleDtos.OpenHoursResponse;
import com.backfill.schedule.ScheduleDtos.OpenRange;
import com.backfill.schedule.ScheduleDtos.TimeOffRequest;
import com.backfill.schedule.ScheduleDtos.TimeOffResponse;
import com.backfill.schedule.ScheduleDtos.WorkingHoursRequest;
import com.backfill.schedule.ScheduleDtos.WorkingHoursResponse;
import com.backfill.waitlist.OfferService;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ScheduleService {

    private final DentistRepository dentists;
    private final WorkingIntervalRepository workingIntervals;
    private final TimeOffRepository timeOffs;
    private final AppointmentRepository appointments;
    private final OfferService offers;
    private final DentistCalendar calendar;
    private final Clock clock;

    ScheduleService(DentistRepository dentists, WorkingIntervalRepository workingIntervals,
            TimeOffRepository timeOffs, AppointmentRepository appointments, OfferService offers,
            DentistCalendar calendar, Clock clock) {
        this.dentists = dentists;
        this.workingIntervals = workingIntervals;
        this.timeOffs = timeOffs;
        this.appointments = appointments;
        this.offers = offers;
        this.calendar = calendar;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public WorkingHoursResponse workingHours(Long dentistId) {
        requireDentist(dentistId);
        return describe(dentistId);
    }

    // Appointments are kept; the response lists those now outside the hours.
    public WorkingHoursResponse replaceWorkingHours(Long dentistId, WorkingHoursRequest request) {
        lockDentist(dentistId);
        rejectOverlaps(request.intervals());
        workingIntervals.deleteAllOf(dentistId);
        workingIntervals.saveAllAndFlush(request.intervals().stream()
                .map(i -> new WorkingInterval(dentistId, i.dayOfWeek(), i.startTime(), i.endTime()))
                .toList());
        return describe(dentistId);
    }

    @Transactional(readOnly = true)
    public List<OpenHoursResponse> openHours(LocalDate date) {
        return dentists.findByActiveTrueOrderByFullName().stream()
                .map(dentist -> new OpenHoursResponse(dentist.getId(), dentist.getFullName(),
                        calendar.openRanges(dentist.getId(), date, date).stream()
                                .map(range -> new OpenRange(range.start(), range.end()))
                                .toList()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<TimeOffResponse> upcomingTimeOff(Long dentistId) {
        requireDentist(dentistId);
        return timeOffs.findByDentistIdAndEndsAtAfterOrderByStartsAt(dentistId, clock.instant()).stream()
                .map(TimeOffResponse::from)
                .toList();
    }

    public TimeOffResponse addTimeOff(Long dentistId, TimeOffRequest request) {
        lockDentist(dentistId);
        TimeRange range = new TimeRange(request.startsAt(), request.endsAt());
        if (!ClinicTime.isSupported(range)) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "The date is out of range");
        }
        if (appointments.dentistHasBooked(dentistId, range.start(), range.end())) {
            throw new ApiException(ErrorCode.TIME_OFF_CONFLICT, "There are booked appointments during this time off");
        }
        TimeOff timeOff = timeOffs.saveAndFlush(new TimeOff(dentistId, range, request.reason()));
        offers.withdrawDuring(dentistId, range);
        return TimeOffResponse.from(timeOff);
    }

    public void deleteTimeOff(Long dentistId, Long timeOffId) {
        lockDentist(dentistId);
        timeOffs.delete(timeOffs.findByIdAndDentistId(timeOffId, dentistId)
                .orElseThrow(() -> ApiException.notFound("Time off")));
    }

    private WorkingHoursResponse describe(Long dentistId) {
        List<IntervalDto> intervals = workingIntervals.findByDentistId(dentistId).stream()
                .map(IntervalDto::from)
                .sorted(Comparator.comparing(IntervalDto::dayOfWeek).thenComparing(IntervalDto::startTime))
                .toList();
        Instant now = clock.instant();
        List<Appointment> upcoming = appointments.findUpcomingActive(dentistId, now);
        if (upcoming.isEmpty()) {
            return new WorkingHoursResponse(intervals, List.of());
        }
        List<TimeRange> open = calendar.openRanges(
                dentistId, ClinicTime.dateOf(now), ClinicTime.dateOf(upcoming.getLast().getStartsAt()));
        List<AppointmentResponse> affected = upcoming.stream()
                .filter(appointment -> open.stream().noneMatch(range -> range.contains(appointment.range())))
                .map(AppointmentResponse::from)
                .toList();
        return new WorkingHoursResponse(intervals, affected);
    }

    private static void rejectOverlaps(List<IntervalDto> intervals) {
        for (int i = 0; i < intervals.size(); i++) {
            for (int j = i + 1; j < intervals.size(); j++) {
                if (intervals.get(i).overlaps(intervals.get(j))) {
                    throw new ApiException(ErrorCode.VALIDATION_FAILED, "Working hours of the same day overlap");
                }
            }
        }
    }

    private void requireDentist(Long dentistId) {
        if (!dentists.existsById(dentistId)) {
            throw ApiException.notFound("Dentist");
        }
    }

    private void lockDentist(Long dentistId) {
        dentists.findByIdForUpdate(dentistId).orElseThrow(() -> ApiException.notFound("Dentist"));
    }
}
