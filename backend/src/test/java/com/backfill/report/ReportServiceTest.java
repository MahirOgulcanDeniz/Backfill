package com.backfill.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.backfill.appointment.AppointmentResponse;
import com.backfill.appointment.BookingService;
import com.backfill.catalog.Dentist;
import com.backfill.catalog.Treatment;
import com.backfill.report.ReportResponse.DayCount;
import com.backfill.report.ReportResponse.HourCount;
import com.backfill.schedule.ScheduleDtos.TimeOffRequest;
import com.backfill.schedule.ScheduleService;
import com.backfill.support.IntegrationTest;
import com.backfill.user.User;
import com.backfill.waitlist.OfferService;
import com.backfill.waitlist.WaitlistDtos.JoinRequest;
import com.backfill.waitlist.WaitlistService;
import java.time.DayOfWeek;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** The test dentist works 420 minutes a day (09:00-12:00 and 13:00-17:00). */
class ReportServiceTest extends IntegrationTest {

    private static final LocalDate TUESDAY = MONDAY.plusDays(1);

    @Autowired
    private ReportService reports;

    @Autowired
    private BookingService bookings;

    @Autowired
    private ScheduleService schedule;

    @Autowired
    private WaitlistService waitlist;

    @Autowired
    private OfferService offers;

    private Treatment filling;
    private Dentist dentist;
    private User ayse;
    private User can;

    @BeforeEach
    void setUp() {
        filling = data.treatment("Filling", 60);
        dentist = data.dentist("Dr. A", filling);
        ayse = data.patient("ayse");
        can = data.patient("can");
    }

    @Test
    void occupancyCountsBookedAndNoShowAgainstWorkingTimeWithoutTimeOff() {
        data.book(ayse, dentist, filling, at(TUESDAY, "09:00"));
        AppointmentResponse missed = data.book(ayse, dentist, filling, at(MONDAY, "09:00"));
        AppointmentResponse cancelled = data.book(ayse, dentist, filling, at(MONDAY, "10:00"));
        bookings.cancelAny(cancelled.id());
        clock.set(at(MONDAY, "10:00"));
        bookings.markNoShow(missed.id());
        // Two overlapping absences that also span lunch: 13:00-17:00 is lost only once.
        schedule.addTimeOff(dentist.getId(), new TimeOffRequest(at(TUESDAY, "12:00"), at(TUESDAY, "16:00"), null));
        schedule.addTimeOff(dentist.getId(), new TimeOffRequest(at(TUESDAY, "15:00"), at(TUESDAY, "23:00"), null));

        ReportResponse report = reports.report(MONDAY, TUESDAY);

        assertThat(report.occupancy().bookedMinutes()).isEqualTo(120);
        assertThat(report.occupancy().workingMinutes()).isEqualTo(420 + 180);
        assertThat(report.occupancy().rate()).isCloseTo(0.2, within(1e-9));
        assertThat(report.dentists()).singleElement()
                .satisfies(d -> assertThat(d.occupancy()).isEqualTo(report.occupancy()));
    }

    @Test
    void busiestDaysAndHoursUseClinicTimeAndIgnoreCancellations() {
        data.book(ayse, dentist, filling, at(MONDAY, "09:00"));
        data.book(can, dentist, filling, at(TUESDAY, "09:15"));
        data.book(can, dentist, filling, at(TUESDAY, "11:00"));
        bookings.cancelAny(data.book(ayse, dentist, filling, at(TUESDAY, "15:00")).id());

        ReportResponse report = reports.report(MONDAY, TUESDAY);

        assertThat(report.days()).hasSize(7)
                .contains(new DayCount(DayOfWeek.MONDAY, 1), new DayCount(DayOfWeek.TUESDAY, 2),
                        new DayCount(DayOfWeek.SUNDAY, 0));
        assertThat(report.hours()).containsExactly(new HourCount(9, 2), new HourCount(10, 0), new HourCount(11, 1));
    }

    @Test
    void cancellationAndRecoveryRates() {
        waitlist.join(can.getId(), new JoinRequest(filling.getId(), null, MONDAY, MONDAY));
        AppointmentResponse first = data.book(ayse, dentist, filling, at(MONDAY, "14:00"));
        AppointmentResponse second = data.book(ayse, dentist, filling, at(MONDAY, "15:00"));
        data.book(ayse, dentist, filling, at(MONDAY, "16:00"));
        bookings.cancelAny(first.id());
        offers.accept(can.getId(), offers.openOffersOf(can.getId()).getFirst().id());
        bookings.cancelAny(second.id());

        ReportResponse report = reports.report(MONDAY, MONDAY);

        // Two cancelled, one kept, one recovered.
        assertThat(report.cancelled()).isEqualTo(2);
        assertThat(report.cancellationRate()).isCloseTo(0.5, within(1e-9));
        assertThat(report.recovered()).isEqualTo(1);
        assertThat(report.recoveryRate()).isCloseTo(0.5, within(1e-9));
    }

    @Test
    void declinedOffersDoNotAffectTheFigures() {
        waitlist.join(can.getId(), new JoinRequest(filling.getId(), null, MONDAY, MONDAY));
        bookings.cancelAny(data.book(ayse, dentist, filling, at(MONDAY, "14:00")).id());
        offers.decline(can.getId(), offers.openOffersOf(can.getId()).getFirst().id());

        ReportResponse report = reports.report(MONDAY, MONDAY);

        assertThat(report.cancellationRate()).isEqualTo(1.0);
        assertThat(report.recovered()).isZero();
        assertThat(report.occupancy().bookedMinutes()).isZero();
    }

    @Test
    void ratesAreEmptyWithoutAppointmentsAndOtherDatesAreIgnored() {
        data.book(ayse, dentist, filling, at(TUESDAY, "09:00"));

        ReportResponse report = reports.report(MONDAY, MONDAY);

        assertThat(report.cancellationRate()).isNull();
        assertThat(report.recoveryRate()).isNull();
        assertThat(report.hours()).isEmpty();
        assertThat(report.occupancy().rate()).isZero();
    }

    @Test
    void onlyAdminsSeeReportsAndRangesAreChecked() throws Exception {
        mvc.perform(get("/api/admin/reports?from=2030-01-07&to=2030-01-08").with(tokens.as(ayse)))
                .andExpect(status().isForbidden());
        User admin = data.admin();
        mvc.perform(get("/api/admin/reports?from=2030-01-07&to=2030-01-08").with(tokens.as(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.occupancy.workingMinutes").value(840));
        for (String range : new String[] {"from=2030-01-08&to=2030-01-07", "from=1900-01-01&to=2030-01-07"}) {
            mvc.perform(get("/api/admin/reports?" + range).with(tokens.as(admin)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        }
    }
}
