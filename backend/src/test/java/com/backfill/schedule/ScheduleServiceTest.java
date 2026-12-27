package com.backfill.schedule;

import static com.backfill.support.ApiErrors.assertFailsWith;
import static org.assertj.core.api.Assertions.assertThat;

import com.backfill.appointment.BookingService;
import com.backfill.catalog.Dentist;
import com.backfill.catalog.Treatment;
import com.backfill.common.ErrorCode;
import com.backfill.schedule.ScheduleDtos.IntervalDto;
import com.backfill.schedule.ScheduleDtos.OpenRange;
import com.backfill.schedule.ScheduleDtos.TimeOffRequest;
import com.backfill.schedule.ScheduleDtos.WorkingHoursRequest;
import com.backfill.support.IntegrationTest;
import com.backfill.user.User;
import com.backfill.waitlist.OfferService;
import com.backfill.waitlist.WaitlistDtos.JoinRequest;
import com.backfill.waitlist.WaitlistService;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class ScheduleServiceTest extends IntegrationTest {

    @Autowired
    private ScheduleService schedule;

    @Autowired
    private BookingService bookings;

    @Autowired
    private WaitlistService waitlist;

    @Autowired
    private OfferService offers;

    private Treatment checkup;
    private Dentist dentist;
    private Long appointmentId;

    @BeforeEach
    void setUp() {
        checkup = data.treatment("Check-up", 30);
        dentist = data.dentist("Dr. A", checkup);
        appointmentId = data.book(data.patient("ayse"), dentist, checkup, at(MONDAY, "14:00")).id();
    }

    @Test
    void timeOffCannotCoverAnActiveAppointment() {
        assertFailsWith(ErrorCode.TIME_OFF_CONFLICT, () -> schedule.addTimeOff(dentist.getId(),
                new TimeOffRequest(at(MONDAY, "14:15"), at(MONDAY, "17:00"), null)));

        var adjacent = schedule.addTimeOff(dentist.getId(),
                new TimeOffRequest(at(MONDAY, "14:30"), at(MONDAY, "17:00"), null));
        assertThat(adjacent.id()).isNotNull();
    }

    @Test
    void timeOffTakesBackASlotThatIsOnlyOffered() {
        User can = data.patient("can");
        waitlist.join(can.getId(), new JoinRequest(checkup.getId(), null, MONDAY, MONDAY));
        bookings.cancelAny(appointmentId);
        assertThat(offers.openOffersOf(can.getId())).hasSize(1);

        schedule.addTimeOff(dentist.getId(), new TimeOffRequest(at(MONDAY, "13:00"), at(MONDAY, "17:00"), null));

        assertThat(offers.openOffersOf(can.getId())).isEmpty();
        assertThat(waitlist.activeEntriesOf(can.getId())).hasSize(1);
        assertThat(count("select count(*) from appointment where status = 'HELD'")).isZero();
    }

    @Test
    void absurdDatesAreRejected() {
        assertFailsWith(ErrorCode.VALIDATION_FAILED, () -> schedule.addTimeOff(dentist.getId(),
                new TimeOffRequest(at(MONDAY, "13:00"), Instant.MAX, null)));
        assertFailsWith(ErrorCode.VALIDATION_FAILED, () -> bookings.search(LocalDate.MAX, LocalDate.MAX, null, null));
        assertFailsWith(ErrorCode.VALIDATION_FAILED, () -> bookings.search(LocalDate.MIN, LocalDate.MIN, null, null));
    }

    @Test
    void openHoursLeaveOutTimeOffAndInactiveDentists() {
        data.dentist("Dr. B", checkup);
        jdbc.update("update dentist set active = false where full_name = 'Dr. B'");
        schedule.addTimeOff(dentist.getId(), new TimeOffRequest(at(MONDAY, "15:00"), at(MONDAY, "17:00"), null));

        assertThat(schedule.openHours(MONDAY)).singleElement().satisfies(day -> {
            assertThat(day.dentistName()).isEqualTo("Dr. A");
            assertThat(day.ranges()).containsExactly(
                    new OpenRange(at(MONDAY, "09:00"), at(MONDAY, "12:00")),
                    new OpenRange(at(MONDAY, "13:00"), at(MONDAY, "15:00")));
        });
    }

    @Test
    void changingHoursKeepsAppointmentsAndReportsTheAffectedOnes() {
        var response = schedule.replaceWorkingHours(dentist.getId(), hours("09:00", "12:00"));

        assertThat(response.affectedAppointments()).extracting("id").containsExactly(appointmentId);
        assertThat(count("select count(*) from appointment where status = 'BOOKED'")).isEqualTo(1);
        assertThat(schedule.replaceWorkingHours(dentist.getId(), hours("09:00", "17:00")).affectedAppointments())
                .isEmpty();
    }

    @Test
    void overlappingHoursAreRejected() {
        var request = new WorkingHoursRequest(List.of(
                interval("09:00", "12:00"), interval("11:00", "17:00")));

        assertFailsWith(ErrorCode.VALIDATION_FAILED,
                () -> schedule.replaceWorkingHours(dentist.getId(), request));
    }

    private static WorkingHoursRequest hours(String start, String end) {
        return new WorkingHoursRequest(List.of(interval(start, end)));
    }

    private static IntervalDto interval(String start, String end) {
        return new IntervalDto(DayOfWeek.MONDAY, LocalTime.parse(start), LocalTime.parse(end));
    }
}
