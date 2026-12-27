package com.backfill.report;

import com.backfill.appointment.Appointment;
import com.backfill.appointment.AppointmentStatus;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

interface ReportRepository extends Repository<Appointment, Long> {

    /** {@code recovered} is true when the appointment came from an accepted waitlist offer. */
    record ReportRow(Long dentistId, Instant startsAt, Instant endsAt, AppointmentStatus status, boolean recovered) {
    }

    @Query("""
            select new com.backfill.report.ReportRepository$ReportRow(
                a.dentist.id, a.startsAt, a.endsAt, a.status,
                case when exists (select o from Offer o where o.appointment = a and o.status = ACCEPTED)
                     then true else false end)
            from Appointment a
            where a.startsAt >= :start and a.startsAt < :end and a.status in (BOOKED, CANCELLED, NO_SHOW)""")
    List<ReportRow> findRows(Instant start, Instant end);
}
